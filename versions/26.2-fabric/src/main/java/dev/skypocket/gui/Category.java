package dev.skypocket.gui;

import java.util.List;

/** Sidebar filters. Only functional categories are assigned to modules. */
public final class Category {
    private final String label;
    /** Three-letter card tag; empty for {@link #ALL}. See {@link #code()}. */
    private final String code;
    private final List<Category> children;
    /** Icon shown beside the category label. */
    private final IconAtlas.Icon icon;

    /** Selecting All clears the category filter. */
    public static final Category ALL = new Category("全部", "", IconAtlas.Icon.LAYERS);
    public static final Category ENABLED = new Category("已启用", "ON", IconAtlas.Icon.CIRCLE_CHECK);
    public static final Category RECENT = new Category("最近使用", "REC", IconAtlas.Icon.LIST_CLOCK);

    /** Functional categories. */
    public static final Category HUD = new Category("HUD", "HUD", IconAtlas.Icon.MONITOR);
    public static final Category MINING = new Category("挖矿", "MIN", IconAtlas.Icon.PICKAXE);
    public static final Category COMBAT = new Category("战斗", "CBT", IconAtlas.Icon.SWORDS);
    public static final Category FISHING = new Category("钓鱼", "FSH", IconAtlas.Icon.FISH);
    public static final Category VISIBILITY = new Category("可见性", "VIS", IconAtlas.Icon.EYE);
    public static final Category RENDER = new Category("渲染", "RND", IconAtlas.Icon.WIRE_CUBE);
    public static final Category UTILITIES = new Category("实用工具", "UTL", IconAtlas.Icon.TOOL_CASE);

    record Section(String title, List<Category> categories) {}

    static final List<Section> SECTIONS = List.of(
            new Section("快捷访问", List.of(ALL, ENABLED, RECENT)),
            new Section("玩法", List.of(COMBAT, MINING, FISHING)),
            new Section("通用", List.of(HUD, VISIBILITY, RENDER, UTILITIES)));

    private Category(String label, String code, IconAtlas.Icon icon, Category... children) {
        this.label = label;
        this.code = code;
        this.icon = icon;
        this.children = List.of(children);
    }

    /** Localized display name key (Chinese literal). */
    public String label() {
        return label;
    }

    /**
     * Three-letter tag shown on a module card, e.g. {@code HUD}, {@code CBT}.
     *
     * <p>Deliberately not localised: it is an abbreviation inside a small pill, and three letters
     * that change with the language would break both the fixed tag width and the reader's ability to
     * scan a grid of cards. The full localised name is still what the sidebar shows.
     *
     * <p>Empty for {@link #ALL}, which is not an activity domain - a card tagged "ALL" would say
     * nothing, since every card belongs to all of them.
     */
    public String code() {
        return code;
    }

    public IconAtlas.Icon icon() {
        return icon;
    }

    public List<Category> children() {
        return children;
    }

    /** A container has child categories; a leaf holds features directly. */
    public boolean isContainer() {
        return !children.isEmpty();
    }

    /** Whether {@code node} is this category or one of its descendants. */
    public boolean contains(Category node) {
        if (node == this) {
            return true;
        }
        for (Category child : children) {
            if (child.contains(node)) {
                return true;
            }
        }
        return false;
    }

}
