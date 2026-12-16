package dev.skypocket.gui;

import net.minecraft.client.gui.screens.Screen;

/**
 * Decouples the ClickGUI shell from the HUD position editor.
 *
 * <p>The editor lives in {@code hud.editor}, which may depend on {@code gui} but not the other way
 * around. The composition root installs the opener once at client init.
 */
public final class HudEditorLauncher {
    @FunctionalInterface
    public interface Opener {
        Screen open(Screen parent);
    }

    private static Opener opener = parent -> null;

    private HudEditorLauncher() {
    }

    public static void install(Opener value) {
        opener = value == null ? parent -> null : value;
    }

    /** Opens the editor for {@code parent}, or returns null when no opener has been installed. */
    public static Screen open(Screen parent) {
        return opener.open(parent);
    }
}
