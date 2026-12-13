package dev.skypocket.gui;

import java.util.List;

/**
 * Two-level navigation node for the Click GUI sidebar.
 *
 * <p>The mod is SkyBlock-focused, so the top level is the player-facing activity domain
 * (HUD / Mining / Combat / Fishing / ESP / Render / Notification / Movement), not a
 * separate "SkyBlock" container. Features reference their leaf node via
 * {@link Feature#category()}; containers remain supported for future grouping, but
 * there are no empty placeholder categories in the tree.
 */
public final class Category {
    private final String label;
    /** Three-letter card tag; empty for {@link #ALL}. See {@link #code()}. */
    private final String code;
    private final List<Category> children;
    /** Icon shown in the sidebar, or null for nodes that have none (containers, the "all" row). */
    private final IconAtlas.Icon icon;

    /**
     * The "show everything" node.
     *
     * <p>A Category rather than a null, so the row that renders it can carry an icon like every other
     * row. It is deliberately absent from {@link #topLevel()}: it is not an activity domain, it is the
     * absence of a filter, and including it there would make it selectable as one.
     */
    public static final Category ALL = new Category("全部", "", IconAtlas.Icon.LAYERS);

    /** Top-level activity domains. */
    public static final Category HUD = new Category("HUD", "HUD", IconAtlas.Icon.MONITOR);
    public static final Category MINING = new Category("挖矿", "MIN", IconAtlas.Icon.PICKAXE);
    public static final Category COMBAT = new Category("战斗", "CBT", IconAtlas.Icon.SWORDS);
    public static final Category FISHING = new Category("钓鱼", "FSH", IconAtlas.Icon.FISH);
    public static final Category ESP = new Category("ESP", "ESP", IconAtlas.Icon.RADAR);
    public static final Category RENDER = new Category("渲染", "RND", IconAtlas.Icon.WIRE_CUBE);
    public static final Category NOTIFICATION = new Category("通知", "NTF", IconAtlas.Icon.BELL);
    public static final Category MOVEMENT = new Category("移动", "MOV", IconAtlas.Icon.RUNNING);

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

    /**
     * The icon for this node, or null when it has none.
     *
     * <p>Nullable rather than returning a placeholder: the "all" row and container rows are not
     * activities and have no icon, and drawing a generic one for them would be noise.
     */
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

    public static List<Category> topLevel() {
        return List.of(HUD, MINING, COMBAT, FISHING, ESP, RENDER, NOTIFICATION, MOVEMENT);
    }
}
