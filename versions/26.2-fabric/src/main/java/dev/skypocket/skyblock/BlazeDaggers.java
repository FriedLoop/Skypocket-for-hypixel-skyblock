package dev.skypocket.skyblock;

import dev.skypocket.net.ClientSession;
import dev.skypocket.config.AlertSoundConfig;
import dev.skypocket.config.feature.BlazeSlayerHelperConfig;
import dev.skypocket.sound.SoundManager;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;

/** Hotbar attunements. Predictions belong to one slot and expire even if the server rejects use. */
public final class BlazeDaggers implements ClientSession.SessionScoped {
    private static final BlazeDaggers INSTANCE = new BlazeDaggers();
    private static final String[] MODES = {"ASHEN", "AURIC", "SPIRIT", "CRYSTAL"};
    private static final Pattern LORE = Pattern.compile("(?i)Attuned:\\s*(ASHEN|AURIC|SPIRIT|CRYSTAL)");
    private static final int[] slots = new int[9];
    private static int pending = -1, original, ticks;
    private static String required;
    private static Prompt prompt;

    private BlazeDaggers() {}
    public static void init() {
        ClientSession.registerLevelScoped(INSTANCE);
    }

    public record Prompt(int slot, boolean change, boolean use, ItemStack icon) {}
    public static Prompt prompt() { return prompt; }

    static int mode(String name) {
        for (int i = 0; i < MODES.length; i++) if (MODES[i].equalsIgnoreCase(name)) return i;
        return -1;
    }

    static int read(ItemStack stack) {
        if (stack.isEmpty()) return -1;
        int value = SkyBlockItem.intValue(stack, "td_attune_mode", -1);
        if (value >= 0 && value < MODES.length) return value;
        String id = SkyBlockItem.id(stack);
        if (id == null || !id.endsWith("_DAGGER")) return -1;
        for (String line : SkyBlockItem.lore(stack)) {
            var matcher = LORE.matcher(line.replaceAll("§.", ""));
            if (matcher.find()) return mode(matcher.group(1));
        }
        return -1;
    }

    static int choose(int[] modes, int held, int wanted) {
        if (wanted < 0) return -1;
        if (modes[held] == wanted) return held;
        int candidate = -1;
        for (int i = 0; i < modes.length; i++) {
            if (modes[i] == wanted) return i;
            if (modes[i] == (wanted ^ 1) && (candidate < 0 || i == held)) candidate = i;
        }
        return candidate;
    }

    public static void update(String wanted, BlazeSlayerHelperConfig config) {
        var player = Minecraft.getInstance().player;
        if (player == null || wanted == null) {
            if (required != null) INSTANCE.resetSession();
            return;
        }
        var inventory = player.getInventory();
        for (int i = 0; i < slots.length; i++) slots[i] = read(inventory.getItem(i));
        if (pending >= 0) {
            if (--ticks <= 0 || slots[pending] != original) pending = -1;
            else slots[pending] = original ^ 1;
        }
        int held = inventory.getSelectedSlot();
        int target = mode(wanted);
        int slot = choose(slots, held, target);
        prompt = slot < 0 ? new Prompt(-1, false, false, ItemStack.EMPTY)
                : new Prompt(slot, slot != held, slots[slot] != target, inventory.getItem(slot));
        var audio = switchAlert(config, required, wanted, prompt);
        if (audio != null) SoundManager.play(audio);
        required = wanted;
    }

    static AlertSoundConfig switchAlert(BlazeSlayerHelperConfig cfg, String previous, String wanted, Prompt prompt) {
        if (!cfg.switchSound || wanted == null || wanted.equals(previous)) return null;
        boolean needed = prompt.change ? cfg.switchWeapon : prompt.use && cfg.switchMode;
        return needed ? cfg.switchAudio : null;
    }

    public static void use() {
        if (required == null || pending >= 0) return;
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        original = read(player.getMainHandItem());
        if (original < 0) return;
        pending = player.getInventory().getSelectedSlot();
        ticks = 12;
    }

    public static void subtitle(Component text) {
        if (pending < 0) return;
        int server = mode(text.getString().trim().toUpperCase(Locale.ROOT));
        if (server == original) pending = -1;
        else if (server == (original ^ 1)) ticks = 20;
    }

    @Override public void resetSession() {
        required = null;
        pending = -1;
        prompt = null;
        Arrays.fill(slots, -1);
    }
}
