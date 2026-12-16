package dev.skypocket.gui;

import dev.skypocket.SkyPocketLog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Global registry of Click GUI features, populated once by {@code FeatureCatalog.registerAll()}.
 */
public final class ModuleRegistry {
    private static final SkyPocketLog LOGGER = SkyPocketLog.of("module");
    private static final List<Feature> FEATURES = new ArrayList<>();
    private static final List<Feature> VIEW = Collections.unmodifiableList(FEATURES);

    private ModuleRegistry() {
    }

    public static void register(Feature feature) {
        if (feature == null || feature.id() == null || feature.id().isEmpty()) {
            LOGGER.error("refusing to register a feature with no id: {}", feature);
            return;
        }
        for (Feature existing : FEATURES) {
            if (existing.id().equals(feature.id())) {
                LOGGER.error("duplicate feature id '{}' ignored (already registered by {})",
                        feature.id(), existing.getClass().getName());
                return;
            }
        }
        FEATURES.add(feature);
    }

    public static List<Feature> features() {
        return VIEW;
    }

    /**
     * The feature with this id, or null.
     *
     * <p>Used by the HUD position editor's settings card: a HUD element belongs to a feature, and the card
     * shows that feature's settings without going through the panel.
     */
    public static Feature byId(String id) {
        for (Feature feature : FEATURES) {
            if (feature.id().equals(id)) {
                return feature;
            }
        }
        return null;
    }

}
