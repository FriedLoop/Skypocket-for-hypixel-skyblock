package dev.skypocket.gui;

import java.util.Locale;

import java.util.ArrayList;
import java.util.List;

import static dev.skypocket.render.gui.GuiPixels.deviceStep;
import static dev.skypocket.render.gui.GuiPixels.scissorRow;

/**
 * Where everything in the Click GUI panel is, and what the mouse is over.
 *
 * <p>Split out of {@code OneClickScreen} (see {@link PanelView}): the panel's design constants and
 * every pure "what is where / what is under the cursor" query live here, so the drawing code, the
 * hit tests and the cache key all ask the same source instead of each re-deriving positions. Every
 * method is static and reads only its arguments, which makes the geometry testable in isolation.
 */
public final class PanelGeometry {
    // ---- panel ----
    // The design canvas is calibrated directly in current design units.
    public static final int PANEL_W = 1348;
    public static final int PANEL_H = 810;
    public static final int ROUND = 16;

    // ---- tab bar ----
    /**
     * Height of the top strip.
     *
     * <p>The strip holds identity only - logo and title. The two main tabs that used to sit at its
     * right end were removed when the settings entry moved to the footer, so none of the tab's own
     * geometry (width, height, gap, margin) is left to describe.
     */
    public static final int TAB_BAR_H = 78;

    // ---- cards ----
    public static final int CARD_W = 308;
    public static final int CARD_H = 194;
    public static final int CARD_GAP = 24;
    public static final int ICON_SIZE = 62;
    /** Horizontal padding of the card grid inside the content pane. */
    private static final int CARD_GRID_PAD = 40;

    /**
     * Card contents, in panel-local units relative to the card's top-left.
     *
     * <p>Deliberately in one place: the icon, title and the two card buttons are drawn by the
     * renderer and hit-tested by {@link #hoveredCardKey} / the screen's click handler, and
     * hard-coding the same offsets in both places meant that changing one silently broke the other
     * (the interaction area drifting away from what is drawn).
     */
    public static final int CARD_PAD = 20;
    public static final int CARD_TITLE_X = CARD_PAD + ICON_SIZE + CARD_PAD;
    /** Title width: up to the card's right padding. */
    public static final int CARD_TITLE_MAX_W = CARD_W - CARD_TITLE_X - CARD_PAD;
    /**
     * Lines a card title may wrap to before it is ellipsised.
     *
     * <p>A long name wraps instead of truncating; only a name that needs more than this many lines
     * falls back to an ellipsis.
     *
     * <p>The title block is centred on {@link ICON_SIZE}'s midpoint rather than pinned to a top
     * offset, so this budget is a block height, not a coordinate: three lines is 54px, which is also
     * what two lines plus the tag row below measure, so the two cases share one centre.
     */
    public static final int CARD_TITLE_MAX_LINES = 3;

    // ---- card tags ----
    /**
     * The tag row under a card's title.
     *
     * <p>A row of its own rather than something beside the title, because three tags cost about
     * 116px of the title column's 186 - they would leave a title too narrow to read. On their own
     * row the title keeps its full width and the tags cost only vertical space.
     *
     * <p>There is no {@code CARD_TAG_ROW_Y}: the row's top is derived at paint time from the
     * measured line height, so the title-plus-tags block stays centred on the icon even if the font's
     * line height changes. See {@code ModuleCard.paint}.
     */
    public static final int CARD_TAG_H = 16;
    /** Space between the last title line and the tag row. */
    public static final int CARD_TAG_ROW_GAP = 2;
    /** Horizontal padding inside a tag, on each side. */
    public static final int CARD_TAG_PAD_X = 5;
    /** Space between two tags. */
    public static final int CARD_TAG_GAP = 4;
    /** Corner radius of a tag's outline. */
    public static final float CARD_TAG_RADIUS = 4f;
    /**
     * Tag text scale. Smaller than the 0.82 used for body secondary text: a tag is three capitals in
     * a 16px pill, and at 0.82 the letters crowd the outline.
     */
    public static final float CARD_TAG_SCALE = 0.72f;
    /**
     * Lines a title may use while the tag row is present.
     *
     * <p>Two instead of three: the tag row occupies the height of the third line ({@code 2 + 16} =
     * one 18px line), so the block stays the same height and the same centre either way. A card with
     * no tags keeps {@link #CARD_TITLE_MAX_LINES}.
     */
    public static final int CARD_TITLE_MAX_LINES_WITH_TAGS = 2;
    public static final int CARD_BTN_X = CARD_PAD;
    public static final int CARD_BTN_Y = 92;
    public static final int CARD_BTN_W = CARD_W - CARD_PAD * 2;
    public static final int CARD_BTN_H = 36;
    public static final int CARD_STATUS_X = CARD_PAD;
    public static final int CARD_STATUS_Y = 140;
    public static final int CARD_STATUS_W = CARD_W - CARD_PAD * 2;
    public static final int CARD_STATUS_H = 32;
    /** Live warning badge in the card's top-right corner (for example the widget hint). */
    public static final int CARD_WARN_SIZE = 18;
    public static final int CARD_WARN_X = CARD_W - CARD_PAD - CARD_WARN_SIZE;
    public static final int CARD_WARN_Y = CARD_PAD - 4;

    // ---- sidebar ----
    public static final int SIDEBAR_W = 290;
    public static final int SIDEBAR_ITEM_H = 44;

    /**
     * Icon size in a sidebar row.
     *
     * <p>Same 24px the footer button uses, which is what the icon set is drawn for. The row is 44px
     * tall, so this leaves 10px of air above and below.
     */
    public static final int SIDEBAR_ICON_SIZE = 24;

    /** Gap between a sidebar row's icon and its label. */
    public static final int SIDEBAR_ICON_GAP = 10;
    /** Top of the first sidebar row (below the tab bar). */
    public static final int SIDEBAR_TOP = TAB_BAR_H + 16;

    // ---- search box and navigation ----
    //
    // They belong to the top bar now, not to the content column: the bar holds identity (logo, title)
    // on the left and the navigation tools on the right, and the content column starts directly below
    // it. Their x positions are unchanged - the sidebar still decides where the column begins.
    public static final int SEARCH_H = 36;
    /** Vertically centred in the top bar. */
    public static final int SEARCH_Y = (TAB_BAR_H - SEARCH_H) / 2;
    /** Back/forward buttons sit where the search box used to start. */
    public static final int NAV_SIZE = 36;
    /** The navigation chevrons use the same 24px icon size as the sidebar and footer icons. */
    public static final int NAV_ICON_SIZE = 24;
    public static final int NAV_GAP = 8;
    public static final int NAV_X = SIDEBAR_W + 32;
    public static final int SEARCH_X = NAV_X + (NAV_SIZE + NAV_GAP) * 2;
    public static final int SEARCH_W = PANEL_W - SIDEBAR_W - 64 - (NAV_SIZE + NAV_GAP) * 2;
    /** Leading search icon inside the search field: 18px glyph, 11px from the left edge. */
    public static final int SEARCH_ICON_INSET = 11;
    public static final int SEARCH_ICON_SIZE = 18;
    /** Gap between the search icon and the placeholder/text. */
    public static final int SEARCH_ICON_GAP = 8;

    /**
     * Top of the content area.
     *
     * <p>Both pages start here. The value used to differ per page because the search box lived inside
     * the content column and shorter pages pulled their content up beside it; the search box moved to
     * the top bar, so nothing is left above the content except the bar itself.
     */
    public static final int CONTENT_TOP = TAB_BAR_H + 16;

    // ---- footer ----
    public static final int FOOTER_H = 70;
    /** The content scissor ends exactly at the footer's top edge, so cards are cut there. */
    public static final int CONTENT_BOTTOM = FOOTER_H;
    /**
     * Footer buttons, aligned to the sidebar's selected-row highlight.
     *
     * <p>The highlight is drawn by the homepage as {@code Rect(16, y, SIDEBAR_W - 32, ...)}, so the
     * row it marks spans x=16..274. The two footer buttons start and end on that same span, which is
     * what makes them read as belonging to the sidebar column rather than floating.
     *
     * <pre>
     *   16                                        274
     *   [ HUD 位置 ][8][ gear ]   214 + 8 + 36 = 258
     * </pre>
     */
    public static final int FOOTER_ROW_LEFT = 16;
    public static final int FOOTER_ROW_WIDTH = SIDEBAR_W - 32;
    public static final int FOOTER_BTN_H = 36;
    /** Square, so its height and width are both {@link #FOOTER_BTN_H}. */
    public static final int FOOTER_GEAR_SIZE = FOOTER_BTN_H;

    /**
     * Gap between the gear button's edge and the icon inside it.
     *
     * <p>Leaves a 24px icon in a 36px button. 24 is the size the icon set is designed for: the
     * sources are Lucide's 24-unit grid, and the atlas is rendered at that size. It is also the
     * largest an icon can be in this button while staying clear of the rounded corners.
     */
    public static final int FOOTER_GEAR_INSET = 6;
    /**
     * Gap between the HUD position button's edge and the icon inside it.
     *
     * <p>The same 6 as {@link #FOOTER_GEAR_INSET}, so the two footer buttons share an icon rhythm
     * and the same 24px glyph size. The label sits {@link #FOOTER_BTN_ICON_GAP} to its right.
     */
    public static final int FOOTER_BTN_INSET = 6;
    /** Gap between the HUD position button's icon and its label. */
    public static final int FOOTER_BTN_ICON_GAP = 6;
    /** Gap between the two footer buttons. */
    public static final int FOOTER_BTN_GAP = 8;
    public static final int FOOTER_BTN_W =
            FOOTER_ROW_WIDTH - FOOTER_GEAR_SIZE - FOOTER_BTN_GAP;
    public static final int FOOTER_BTN_X = FOOTER_ROW_LEFT;
    public static final int FOOTER_GEAR_X = FOOTER_BTN_X + FOOTER_BTN_W + FOOTER_BTN_GAP;

    /**
     * The GitHub button, pinned to the footer's right edge.
     *
     * <p>Deliberately not derived from {@link #FOOTER_ROW_WIDTH}: that span is measured from
     * {@code SIDEBAR_W} and describes the sidebar column the other two buttons align to. This one
     * belongs to the opposite edge of the panel, so it is measured from {@link #PANEL_W} - sharing
     * the arithmetic would tie it to a width it has nothing to do with.
     *
     * <p>Same size as the gear so the two read as one row, and inset by the same
     * {@link #FOOTER_ROW_LEFT} the left side uses, which makes the two margins mirror each other.
     */
    public static final int FOOTER_GITHUB_SIZE = FOOTER_BTN_H;
    public static final int FOOTER_GITHUB_X = PANEL_W - FOOTER_ROW_LEFT - FOOTER_GITHUB_SIZE;

    /**
     * The Modrinth button, immediately left of the GitHub one.
     *
     * <p>Derived from {@link #FOOTER_GITHUB_X} backwards through {@link #FOOTER_BTN_GAP} rather than
     * from {@link #PANEL_W} directly, so the two brand buttons stay {@code FOOTER_BTN_GAP} apart
     * whatever the panel width becomes - the same gap the sidebar's two buttons use.
     */
    public static final int FOOTER_MODRINTH_SIZE = FOOTER_BTN_H;
    public static final int FOOTER_MODRINTH_X =
            FOOTER_GITHUB_X - FOOTER_MODRINTH_SIZE - FOOTER_BTN_GAP;

    private PanelGeometry() {
    }

    // ---- fixed positions -------------------------------------------------------------------

    /** Top of the footer's entry button, centred in the footer strip. */
    public static int footerBtnY() {
        return PANEL_H - FOOTER_H + (FOOTER_H - FOOTER_BTN_H) / 2;
    }

    /** Width of the card/settings pane to the right of the sidebar. */
    public static int contentWidth() {
        return PANEL_W - SIDEBAR_W;
    }

    /** Columns of cards that fit in the content pane. */
    public static int columns() {
        return Math.max(1, (contentWidth() - CARD_GRID_PAD * 2 + CARD_GAP) / (CARD_W + CARD_GAP));
    }

    /** Left edge of a card row holding {@code rowCount} cards (rows are centred). */
    public static int cardRowLeft(int rowCount) {
        int rowW = rowCount * (CARD_W + CARD_GAP) - CARD_GAP;
        return SIDEBAR_W + (contentWidth() - rowW) / 2;
    }

    // ---- content area ----------------------------------------------------------------------

    /**
     * Top of the content area: directly under the top bar.
     *
     * <p>Takes a view for historical reasons - it used to differ per page, and used to sit below the
     * search box. Both of those are gone: the search box moved into the top bar, and every page starts
     * at the same row.
     */
    public static int contentTop(PanelView view) {
        return CONTENT_TOP;
    }

    /**
     * Device row (device pixels below the panel's top) where the content area ends - the row the
     * content scissor really reaches.
     *
     * <p>A scissor can only end on a whole gui-scaled unit, so its row is a multiple of
     * {@code guiScale} device pixels. That is why the body gradient, the sidebar pieces, the footer
     * strip and the scissor itself are all drawn against <em>this device row</em> rather than a
     * design coordinate: a design coordinate snaps to a device row of its own, generally one pixel
     * away from the scissor's, and the round trip design -> device -> design cannot recover it.
     */
    public static int contentBottomRow() {
        return scissorRow(PANEL_H - CONTENT_BOTTOM);
    }

    /** Bottom of the content area in design units, for hit tests; see {@link #contentBottomRow()}. */
    public static int contentBottom() {
        return Math.round(contentBottomRow() / deviceStep());
    }

    /**
     * Largest scroll offset: the content height (which depends on the page) minus what fits.
     * {@code settingsHeight} is the screen's settings-widget stack height, which depends on the
     * built widgets rather than on this class.
     */
    public static int maxScroll(PanelView view, int settingsHeight) {
        int visible = contentBottom() - contentTop(view);
        int content;
        if (view.viewingFeature() == null) {
            int count = visibleFeatures(view).size();
            int rows = (count + columns() - 1) / columns();
            content = rows * (CARD_H + CARD_GAP);
        } else {
            // 30 for the title line plus the 28 the rows are offset by, so the last row can be reached.
            content = 30 + 28 + view.viewingFeature().settingsHeight();
        }
        return Math.max(0, content - visible);
    }

    // ---- hit tests -------------------------------------------------------------------------

    /** Panel-local point inside the panel's rectangle. */
    public static boolean inPanel(double lx, double ly) {
        return lx >= 0 && lx < PANEL_W && ly >= 0 && ly < PANEL_H;
    }

    /**
     * Panel-local point inside the panel body: the panel minus the two translucent strips
     * (the tab bar above, the footer below).
     */
    public static boolean inBody(double lx, double ly) {
        return inPanel(lx, ly) && ly >= TAB_BAR_H && ly < contentBottom();
    }

    /** Features matching the selected category and the search text. */
    public static List<Feature> visibleFeatures(PanelView view) {
        String q = view.search().trim().toLowerCase(Locale.ROOT);
        List<Feature> result = new ArrayList<>();
        for (Feature f : view.features()) {
            boolean matchCategory = view.selected() == null || view.selected().contains(f.category());
            boolean matchSearch = q.isEmpty() || matchesSearch(f, q);
            if (matchCategory && matchSearch) {
                result.add(f);
            }
        }
        return result;
    }

    /** Shared search predicate for the card grid and the sidebar count badges. */
    private static boolean matchesSearch(Feature feature, String q) {
        return feature.matchesName(q) || feature.matchesAnySetting(q) || feature.matchesTag(q);
    }

    /**
     * Number of features in {@code category} matching {@code query}.
     *
     * <p>{@link Category#ALL} (or null) counts every feature; any other category counts features
     * whose category it contains. Matching uses the same predicate as {@link #visibleFeatures}, so
     * the badge and the grid can never disagree about what a query matches.
     */
    public static int countFeatures(Category category, String query, List<Feature> features) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        boolean all = category == null || category == Category.ALL;
        int count = 0;
        for (Feature f : features) {
            if (!all && !category.contains(f.category())) {
                continue;
            }
            if (q.isEmpty() || matchesSearch(f, q)) {
                count++;
            }
        }
        return count;
    }

}
