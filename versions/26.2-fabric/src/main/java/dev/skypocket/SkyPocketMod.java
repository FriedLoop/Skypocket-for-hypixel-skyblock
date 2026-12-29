package dev.skypocket;

import com.mojang.blaze3d.platform.InputConstants;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.render.gui.GuiCardMasks;
import dev.skypocket.render.gui.GuiCornerTextures;
import dev.skypocket.gui.OneClickScreen;
import dev.skypocket.skyblock.TabListText;
import dev.skypocket.render.font.ClickGuiFonts;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * Client-only entrypoint (fabric.mod.json has "environment": "client").
 *
 * <p>All rendering happens on the render thread only:
 * <ul>
 *   <li>Crosshair HUD element registered via Fabric's {@code HudElementRegistry}
 *       (render callback receives a {@code GuiGraphicsExtractor} + {@code DeltaTracker}).</li>
 *   <li>Block outline drawn via {@code LevelRenderEvents} on the render thread.</li>
 *   <li>Hand-item scale/position/swing applied via mixin inside the renderers.</li>
 * </ul>
 */
public final class SkyPocketMod implements ClientModInitializer {
    public static OneClickScreen createClickScreen() {
        return new OneClickScreen(dev.skypocket.feature.SoundSettings.panel());
    }

    public static final String MOD_ID = "skypocket";

    /**
     * The running build's version, as `v0.3.0-beta.6`.
     *
     * <p>Read from Fabric's metadata rather than a compiled-in constant: `fabric.mod.json` declares
     * `${version}` and the build substitutes {@code gradle.properties}' {@code mod_version}, so the
     * jar and this string cannot disagree. A hard-coded copy would be one bump away from lying.
     *
     * <p>Never null. Fabric is what loaded this class, so its own container is always present; the
     * fallback only exists so a broken metadata file shows something in the UI instead of throwing
     * while drawing the title.
     */
    public static String version() {
        return net.fabricmc.loader.api.FabricLoader.getInstance()
                .getModContainer(MOD_ID)
                .map(c -> "v" + c.getMetadata().getVersion().getFriendlyString())
                .orElse("v?");
    }

    private static KeyMapping clickGuiKey;

    @Override
    public void onInitializeClient() {
        ConfigManager.load();
        // Pick up the stored theme before anything is drawn. The defaults are written to disk once, so
        // from then on the palette lives in config/skypocket/themes/*.json and can be edited by hand.
        dev.skypocket.gui.theme.ThemeStore.seedDefaults();
        dev.skypocket.gui.theme.ThemeStore.apply(ConfigManager.get().clickGuiTheme);
        // The UI kernel measures text without knowing which font service is in use; the host installs
        // one at startup. Widgets that draw their own text - a text field's caret, a label offset -
        // would otherwise have to import the render package, which inverts the layering.
        //
        // Measured at MEDIUM, not the default weight: painter.text() draws body copy at Medium, so
        // measuring at Regular puts a caret or a selection edge a pixel or two off from where the
        // glyphs actually are. That was visible as a dropdown's search caret sitting right of the
        // click that placed it.
        // The kernel's three platform services, installed once here so no widget has to import the
        // game to measure text, read the gui scale, or touch the clipboard.
        //
        // Text is measured at MEDIUM, not the default weight: painter.text() draws body copy at
        // Medium, so measuring at Regular puts a caret or a selection edge a pixel or two off from
        // where the glyphs actually are. That showed up as a dropdown's search caret sitting right
        // of the click that placed it.
        dev.skypocket.ui.UiPlatform.install(
                (text, maxWidth) -> new dev.skypocket.ui.Size(
                        dev.skypocket.render.font.ClickGuiFonts.widthWeighted(
                                text, dev.skypocket.render.font.FontWeight.MEDIUM),
                        dev.skypocket.render.font.ClickGuiFonts.lineHeight()),
                dev.skypocket.i18n.Localization::auto,
                () -> net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale(),
                new dev.skypocket.ui.Clipboard() {
                    @Override
                    public String get() {
                        String value = net.minecraft.client.Minecraft.getInstance()
                                .keyboardHandler.getClipboard();
                        return value == null ? "" : value;
                    }

                    @Override
                    public void set(String text) {
                        net.minecraft.client.Minecraft.getInstance()
                                .keyboardHandler.setClipboard(text);
                    }
                });
        // Applies the "debug log" setting before anything else can log, so startup is quiet unless asked.
        SkyPocketLog.apply();
        // Register the features here rather than lazily when the Click GUI is first built. The HUD
        // position sync derives two elements' entries from their HudSpec, and it runs from the
        // per-frame HUD path - i.e. long before anyone opens the panel. Registering late would leave
        // those two without their spec for the whole first session, including the resize that the
        // sync exists to survive.
        dev.skypocket.feature.FeatureCatalog.registerAll();
        TabListText.init();
        dev.skypocket.net.SidebarSnapshot.init();
        dev.skypocket.skyblock.mining.MiningAbilityEvents.init();
        dev.skypocket.feature.FeatureRuntime.start(dev.skypocket.feature.FeatureCatalog.modules());
        dev.skypocket.skyblock.ActionBarInput.init();
        // Rewrites the action bar before it is drawn, removing only the fields the HUD draws itself.
        // A MODIFY event rather than a draw-time skip: the bar carries fields this module does not
        // replace (Soulflow armour, bow tiers, secrets), so whole-line hiding lost information.
        dev.skypocket.skyblock.ActionBarFieldHider.init();
        // After every tracker above has registered, so the first reset covers all of them. The hook
        // also covers a proxy's /server transfer, where the client swaps network handlers without
        // disconnecting - see ClientSession.
        dev.skypocket.diagnostics.BlazeCapture.init();
        dev.skypocket.sound.SoundManager.init();
        dev.skypocket.net.ClientSession.init();
        dev.skypocket.gui.HudEditorLauncher.install(dev.skypocket.hud.editor.HudPositionEditorScreen::new,
                dev.skypocket.hud.editor.HudPositionEditorScreen::targets);
        // Arms the one-per-launch ClickGUI loading animation; later joins stay silent.
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register(
                (handler, sender, client) -> dev.skypocket.gui.ClickGuiStartup.onWorldJoin());
        // Scrollbar end indicators come from the GUI icon atlas, which the kernel cannot reach.
        dev.skypocket.gui.ScrollbarIcons.install();
        registerCommands();
        registerClickGuiKey();
        // Pre-build Click GUI fonts in the background so opening the GUI never stalls.
        ClientTickEvents.END_CLIENT_TICK.register(client -> ClickGuiFonts.tick());
        // Before GuiCornerTextures.tick: queues any changed radius range so this tick bakes it.
        ClientTickEvents.END_CLIENT_TICK.register(client -> dev.skypocket.gui.ClickGuiPrewarm.tickWhileOpen());
        ClientTickEvents.END_CLIENT_TICK.register(client -> GuiCornerTextures.tick());
        ClientTickEvents.END_CLIENT_TICK.register(client -> GuiCardMasks.tick());
        // Most injections are require = 0 so a renamed target disables one feature instead of
        // stopping the game; this turns that silence into a startup log line.
        dev.skypocket.diagnostics.MixinTargetCheck.report();
    }

    public static KeyMapping getClickGuiKey() {
        return clickGuiKey;
    }

    /** Right Shift toggles the one-click (ClickGUI) screen. */
    private static void registerClickGuiKey() {
        KeyMapping.Category category = new KeyMapping.Category(Identifier.fromNamespaceAndPath(MOD_ID, "category"));
        clickGuiKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.skypocket.clickgui",
                InputConstants.Type.KEYSYM,
                InputConstants.KEY_RSHIFT,
                category
        ));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.gui.screen() instanceof OneClickScreen visible) visible.tickOpeningSound();
            while (clickGuiKey.consumeClick()) {
                if (client.gui.screen() instanceof OneClickScreen screen) {
                    // Route through onClose so the close animation plays.
                    screen.onClose();
                } else if (client.gui.screen() == null) {
                    client.gui.setScreen(createClickScreen());
                }
            }
        });
    }

    /** Registers {@code /skypocket} to open the config screen quickly. */
    private static void registerCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(ClientCommands.literal("skypocket")
                        .then(dev.skypocket.diagnostics.BlazeCapture.command())
                        .then(dev.skypocket.sound.SoundProbe.command())
                        .executes(context -> {
                            // Defer to the next client tick: opening a screen directly
                            // from the command executor gets overridden by the chat
                            // screen closing right after the command runs.
                            Minecraft client = context.getSource().getClient();
                            client.schedule(() -> client.gui.setScreen(createClickScreen()));
                            return 1;
                        })));
    }}
