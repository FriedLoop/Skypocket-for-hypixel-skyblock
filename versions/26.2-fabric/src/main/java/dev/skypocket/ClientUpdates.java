package dev.skypocket;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.gui.UpdateChat;
import dev.skypocket.update.ManifestSource;
import dev.skypocket.update.UpdateNotifications;
import dev.skypocket.update.UpdateResolver;
import dev.skypocket.update.UpdateService;
import dev.skypocket.update.UpdateVersion;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.world.entity.player.ChatVisiblity;

import java.time.Clock;

/** Integration is explicitly opt-in until there is an approved public endpoint. */
public final class ClientUpdates {
    private static final SkyPocketLog LOG = SkyPocketLog.of("updates");
    private static UpdateService service;
    private static UpdateNotifications notifications;
    private static UpdateChat chat;
    private static long failedIgnoreSave = -1;

    private ClientUpdates() {}

    static void register() {
        int port = Integer.getInteger("skypocket.updateTestPort", 0);
        if (port < 1 || port > 65535) return;
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            var root = FabricLoader.getInstance().getConfigDir().resolve("skypocket");
            var env = environment();
            var config = ConfigManager.get().updateCheckBlock;
            service = new UpdateService(client::execute, new ManifestSource(port),
                    root.resolve("cache/local-" + port + "/updates.json"),
                    Clock.systemUTC(), env, preferences(), config.enabled);
            if (env != null) {
                chat = new UpdateChat();
                notifications = new UpdateNotifications(root.resolve("update-state.json"), env.minecraft(),
                        env.installed(), config.postUpdateNotification,
                        failure -> LOG.warn("Cannot persist update notification state", failure));
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(ClientUpdates::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            chat = null;
            if (service != null) service.close();
            service = null;
            if (notifications != null) notifications.close();
            notifications = null;
        });
    }

    private static void tick(Minecraft client) {
        if (notifications == null) return;
        var cfg = ConfigManager.get().updateCheckBlock;
        boolean ready = client.level != null && client.player != null && client.getConnection() != null
                && client.gui.screen() == null && client.gui.overlay() == null && !client.gui.hud.isHidden()
                && client.options.chatVisibility().get() != ChatVisiblity.HIDDEN
                && client.player.chatAbilities().canReceiveSystemMessages();
        notifications.deliver(service.state(), ready, cfg.postUpdateNotification, cfg.enabled && cfg.chatNotification,
                notice -> client.gui.hud.getChat().addClientSystemMessage(chat.message(notice, service.installedTag())));
    }

    public static boolean handleClick(ClickEvent event) {
        return event != null && chat != null && chat.click(event);
    }

    private static UpdateResolver.Environment environment() {
        try {
            return new UpdateResolver.Environment(UpdateVersion.parse(SkyPocketMod.version()), version("minecraft"),
                    UpdateVersion.parse(version("fabricloader")), Runtime.version().feature());
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }

    private static String version(String id) {
        return FabricLoader.getInstance().getModContainer(id)
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
    }

    private static UpdateResolver.Preferences preferences() {
        var config = ConfigManager.get().updateCheckBlock;
        config.sanitize();
        UpdateVersion ignored = null;
        if (!config.ignoredVersion.isEmpty()) {
            try {
                ignored = UpdateVersion.parse(config.ignoredVersion);
            } catch (IllegalArgumentException invalid) {
                config.ignoredVersion = "";
            }
        }
        return new UpdateResolver.Preferences(UpdateVersion.Channel.fromKey(config.channel),
                UpdateResolver.Platform.fromKey(config.platform), ignored);
    }

    public static UpdateService service() { return service; }

    public static void clearUpgrade() {
        if (notifications != null) notifications.clearUpgrade();
    }

    public static void preferencesChanged() {
        if (service != null) service.configure(preferences(), ConfigManager.get().updateCheckBlock.enabled);
    }

    public static boolean ignoreSaveFailed() {
        return failedIgnoreSave == ConfigManager.successfulSaves();
    }

    public static boolean ignore(UpdateVersion version) {
        ConfigManager.get().updateCheckBlock.ignoredVersion = version == null ? "" : version.toString();
        preferencesChanged();
        boolean saved = ConfigManager.trySave();
        failedIgnoreSave = saved ? -1 : ConfigManager.successfulSaves();
        return saved;
    }
}
