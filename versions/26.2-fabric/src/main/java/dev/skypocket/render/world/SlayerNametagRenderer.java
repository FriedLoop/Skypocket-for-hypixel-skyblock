package dev.skypocket.render.world;

import dev.skypocket.render.world.DamageSplashRenderer;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.config.feature.SlayerNametagConfig;
import dev.skypocket.net.SkyBlockDetector;
import dev.skypocket.skyblock.slayer.SlayerNametagTracker;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws the tracked slayer bosses' floating cards.
 *
 * <h2>Drawn rather than submitted as a nametag</h2>
 *
 * <p>{@code submitNameTag} brings billboarding for free, but it also applies a fixed transform: it
 * translates to {@code y + 0.5} and scales by a constant 0.025, so the text keeps the same size at any
 * distance. That suits a vanilla nametag, which is hidden again beyond a set range, and not a card that
 * stays on the boss - far away it shrinks into pixels.
 *
 * <p>So the card is drawn directly, the way {@link DamageSplashRenderer} draws its damage numbers:
 * translate to the anchor, rotate by the camera orientation, scale, submit the text at that matrix.
 */
public final class SlayerNametagRenderer {

    /** Text scale. */
    private static final float BASE_SCALE = 0.04f;

    /**
     * Line gap, as a multiple of the glyph height.
     *
     * <p>The font's line is nine pixels tall, and the text is drawn at {@code scale} per pixel, so one
     * line occupies {@code 9 * scale} blocks. A gap below that overlaps the lines; this multiplier is
     * what turns it into readable spacing. It has to be expressed against the glyph height rather than
     * as a bare world distance, or the gap stops matching the text the moment the scale changes.
     */
    private static final float LINE_HEIGHT_PX = 9f;

    /** How many glyph heights to leave between lines. */
    private static final float SPACING_LINES = 1.15f;

    /** Full-bright, so the card does not darken in a cave or at night. */
    private static final int FULL_BRIGHT = 0xF000F0;

    private SlayerNametagRenderer() {
    }

    /** Registers the collect-phase hook. Called once from the client initializer. */
    public static void init() {
        LevelRenderEvents.COLLECT_SUBMITS.register(SlayerNametagRenderer::collectSubmits);
    }

    private static void collectSubmits(LevelRenderContext context) {
        ModConfig cfg = ConfigManager.get();
        if (!cfg.slayerNametagBlock.slayerNametagEnabled || !SkyBlockDetector.isActive()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        List<SlayerNametagTracker.Entry> entries = SlayerNametagTracker.entries();
        if (entries.isEmpty()) {
            return;
        }

        PoseStack poseStack = context.poseStack();
        Vec3 camera = context.levelState().cameraRenderState.pos;
        Quaternionf rotation = context.levelState().cameraRenderState.orientation;
        Font font = mc.font;

        for (SlayerNametagTracker.Entry entry : entries) {
            List<Component> lines = entry.dying() ? killTimeLines(entry) : lines(entry, cfg);
            if (lines.isEmpty()) {
                continue;
            }
            Vec3 base = entry.anchor().add(0, FEET_OFFSET, 0);
            float scale = BASE_SCALE * cfg.slayerNametagBlock.slayerNametagScale;
            // One glyph height in blocks, then the multiplier. Derived from the scale so the gap grows
            // with the text; a fixed world distance would overlap at small scales and drift apart at
            // large ones.
            float spacing = LINE_HEIGHT_PX * scale * SPACING_LINES;

            for (int i = 0; i < lines.size(); i++) {
                Component line = lines.get(i);
                FormattedCharSequence sequence = line.getVisualOrderText();

                poseStack.pushPose();
                poseStack.translate(base.x - camera.x, base.y - camera.y - i * spacing,
                        base.z - camera.z);
//#if MC>=260300
                // 26.3 moved the quaternion helper from mulPose to rotate.
                poseStack.rotate(rotation);
//#else
                poseStack.mulPose(rotation);
//#endif
                poseStack.scale(scale, -scale, scale);
                float x = -font.width(line) / 2f;
                context.submitNodeCollector().submitText(poseStack, x, 0f, sequence, true,
                        Font.DisplayMode.SEE_THROUGH, FULL_BRIGHT, 0xFFFFFFFF, 0, 0);
                poseStack.popPose();
            }
        }
    }

    /**
     * The card for a living boss.
     *
     * <p>Order: the timer on top, then the name with its tier, then the shield counter if it is up,
     * then the health. The shield counter is an extra row rather than a replacement - during a shield
     * the boss still has a countdown worth showing.
     */
    private static List<Component> lines(SlayerNametagTracker.Entry entry, ModConfig cfg) {
        SlayerNametagConfig c = cfg.slayerNametagBlock;
        List<Component> out = new ArrayList<>(4);

        if (c.slayerNametagShowTimer) {
            Component timer = timerComponent(entry, c);
            if (timer != null) {
                out.add(timer);
            }
        }

        out.add(styled(entry.name() + tierSuffix(entry.tier()), c.slayerNametagNameColor));

        // The shield counter and the health share one line, the way the vanilla card reads
        // "100 Hits [101.4M❤]". Two colours in one line is fine: a component is a list of styled
        // pieces, so each part carries its own colour instead of the line being forced to one.
        Component status = statusLine(entry, c);
        if (status != null) {
            out.add(status);
        }
        return out;
    }

    /**
     * The line under the name: the shield counter and the health, in that order.
     *
     * <p>One line rather than two, because they describe the same thing - how much fight is left. The
     * counter appears only while the shield is up, and the health is always known, so the line reads
     * "{@code 100 Hits 101.4M❤}" during a shield and "{@code 101.4M❤}" otherwise.
     */
    private static Component statusLine(SlayerNametagTracker.Entry entry, SlayerNametagConfig c) {
        List<Component> parts = new ArrayList<>(2);
        if (c.slayerNametagShowHits && entry.hits() >= 0) {
            parts.add(styled(entry.hits() + " Hits ", c.slayerNametagHitsColor));
        }
        if (c.slayerNametagShowHealth) {
            float health = entry.health();
            String text = Float.isNaN(health) ? "???" : abbreviate(health);
            parts.add(styled(text + "\u2764", c.slayerNametagHealthColor));
        }
        if (parts.isEmpty()) {
            return null;
        }
        if (parts.size() == 1) {
            return parts.get(0);
        }
        // Appending keeps each piece's own style; flattening to one literal would lose the colours.
        return Component.empty().append(parts.get(0)).append(parts.get(1));
    }

    /**
     * The top line: the laser phase's clock, or the boss's countdown with its state segments.
     *
     * <p>The laser phase replaces the line rather than sharing it: the server stops publishing the
     * boss's countdown for the duration and puts the boss on a mount instead, so the mount's age is the
     * only clock there is.
     *
     * <p>Everything else on the countdown line is kept and coloured separately. The state segments are
     * the server's own information - dropping them would lose a warning the player is meant to act on.
     */
    static Component timerComponent(SlayerNametagTracker.Entry entry, SlayerNametagConfig c) {
        if (!Float.isNaN(entry.laser())) {
            return styled(String.format("%.1fs", entry.laser()), c.slayerNametagTimerColor);
        }
        if (Float.isNaN(entry.countdown())) {
            return null;
        }
        List<Component> parts = new ArrayList<>(4);
        var shield = entry.shield();
        if (shield != null) {
            int color = shield.immune() ? 0xffaa0000 : switch (shield.mode()) {
                case "ASHEN" -> 0xff555555;
                case "AURIC" -> 0xffffff55;
                case "SPIRIT" -> 0xffffffff;
                case "CRYSTAL" -> 0xff55ffff;
                default -> c.slayerNametagPhaseColor;
            };
            parts.add(styled(shield.label() + " ", color));
        }
        if (!Float.isNaN(entry.vulnerable())) {
            String text = String.format("Vulnerable (%.0fs)", entry.vulnerable());
            parts.add(styled(text + " ", c.slayerNametagVulnerableColor));
        }
        if (!Float.isNaN(entry.protectedPct())) {
            String text = String.format("Protected (%.0f%%)", entry.protectedPct());
            parts.add(styled(text + " ", c.slayerNametagProtectedColor));
        }
        if (entry.phaseGlyph() != 0) {
            parts.add(styled(entry.phaseGlyph() + " ", c.slayerNametagPhaseColor));
        }
        // Rounded up: the printed value is the second the boss is currently in, so truncating would
        // show one second less than the server does for most of each second.
        int total = (int) Math.ceil(Math.max(0f, entry.countdown()));
        parts.add(styled(String.format("%d:%02d", total / 60, total % 60),
                c.slayerNametagTimerColor));

        if (parts.size() == 1) {
            return parts.get(0);
        }
        // A mutable component is what makes append chainable while keeping each piece's own style.
        net.minecraft.network.chat.MutableComponent line = Component.empty();
        for (Component part : parts) {
            line.append(part);
        }
        return line;
    }

    /**
     * The card for a dead boss: how long the fight took.
     *
     * <p>{@code fightTicks} was captured when the boss died - the entity's own tick count, which is the
     * time it existed, which is the fight.
     */
    private static List<Component> killTimeLines(SlayerNametagTracker.Entry entry) {
        SlayerNametagConfig c = ConfigManager.get().slayerNametagBlock;
        if (!c.slayerNametagShowKillTime) {
            return List.of();
        }
        double seconds = entry.fightTicks() / 20.0;
        return List.of(styled(String.format("%.1fs", seconds), c.slayerNametagTimerColor));
    }

    /** One line of text in a flat colour. */
    private static Component styled(String text, int argb) {
        Style style = Style.EMPTY.withColor(TextColor.fromRgb(argb & 0xFFFFFF));
        return Component.literal(text).withStyle(style);
    }

    /** Roman numeral for a tier, or empty when the tier could not be read. */
    private static String tierSuffix(int tier) {
        return switch (tier) {
            case 1 -> " I";
            case 2 -> " II";
            case 3 -> " III";
            case 4 -> " IV";
            case 5 -> " V";
            default -> "";
        };
    }

    /**
     * A health number in the shape the server itself uses: thousands below ten thousand, then
     * {@code k}/{@code m}.
     */
    public static String abbreviate(float health) {
        float value = Math.max(0f, health);
        if (value < 10_000f) {
            return String.format("%,.0f", value);
        }
        if (value < 1_000_000f) {
            return trimZero(value / 1_000f) + "k";
        }
        return trimZero(value / 1_000_000f) + "m";
    }

    /** One decimal place, dropping a trailing {@code .0}. */
    private static String trimZero(float value) {
        String s = String.format("%.1f", value);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    /**
     * How far above the entity's feet the first line sits, in blocks.
     */
    private static final double FEET_OFFSET = 0.5;
}
