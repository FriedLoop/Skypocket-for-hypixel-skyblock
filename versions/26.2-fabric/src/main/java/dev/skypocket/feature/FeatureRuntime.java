package dev.skypocket.feature;

import dev.skypocket.hud.SlayerRadarHudElement;
import dev.skypocket.net.ClientSession;
import dev.skypocket.skyblock.slayer.SlayerBossTracker;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.function.Consumer;

/**
 * Per-start runtime handed to each feature through {@link FeatureModule#register(FeatureRuntime)}.
 *
 * <p>Features keep declaring their config and HUD metadata declaratively; this is the single place
 * where they may attach startup callbacks, per-tick work and session-scoped state. The composition
 * root only has to call {@link #start(List)} once after the catalog is registered.
 */
public final class FeatureRuntime {

    private FeatureRuntime() {
    }

    /** Runs every feature's registration hook once, in catalog order. */
    public static void start(List<FeatureModule> features) {
        FeatureRuntime runtime = new FeatureRuntime();
        // Publish a single binding snapshot before the nametag and Slayer helpers consume it.
        runtime.onInit(SlayerBossTracker::init);
        runtime.onTick(SlayerBossTracker::scan);
        runtime.onInit(dev.skypocket.render.world.VoidgloomLaserPredictionRenderer::init);
        // One editor target and renderer serve all Slayer helpers, regardless of which one is enabled.
        runtime.onInit(SlayerRadarHudElement::register);
        runtime.onTick(SlayerRadarHudElement::prepareTextures);
        for (FeatureModule feature : features) {
            if (feature != null) {
                feature.register(runtime);
            }
        }
    }

    /** Runs a startup action now that the runtime has started. */
    public void onInit(Runnable action) {
        if (action != null) {
            action.run();
        }
    }

    /** Attaches a per-client-tick callback. */
    public void onTick(Runnable action) {
        if (action != null) {
            ClientTickEvents.END_CLIENT_TICK.register(client -> action.run());
        }
    }

    /** Attaches a tick callback that needs the client instance. */
    public void onTick(Consumer<Minecraft> action) {
        if (action != null) {
            ClientTickEvents.END_CLIENT_TICK.register(action::accept);
        }
    }

    /** Registers a session-scoped holder; client init installs the session hook afterwards. */
    public void session(ClientSession.SessionScoped scoped) {
        ClientSession.register(scoped);
    }
}
