package dev.skypocket.skyblock;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.net.ClientSession;
import dev.skypocket.net.SkyBlockDetector;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Finds the first empty Thunder/Storm/Hurricane bottle in the player inventory.
 *
 * <h2>Why "no bottle" is not logged</h2>
 *
 * <p>An empty inventory of bottles is this feature's <em>normal</em> state: the player either does not
 * own one, or left it in a chest, or is on a class that does not use one. This scan runs four times a
 * second for as long as the HUD is switched on, so a line per miss is not a diagnostic - it is a
 * per-tick poll turned into an unbounded stream of lines (the original logged a full inventory dump
 * every 3s). That grows the player's log and describes nothing wrong.
 *
 * <p>The case that <em>is</em> worth a line is a bottle we failed to identify, because that is the
 * signature of Hypixel renaming the id or the display name and it makes the HUD silently hide. A stack
 * carrying {@code thunder_charge} but not recognised by {@link #capacity} is exactly that, and it is
 * reported once per session (see {@link #reportedUnreadBottle}). Everything else stays silent.
 */
public final class ThunderBottleTracker implements ClientSession.SessionScoped {
    private static final DecimalFormat NUMBER = new DecimalFormat("#,##0",
            DecimalFormatSymbols.getInstance(Locale.US));

    private static final dev.skypocket.SkyPocketLog LOGGER =
            dev.skypocket.SkyPocketLog.of("thunderBottle");
    private static ItemStack icon = ItemStack.EMPTY;
    private static int charge;
    private static int capacity;
    private static long lastScanMs;

    /**
     * One-shot latch for {@link #carriesThunderCharge}: a rename would otherwise produce the same line
     * on every scan. Cleared by {@link #resetSession()}, like every other per-server latch.
     */
    private static boolean reportedUnreadBottle;

    private ThunderBottleTracker() {
    }

    /** Joins the session boundary so the one-shot latch does not survive a server change. */
    public static void init() {
        ClientSession.register(INSTANCE);
    }

    public static void tick(Minecraft mc) {
        if (!ConfigManager.get().thunderBottleBlock.thunderBottleEnabled || !SkyBlockDetector.isActive()
                || mc.player == null) {
            clear();
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastScanMs < 250) {
            return;
        }
        lastScanMs = now;
        ItemStack fallbackIcon = ItemStack.EMPTY;
        int fallbackCharge = 0;
        int fallbackCapacity = 0;
        // First stack that stores a charge but that the id/name table does not recognise.
        ItemStack unread = ItemStack.EMPTY;
        for (ItemStack stack : mc.player.getInventory().getNonEquipmentItems()) {
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            String id = SkyBlockItem.id(stack);
            String lowerName = stack.getHoverName().getString().toLowerCase(Locale.ROOT);
            int cap = capacity(id, lowerName);
            if (cap <= 0) {
                // No name prefilter here: the id was already read above, so the extra lookup is a
                // component read on a tag we just fetched, and a rename can drop "bottle" from the
                // display name too. thunder_charge itself is the unambiguous evidence, and a plain
                // water bottle does not carry it.
                if (unread.isEmpty() && !reportedUnreadBottle && carriesThunderCharge(stack)) {
                    unread = stack;
                }
                continue;
            }
            int current = Math.max(0, SkyBlockItem.intValue(stack, "thunder_charge", 0));
            // Prefer the first bottle that is not full. A full bottle is only a fallback when
            // every matching bottle in the inventory is full.
            if (current < cap) {
                icon = stack.copy();
                charge = current;
                capacity = cap;
                return;
            }
            if (fallbackIcon.isEmpty()) {
                fallbackIcon = stack.copy();
                fallbackCharge = current;
                fallbackCapacity = cap;
            }
        }
        if (!fallbackIcon.isEmpty()) {
            icon = fallbackIcon;
            charge = fallbackCharge;
            capacity = fallbackCapacity;
            return;
        }
        if (!unread.isEmpty()) {
            // The actionable half of a rename: the name and the id together say what to add below.
            // One line per session, and only when a bottle is actually present and unreadable.
            reportedUnreadBottle = true;
            LOGGER.info("unrecognised bottle: name='{}' id='{}' carries thunder_charge but capacity() "
                            + "matches neither, so the HUD stays hidden - extend it there",
                    unread.getHoverName().getString(), SkyBlockItem.id(unread));
        }
        clear();
    }

    /**
     * Whether a stack the classifier rejected still looks like one of these bottles.
     *
     * <p>{@code thunder_charge} is the field Hypixel stores on the bottle itself, so an item carrying
     * it is a bottle whatever its current id and display name say. That is the only reliable evidence
     * of a rename - a name-only guess would fire on every plain water bottle in the inventory.
     */
    private static boolean carriesThunderCharge(ItemStack stack) {
        return SkyBlockItem.intValue(stack, "thunder_charge", -1) >= 0;
    }

    public static void clear() {
        icon = ItemStack.EMPTY;
        charge = 0;
        capacity = 0;
    }

    /** The one instance. This class is all statics; the holder exists so {@code ClientSession}
     * can keep a reference to the logic that clears them. */
    private static final ThunderBottleTracker INSTANCE = new ThunderBottleTracker();

    /** Session boundary: a name that did not match on the last server may match on this one. */
    @Override
    public void resetSession() {
        reportedUnreadBottle = false;
        lastScanMs = 0;
        clear();
    }

    public static boolean visible() {
        return capacity > 0 && !icon.isEmpty();
    }

    public static ItemStack icon() {
        return icon;
    }

    public static int charge() {
        return charge;
    }

    public static int capacity() {
        return capacity;
    }

    public static float fraction() {
        return capacity <= 0 ? 0f : Math.max(0f, Math.min(1f, (float) charge / capacity));
    }

    public static String line() {
        return visible() ? NUMBER.format(charge) + "/" + NUMBER.format(capacity) : null;
    }

    public static String previewLine() {
        return "12,345/50,000";
    }

    /**
     * @param lowerName the display name already folded with {@link Locale#ROOT}, so the caller that
     *                  also tested it for {@code "bottle"} does not have to lower-case it twice
     */
    private static int capacity(String id, String lowerName) {
        if (id != null) {
            int byId = switch (id) {
                case "THUNDER_IN_A_BOTTLE_EMPTY" -> 50_000;
                case "STORM_IN_A_BOTTLE_EMPTY" -> 500_000;
                case "HURRICANE_IN_A_BOTTLE_EMPTY" -> 5_000_000;
                default -> 0;
            };
            if (byId > 0) {
                return byId;
            }
        }
        if (lowerName == null) {
            return 0;
        }
        if (!lowerName.contains("bottle")) {
            return 0;
        }
        if (lowerName.contains("hurricane")) {
            return 5_000_000;
        }
        if (lowerName.contains("storm")) {
            return 500_000;
        }
        return lowerName.contains("thunder") ? 50_000 : 0;
    }
}
