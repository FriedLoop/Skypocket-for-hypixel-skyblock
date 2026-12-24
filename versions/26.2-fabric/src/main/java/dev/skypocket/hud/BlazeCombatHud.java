package dev.skypocket.hud;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.config.feature.BlazeSlayerHelperConfig;
import dev.skypocket.i18n.Localization;
import dev.skypocket.render.font.HudText;
import dev.skypocket.render.world.BlazeSlayerRenderer;
import dev.skypocket.skyblock.BlazeDaggers;
import dev.skypocket.skyblock.slayer.BlazeSlayerHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Locale;

public final class BlazeCombatHud {
    private static final int WIDTH = 144, HEIGHT = 56;
    private static final int GREEN = 0xff67ff95, GOLD = 0xffffc454, RED = 0xffff5757;
    private BlazeCombatHud() {}

    private static BlazeSlayerHelperConfig cfg(Object c) { return ((ModConfig) c).blazeSlayerHelperBlock; }

    public static HudSpec spec() {
        return HudSpec.builder().label("烈焰人战斗提示").moduleId("blaze_slayer_helper")
                .target("BLAZE_COMBAT").lines(List::of)
                .positionLockedWhen(c -> cfg(c).center)
                .x(c -> cfg(c).x, (c, v) -> cfg(c).x = v)
                .y(c -> cfg(c).y, (c, v) -> cfg(c).y = v)
                .scale(c -> cfg(c).scale, (c, v) -> cfg(c).scale = (float) v)
                .defaults(100, 130).visibleWhen(c -> cfg(c).enabled)
                .bounds((c, x, y, lines, scale, out) -> {
                    var window = Minecraft.getInstance().getWindow();
                    out[2] = Math.round(WIDTH * scale);
                    out[3] = Math.round(HEIGHT * scale);
                    out[0] = cfg(c).center ? (window.getGuiScaledWidth() - out[2]) / 2 : x;
                    out[1] = cfg(c).center ? window.getGuiScaledHeight() / 2 + 12 : y;
                })
                .preview((g, c) -> draw(g, (ModConfig) c, true)).build();
    }

    public static void register() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("skypocket", "blaze_combat"), (g, delta) -> {
            var c = ConfigManager.get();
            var b = c.blazeSlayerHelperBlock;
            if (!b.enabled || (BlazeSlayerHelper.target() == null && BlazeSlayerHelper.urgent() == null
                    && !BlazeSlayerHelper.danger() && !BlazeSlayerHelper.immuneWarning())) return;
            HudPositionSync.sync(Minecraft.getInstance(), c);
            var pose = g.pose();
            pose.pushMatrix();
            pose.translate(b.center ? (g.guiWidth() - WIDTH * b.scale) / 2 : b.x,
                    b.center ? g.guiHeight() / 2f + 12 : b.y);
            pose.scale(b.scale, b.scale);
            draw(g, c, false);
            pose.popMatrix();
        });
    }

    private static void draw(GuiGraphicsExtractor g, ModConfig c, boolean preview) {
        var b = c.blazeSlayerHelperBlock;
        var pillar = BlazeSlayerHelper.urgent();
        if (preview && b.pillar && b.pillarTimer) {
            line(g, c, "PILLAR  4.2s · 6 hits  8m", 0, BlazeSlayerRenderer.pillarColor(4.2f, b.pillarColor));
        } else if (b.pillar && pillar != null && (b.pillarTimer || b.urgent && pillar.remaining() <= 3)) {
            String distance = Math.round(pillar.label().distanceTo(Minecraft.getInstance().player)) + "m";
            String alert = b.urgent && pillar.remaining() <= 3 ? "! " : "";
            line(g, c, alert + "PILLAR  " + BlazeSlayerRenderer.pillarText(pillar, b.pillarHits) + "  " + distance,
                    0, BlazeSlayerRenderer.pillarColor(pillar, b.pillarColor));
        }
        if (b.pits && b.underfoot && BlazeSlayerHelper.danger()) line(g, c, "! FIRE PITS !", 11, RED);
        else if (b.immuneWarning && BlazeSlayerHelper.immuneWarning()) line(g, c, "IMMUNE", 11, RED);
        if (!b.dagger) return;
        var target = BlazeSlayerHelper.target();
        var shield = preview ? new BlazeSlayerHelper.Shield("AURIC", 5) : target == null ? null : target.shield();
        if (shield == null) return;
        var prompt = preview ? new BlazeDaggers.Prompt(1, true, true, new ItemStack(Items.GOLDEN_SWORD))
                : BlazeDaggers.prompt();
        if (prompt == null) return;
        if (prompt.slot() < 0) {
            String family = switch (shield.mode()) {
                case "SPIRIT", "CRYSTAL" -> "Twilight";
                default -> "Firedust";
            };
            line(g, c, Localization.tr("缺少匕首") + " · " + family, 25, RED);
        } else if (showControls(prompt.change(), prompt.use(), b)) {
            controls(g, c, prompt);
        }
        int color = switch (shield.mode()) {
            case "SPIRIT" -> 0xffffffff;
            case "CRYSTAL" -> 0xff55ffff;
            case "ASHEN" -> 0xffb8b8be;
            default -> 0xffffdf52;
        };
        line(g, c, shield.mode() + (b.hits ? "  ♨" + shield.hits() : ""), 40, color);
        if (b.hitBar) for (int i = 0; i < 8; i++) {
            int x = WIDTH / 2 - 28 + i * 7;
            g.fill(x, 51, x + 6, 54, i < shield.hits() ? color : 0x88202024);
        }
    }

    static boolean showControls(boolean change, boolean use, BlazeSlayerHelperConfig b) {
        // "Use" applies to the destination dagger. Never show it alone while holding the wrong one.
        if (change) return b.switchWeapon;
        return use ? b.switchMode : !b.hideCorrect;
    }

    private static void controls(GuiGraphicsExtractor g, ModConfig c, BlazeDaggers.Prompt p) {
        var b = c.blazeSlayerHelperBlock;
        var keys = Minecraft.getInstance().options;
        String slot = p.change() && b.switchWeapon ? b.keys
                ? keys.keyHotbarSlots[p.slot()].getTranslatedKeyMessage().getString() : Localization.tr("切刀") : "";
        String use = p.use() && b.switchMode ? b.keys
                ? keys.keyUse.getTranslatedKeyMessage().getString() : Localization.tr("切换模式") : "";
        if (use.toLowerCase(Locale.ROOT).equals("right button")) use = "RMB";
        if (slot.isEmpty() && use.isEmpty() && (p.change() || p.use())) return;
        boolean both = !slot.isEmpty() && !use.isEmpty();
        boolean ready = !p.change() && !p.use();
        int left = keyWidth(c, slot), right = keyWidth(c, use);
        int width = left + right + (b.icon ? 19 : 0) + (both ? 12 : 0) + (ready ? 14 : 0);
        int x = (WIDTH - width) / 2;
        if (left > 0) key(g, c, slot, x, left, 0xffff9c42);
        x += left;
        if (b.icon) {
            g.item(p.icon(), x + 1, 21);
            x += 19;
        }
        if (both) {
            HudText.draw(g, c, "→", x, 25, 0xffffffff, true, b.scale);
            x += 12;
        }
        if (right > 0) key(g, c, use, x, right, GOLD);
        if (ready) HudText.draw(g, c, "✓", x, 25, GREEN, true, b.scale);
    }

    private static int keyWidth(ModConfig c, String text) {
        return text.isEmpty() ? 0 : HudText.width(c, text, cfg(c).scale) + 10;
    }

    private static void key(GuiGraphicsExtractor g, ModConfig c, String value, int x, int w, int color) {
        g.fill(x, 22, x + w - 2, 36, 0xd0131520);
        g.fill(x, 35, x + w - 2, 37, color);
        HudText.draw(g, c, value, x + 4, 25, color, true, cfg(c).scale);
    }

    private static void line(GuiGraphicsExtractor g, ModConfig c, String text, int y, int color) {
        float scale = cfg(c).scale;
        int w = HudText.width(c, text, scale);
        HudText.draw(g, c, text, (WIDTH - w) / 2, y, color, true, scale);
    }
}
