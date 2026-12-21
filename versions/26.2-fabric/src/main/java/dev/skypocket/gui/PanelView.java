package dev.skypocket.gui;

import java.util.List;

/** The inputs for the panel's filtered card list and scroll extent. */
public record PanelView(Feature viewingFeature, Category selected, String search, List<Feature> features) {
}
