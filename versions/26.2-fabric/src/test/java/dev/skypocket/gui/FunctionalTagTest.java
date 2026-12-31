package dev.skypocket.gui;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.feature.ModuleAdapter;
import dev.skypocket.feature.modules.ClockFeature;
import dev.skypocket.feature.modules.ItemGlowFeature;
import dev.skypocket.gui.theme.GuiTheme;
import dev.skypocket.gui.theme.ThemeStore;
import dev.skypocket.i18n.Localization;
import dev.skypocket.render.font.AtlasText.Ink;
import dev.skypocket.ui.Style;
import org.junit.jupiter.api.Test;
import org.junit.platform.commons.support.ReflectionSupport;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class FunctionalTagTest {
    private static List<String> ids(List<Feature> features, String query) {
        return SearchResult.matchingFeatures(features, query).stream().map(Feature::id).sorted().toList();
    }

    @Test void searchAndCountsUseOnlyDeclaredCapabilitiesInBothLanguages() throws Exception {
        var types = ReflectionSupport.findAllClassesInPackage(ClockFeature.class.getPackageName(),
                FeatureModule.class::isAssignableFrom, name -> name.endsWith("Feature"));
        List<Feature> features = new ArrayList<>();
        for (var type : types) {
            features.add(ModuleAdapter.adapt((FeatureModule) type.getDeclaredConstructor().newInstance()));
        }
        var previous = ConfigManager.get().language;
        try {
            for (String language : List.of("zh_cn", "en_us")) {
                ConfigManager.get().language = language;
                assertEquals(List.of("dragon_glow", "hitbox", "item_glow", "player_glow", "spider_slayer_helper"), ids(features, "esp"));
                assertEquals(List.of("toggle_sprint"), ids(features, "MOV"));
                assertEquals(List.of("legendary_sea_creature_warning", "mention_alert", "mining_ability_reminder"),
                        ids(features, "NtF"));
                assertEquals(List.of("mention_alert"), ids(features, "NTF UTL"));
                assertEquals(List.of("mining_ability_reminder"), ids(features, "min ntf"));
                assertEquals(List.of("dragon_glow", "item_glow", "spider_slayer_helper"), ids(features, "ESP SKB"));
                assertEquals(1, PanelGeometry.countFeatures(Category.COMBAT, "ESP", features));
                assertEquals(4, PanelGeometry.countFeatures(Category.VISIBILITY, "ESP", features));
                assertEquals(1, PanelGeometry.countFeatures(Category.FISHING, "ntf", features));
                assertTrue(ids(features, "vis esp mov").isEmpty());
                assertTrue(SearchResult.find(features, "ESP").stream().allMatch(r -> r.setting() == null));
                assertFalse(SearchResult.find(features, "ESP 发光颜色").isEmpty());
            }
        } finally {
            ConfigManager.get().language = previous;
        }
    }

    @Test void cardOrderAndLiveFunctionalTintAreIndependentOfPrimary() {
        var tags = FeatureTags.of(ModuleAdapter.adapt(new ItemGlowFeature()));
        assertEquals(List.of("SKB", "VIS", "ESP"), tags.stream().map(FeatureTags.Tag::text).toList());
        var saved = GuiTheme.current();
        try {
            GuiTheme.use(GuiTheme.DARK);
            assertEquals(0xFFB69CFF, tags.getLast().color());
            GuiTheme.use(ThemeStore.withColor(GuiTheme.DARK, "functionalTag", 0xFF3377CC));
            assertEquals(0xFF3377CC, tags.getLast().color());
            assertEquals(GuiTheme.DARK.primary(), tags.get(1).color());
            for (var tag : FeatureTag.values()) assertFalse(Localization.english(tag.label()).isBlank());
            assertFalse(Localization.english(ThemeStore.tokenDescription("functionalTag")).isBlank());
        } finally {
            GuiTheme.use(saved);
        }
    }

    @Test void cachedTagsTranslateScopeStatusCategoryAndFunctionOnHover() {
        String previous = ConfigManager.get().language;
        try {
            ConfigManager.get().language = "zh_cn";
            var tags = FeatureTags.of(ModuleAdapter.adapt(new ItemGlowFeature()).markWip());
            assertEquals(List.of("SKB", "WIP", "VIS", "ESP"), tags.stream().map(FeatureTags.Tag::text).toList());
            assertEquals(List.of("此模块为 SkyBlock 模块", "此模块正在开发中", "此模块属于可见性分类", "实体发光或碰撞箱显示"),
                    tags.stream().map(FeatureTags.Tag::tooltip).toList());
            ConfigManager.get().language = "en_us";
            assertEquals(List.of("This is a SkyBlock module.", "This module is under development.",
                            "This module belongs to the Visibility category.", "Entity glow or hitbox display"),
                    tags.stream().map(FeatureTags.Tag::tooltip).toList());
        } finally {
            ConfigManager.get().language = previous;
        }
    }

    @Test void everyCategoryUsesItsFullLocalizedName() {
        String previous = ConfigManager.get().language;
        try {
            for (var category : List.of(Category.COMBAT, Category.MINING, Category.FISHING,
                    Category.HUD, Category.VISIBILITY, Category.RENDER, Category.UTILITIES)) {
                var feature = new Module("test", "Example", category, () -> true, ignored -> {}, List.of());
                var tag = FeatureTags.of(feature).getFirst();
                ConfigManager.get().language = "zh_cn";
                assertEquals("此模块属于" + category.label() + "分类", tag.tooltip());
                ConfigManager.get().language = "en_us";
                String label = category == Category.HUD ? "HUD" : Localization.english(category.label());
                assertFalse(label.isBlank());
                assertEquals("This module belongs to the " + label + " category.", tag.tooltip());
            }
        } finally {
            ConfigManager.get().language = previous;
        }
    }

    @Test void badgesReserveGearSpaceAndEachPillHasItsOwnHitTarget() {
        for (int count : List.of(1, 2, 3)) {
            var functions = Set.copyOf(List.of(FeatureTag.values()).subList(0, count));
            var feature = new Module("example", "Long module title for layout", Category.VISIBILITY,
                    () -> true, v -> {}, List.of(), functions).markSkyBlockOnly();
            if (count > 1) feature.markWip();
            for (var layout : CardLayout.values()) {
                var card = new ModuleCard(feature, layout, () -> {}, () -> {},
                        Style.builder().width(308).height(layout.height).build(), Ui2Theme.palette());
                for (float factor : new float[]{0.75f, 1f, 1.25f, 2f}) {
                    var c = card.caption(factor, 18, (text, scale) -> text.length() * 10f * scale,
                            (text, scale) -> new Ink(0, 1, 39 * scale, 10));
                    assertEquals(count + (count == 1 ? 2 : 3), c.badges().size());
                    assertTrue(c.top() >= 0);
                    var last = c.badges().getLast();
                    assertTrue(c.tagY() + last.rowY() + 16 <= 92);
                    if (count == 1) {
                        assertEquals(0, last.rowY());
                        assertEquals(PanelGeometry.CARD_TAG_SCALE, last.scale());
                    }
                    if (count == 3 && layout == CardLayout.COMPACT) assertTrue(last.rowY() > 0);
                    for (var badge : c.badges()) {
                        assertTrue(badge.x() + badge.width() <= (layout == CardLayout.COMPACT ? 212 : 288));
                        var hit = card.badgeAt(badge.x() + 1, Math.round(c.tagY()) + badge.rowY() + 2);
                        assertSame(badge, hit);
                        assertNull(card.badgeAt(badge.x() + badge.width(), Math.round(c.tagY()) + badge.rowY() + 2));
                        assertNull(card.badgeAt(badge.x() + 1, Math.round(c.tagY()) + badge.rowY() + PanelGeometry.CARD_TAG_H));
                    }
                }
            }
        }
    }
}
