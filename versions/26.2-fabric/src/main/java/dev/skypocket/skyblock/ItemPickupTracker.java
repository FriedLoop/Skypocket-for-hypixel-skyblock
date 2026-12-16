package dev.skypocket.skyblock;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.net.ClientSession;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Diffs the player inventory each tick and keeps recent pickup/loss lines.
 *
 * <h2>Why a container freezes the baseline</h2>
 *
 * <p>Moving an item between two of your own slots is not a pickup or a loss, but the diff cannot tell
 * that apart from "one stack disappeared and another appeared" - so rearranging the inventory would
 * print a loss line followed by a gain line. The original fix froze a baseline while the <em>player
 * inventory</em> screen was open and compared it once on close, which kept rearranging quiet and still
 * reported a genuine drop (the item really did leave the slots).
 *
 * <p>Every other container is the same situation: a chest, a hopper or a shulker box has your 36 slots
 * next to somebody else's, and moving things between them is not a pickup either. So the freeze covers
 * every {@link AbstractContainerScreen}. The one exclusion is {@link CreativeModeInventoryScreen}: the
 * items there come from the creative item picker rather than from the world, and deleting a stack is a
 * real inventory edit that should still be reported.
 */
public final class ItemPickupTracker implements ClientSession.SessionScoped {
    /** Hypixel's SkyBlock menu, which occupies the last hotbar slot and must not count as an item. */
    private static final int SLOT_SKYBLOCK_MENU = 8;

    private static final List<Entry> ENTRIES = new ArrayList<>();
    private static Map<String, Snapshot> previous;
    /** Frozen when a container screen opens, compared when it closes. */
    private static Map<String, Snapshot> containerSnapshot;
    private static ClientLevel lastLevel;
    private static final ItemPickupTracker INSTANCE = new ItemPickupTracker();

    private ItemPickupTracker() {
    }

    public static void init() {
        ClientSession.register(INSTANCE);
    }

    @Override
    public void resetSession() {
        clear();
    }

    public static void tick(Minecraft mc) {
        if (!ConfigManager.get().itemPickupLogBlock.pickupLogEnabled
                || !dev.skypocket.net.SkyBlockDetector.isActive()
                || mc.player == null || mc.level == null) {
            clear();
            return;
        }
        if (lastLevel != mc.level) {
            clear();
            lastLevel = mc.level;
        }
        long now = System.currentTimeMillis();
        long lifespan = ConfigManager.get().itemPickupLogBlock.pickupLogDurationMs;
        ENTRIES.removeIf(entry -> now - entry.timestamp > lifespan);

        // Rearranging items inside a container is not a pickup/loss. Freeze a baseline when the
        // screen opens and compare it only when the screen closes, so dropping an item while the
        // screen is open still produces a negative entry.
        if (inContainer(mc)) {
            if (containerSnapshot == null) {
                containerSnapshot = scan(mc);
            }
            return;
        }

        Map<String, Snapshot> current = scan(mc);
        if (containerSnapshot != null) {
            emitDiff(containerSnapshot, current, now);
            containerSnapshot = null;
        } else if (previous != null) {
            emitDiff(previous, current, now);
        }
        previous = current;
    }

    /**
     * Whether a container screen is open, i.e. the baseline should be frozen.
     *
     * <p>Creative's inventory is excluded on purpose - see the class comment.
     */
    private static boolean inContainer(Minecraft mc) {
        return mc.gui.screen() instanceof AbstractContainerScreen<?>
                && !(mc.gui.screen() instanceof CreativeModeInventoryScreen);
    }

    private static void emitDiff(Map<String, Snapshot> old, Map<String, Snapshot> current,
                                 long now) {
        for (Map.Entry<String, Snapshot> e : current.entrySet()) {
            Snapshot before = old.get(e.getKey());
            int oldCount = before == null ? 0 : before.count;
            int diff = e.getValue().count - oldCount;
            if (diff != 0) {
                add(e.getValue().name, e.getValue().stack, diff, now);
            }
        }
        for (Map.Entry<String, Snapshot> e : old.entrySet()) {
            if (!current.containsKey(e.getKey())) {
                add(e.getValue().name, e.getValue().stack, -e.getValue().count, now);
            }
        }
    }

    private static Map<String, Snapshot> scan(Minecraft mc) {
        Map<String, Snapshot> out = new HashMap<>();
        var items = mc.player.getInventory().getNonEquipmentItems();
        for (int slot = 0; slot < items.size(); slot++) {
            if (slot == SLOT_SKYBLOCK_MENU) {
                continue;
            }
            ItemStack stack = items.get(slot);
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            String name = stack.getHoverName().getString();
            String id = SkyBlockItem.id(stack);
            String key = (id == null ? stack.getItem().getDescriptionId() : id) + "\u0000" + name;
            Snapshot old = out.get(key);
            if (old == null) {
                // A copy, not the live stack: the client mutates the stack in place when a count
                // changes (ItemStack.split/shrink edit `count` on the same object), so a live
                // reference in the snapshot would be empty by the time a drop is diffed - the
                // entry then lost its icon. Only the first slot of each key copies, so this is one
                // copy per distinct item, not one per slot.
                out.put(key, new Snapshot(name, stack.copy(), stack.getCount()));
            } else {
                old.count += stack.getCount();
            }
        }
        return out;
    }

    private static void add(String name, ItemStack stack, int diff, long now) {
        if (diff == 0) {
            return;
        }
        for (int i = 0; i < ENTRIES.size(); i++) {
            Entry entry = ENTRIES.get(i);
            // Same item, same direction: fold into the existing line and restart its timer. The sum
            // can never reach zero here - both amounts carry the same sign - so a cancellation is
            // expressed by the opposite-direction branch below, not by this one.
            if (entry.name.equals(name) && Integer.signum(entry.amount) == Integer.signum(diff)) {
                entry.amount += diff;
                entry.timestamp = now;
                return;
            }
        }
        ENTRIES.add(new Entry(name, diff, stack.copy(), now, SkyBlockRarity.of(stack).color()));
    }

    public static List<Entry> entries() {
        return List.copyOf(ENTRIES);
    }

    public static void clear() {
        ENTRIES.clear();
        previous = null;
        containerSnapshot = null;
        lastLevel = null;
    }

    public static final class Entry {
        public final String name;
        public int amount;
        /** A snapshot of the stack, kept so the log can draw its icon. */
        public final ItemStack stack;
        public long timestamp;
        public final int rarityColor;

        private Entry(String name, int amount, ItemStack stack, long timestamp, int rarityColor) {
            this.name = name;
            this.amount = amount;
            this.stack = stack;
            this.timestamp = timestamp;
            this.rarityColor = rarityColor;
        }
    }

    private static final class Snapshot {
        private final String name;
        private final ItemStack stack;
        private int count;

        private Snapshot(String name, ItemStack stack, int count) {
            this.name = name;
            this.stack = stack;
            this.count = count;
        }
    }
}
