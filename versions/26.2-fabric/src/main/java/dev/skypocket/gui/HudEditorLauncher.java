package dev.skypocket.gui;

import net.minecraft.client.gui.screens.Screen;

import java.util.List;
import java.util.function.Function;

/**
 * Decouples the ClickGUI shell from the HUD position editor.
 *
 * <p>The editor lives in {@code hud.editor}, which may depend on {@code gui} but not the other way
 * around. The composition root installs the opener once at client init.
 */
public final class HudEditorLauncher {
    public record Target(String id, String label, boolean visible) {}

    @FunctionalInterface
    public interface Opener {
        Screen open(Screen parent, String moduleId, String target);
    }

    private static Opener opener = (parent, module, target) -> null;
    private static Function<Feature, List<Target>> targets = feature -> List.of();

    private HudEditorLauncher() {
    }

    public static void install(Opener value, Function<Feature, List<Target>> resolver) {
        opener = value;
        targets = resolver;
    }

    public static List<Target> targets(Feature feature) {
        return targets.apply(feature);
    }

    public static Screen open(Screen parent) {
        return open(parent, null, null);
    }

    public static Screen open(Screen parent, String moduleId, String target) {
        return opener.open(parent, moduleId, target);
    }
}
