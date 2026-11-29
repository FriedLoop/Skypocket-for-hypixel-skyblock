package dev.skypocket.hud;

import dev.skypocket.config.ModConfig;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ObjIntConsumer;
import java.util.function.ToIntFunction;

/**
 * Keeps the stored HUD positions aligned when the GUI scale - or window size - changes, and pulls any
 * element that ends up entirely off-screen back to a default so it can never be lost.
 *
 * <p>Positions are absolute pixels, so a GUI-scale change would otherwise strand them; they are rescaled
 * by the old/new gui-scaled dimension ratio once the change is detected.
 *
 * <p>The elements live in one table (see {@link #REPAIRED} and {@link #BARS}). They used to be written
 * out by hand here - 56 assignments across the two passes - which meant adding a HUD element required
 * remembering this file as well, and forgetting it was invisible until a player resized their window and
 * the new element stayed where it was. The invariant that makes this safe to table-drive: the defaults
 * below are exactly the literals the hand-written version used, so a resize repairs to the same places.
 */
public final class HudPositionSync {
    private static int lastGuiWidth = -1;
    private static int lastGuiHeight = -1;

    /** One element's stored position, plus where it goes when it is found off-screen. */
    private record Entry(ToIntFunction<ModConfig> x, ObjIntConsumer<ModConfig> setX,
                         ToIntFunction<ModConfig> y, ObjIntConsumer<ModConfig> setY,
                         int defaultX, int defaultY) {
    }

    /**
     * The elements repaired one by one, in the order the hand-written version repaired them.
     *
     * <p>Order matters only for readability - except that the bars are deliberately not in this list:
     * they are a set, and one member out of reach resets the whole set (see {@link #BARS}).
     *
     * <p>An element that has migrated onto a {@link HudSpec} is listed through {@link #spec(String)}
     * instead of {@link #entry}. Its reader, writer and fallback position then all come from the
     * feature's own declaration, so there is one place to change and no way for the two to disagree.
     */
    private static final List<Entry> REPAIRED = List.of(
            // Migrated: position, scale and fallback position all live on the feature's HudSpec.
            spec("CLOCK"),
            spec("DAY_COUNT"),
            spec("MINING_ABILITY"),
            spec("MINING_ABILITY_SUBTITLE"),
            spec("FPS_TPS_PING"),
            spec("COMMISSION"),
            // Not migrated yet: these eleven still carry their own literals.
            entry(c -> c.skillDisplayBlock.skillDisplayX, (c, v) -> c.skillDisplayBlock.skillDisplayX = v,
                    c -> c.skillDisplayBlock.skillDisplayY, (c, v) -> c.skillDisplayBlock.skillDisplayY = v, 10, 130),
            entry(c -> c.drillFuelBarBlock.drillFuelBarX, (c, v) -> c.drillFuelBarBlock.drillFuelBarX = v,
                    c -> c.drillFuelBarBlock.drillFuelBarY, (c, v) -> c.drillFuelBarBlock.drillFuelBarY = v, 10, 150),
            entry(c -> c.thunderBottleBlock.thunderBottleX, (c, v) -> c.thunderBottleBlock.thunderBottleX = v,
                    c -> c.thunderBottleBlock.thunderBottleY, (c, v) -> c.thunderBottleBlock.thunderBottleY = v, 10, 198),
            entry(c -> c.itemPickupLogBlock.pickupLogX, (c, v) -> c.itemPickupLogBlock.pickupLogX = v,
                    c -> c.itemPickupLogBlock.pickupLogY, (c, v) -> c.itemPickupLogBlock.pickupLogY = v, 10, 220),
            stat(StatTextHudElement.Kind.DEFENSE, 10, 70),
            stat(StatTextHudElement.Kind.SPEED, 10, 90),
            stat(StatTextHudElement.Kind.VITALITY, 10, 110),
            stat(StatTextHudElement.Kind.HEALTH, 100, 221),
            stat(StatTextHudElement.Kind.MANA, 335, 221));

    /** The bars. Their defaults are not per bar: {@link StatsBarHudElement#resetToDefaults} owns them. */
    private static final List<Entry> BARS = bars();

    private HudPositionSync() {
    }

    private static Entry entry(ToIntFunction<ModConfig> x, ObjIntConsumer<ModConfig> setX,
                               ToIntFunction<ModConfig> y, ObjIntConsumer<ModConfig> setY,
                               int defaultX, int defaultY) {
        return new Entry(x, setX, y, setY, defaultX, defaultY);
    }

    /**
     * A migrated element's entry, built from its {@link HudSpec}.
     *
     * <p>{@code HudSpec}'s accessors take {@code Object} so the type can live in this package without
     * depending on {@code config}; {@code ModConfig} is an {@code Object}, so the adapters below are
     * a widening conversion and never a cast.
     *
     * <p>A missing spec throws rather than returning null. Reaching this method means the target was
     * declared as migrated, and the only way the registry is still empty is that features did not
     * register - which used to be possible (registration happened on first panel construction, long
     * after the HUD started drawing). Failing loudly at class-initialisation names the element,
     * where a null would silently drop one element's resize handling for the session.
     */
    private static Entry spec(String targetName) {
        HudSpec spec = HudSpecRegistry.byTarget(targetName);
        if (spec == null) {
            throw new IllegalStateException("HUD target '" + targetName + "' has no HudSpec; "
                    + "features must register before the HUD starts drawing (see SkyPocketMod)");
        }
        return new Entry(
                cfg -> spec.x(cfg), (cfg, value) -> spec.setX(cfg, value),
                cfg -> spec.y(cfg), (cfg, value) -> spec.setY(cfg, value),
                spec.defaultX(), spec.defaultY());
    }

    /** A stat text row, using the shared accessors so the field names live in one place. */
    private static Entry stat(StatTextHudElement.Kind kind, int defaultX, int defaultY) {
        return entry(c -> StatTextHudElement.x(c, kind), (c, v) -> StatTextHudElement.setX(c, kind, v),
                c -> StatTextHudElement.y(c, kind), (c, v) -> StatTextHudElement.setY(c, kind, v),
                defaultX, defaultY);
    }

    /** A bar, ditto. The defaults are unused: the set is reset together. */
    private static Entry bar(StatsBarHudElement.Kind kind) {
        return entry(c -> StatsBarHudElement.x(c, kind),
                (c, v) -> StatsBarHudElement.setX(c, kind, v),
                c -> StatsBarHudElement.y(c, kind),
                (c, v) -> StatsBarHudElement.setY(c, kind, v), 0, 0);
    }

    private static List<Entry> bars() {
        List<Entry> list = new ArrayList<>(StatsBarHudElement.Kind.values().length);
        for (StatsBarHudElement.Kind kind : StatsBarHudElement.Kind.values()) {
            list.add(bar(kind));
        }
        return List.copyOf(list);
    }

    /** Every element whose position is carried across a GUI-size change. */
    private static List<Entry> scaled() {
        List<Entry> all = new ArrayList<>(REPAIRED.size() + BARS.size());
        all.addAll(REPAIRED);
        all.addAll(BARS);
        return all;
    }

    /** Call once per frame before rendering the HUD elements. */
    public static void sync(Minecraft mc, ModConfig cfg) {
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();
        if (lastGuiWidth > 0 && lastGuiHeight > 0 && (w != lastGuiWidth || h != lastGuiHeight)) {
            float sx = (float) w / lastGuiWidth;
            float sy = (float) h / lastGuiHeight;
            for (Entry e : scaled()) {
                e.setX().accept(cfg, Math.round(e.x().applyAsInt(cfg) * sx));
                e.setY().accept(cfg, Math.round(e.y().applyAsInt(cfg) * sy));
            }
            // Rescaling can land an element outside the new bounds even though it was inside the old
            // ones (a narrow window shrinks the far edge faster than the near one). Clamp once, here,
            // rather than letting the per-frame repair below decide: that one resets the whole
            // position to its default, which throws away a placement the player chose.
            clampIntoView(cfg, w, h);
        }
        lastGuiWidth = w;
        lastGuiHeight = h;
        // Kept as a last resort: clampIntoView handles the ordinary cases (a drag, a resize), and
        // this only fires for a position the clamp never saw - a hand-edited config, say.
        repairOffScreen(cfg, w, h);
    }

    /**
     * Pulls every element's origin back inside the screen, keeping its position otherwise.
     *
     * <p>Replaces the old "reset it to the default" repair. That rule was too destructive for the
     * case it actually fires in: a player who dragged an element to a corner and then shrank the
     * window lost the placement entirely, when moving it a few pixels inward would have done.
     *
     * <p>Only the <em>origin</em> is constrained, so an element can still hang off the right and
     * bottom edges - the same way a HUD element at the very corner is expected to. Constraining the
     * whole box needs each element's width and height, which only the element itself knows; that
     * arrives with the layout work, and this is the hook it will extend.
     */
    public static void clampIntoView(ModConfig cfg, int w, int h) {
        for (Entry e : scaled()) {
            int x = e.x().applyAsInt(cfg);
            int y = e.y().applyAsInt(cfg);
            int cx = clampOrigin(x, w);
            int cy = clampOrigin(y, h);
            if (cx != x) {
                e.setX().accept(cfg, cx);
            }
            if (cy != y) {
                e.setY().accept(cfg, cy);
            }
        }
    }

    /**
     * Clamps one origin coordinate into the screen.
     *
     * <p>The upper bound is {@code extent - 1}, not {@code extent}: vanilla draws at
     * {@code x == guiScaledWidth} entirely off the right edge, and the old {@code x > w} test let
     * exactly that value through. Restricting to {@code extent - 1} guarantees at least one pixel
     * column is on screen, which is what makes the element findable and draggable again.
     */
    public static int clampOrigin(int value, int extent) {
        int max = Math.max(0, extent - 1);
        return Math.max(0, Math.min(max, value));
    }

    /** Whether the stored origin is outside the screen even after a clamp would have been due. */
    private static boolean offScreen(int x, int y, int w, int h) {
        return x < 0 || y < 0 || x >= w || y >= h;
    }

    /**
     * Last-resort recovery for a position that is still off-screen.
     *
     * <p>This used to run every frame and reset the element to its default. With
     * {@link #clampIntoView} doing the work, the only way to arrive here is a value that the clamp
     * did not see - an element whose stored position is read through a path the clamp does not
     * cover, or a config edited by hand. Resetting is the correct answer for those; it should never
     * fire for an ordinary drag or resize.
     */
    private static void repairOffScreen(ModConfig cfg, int w, int h) {
        for (StatsBarHudElement.Kind kind : StatsBarHudElement.Kind.values()) {
            if (offScreen(StatsBarHudElement.x(cfg, kind), StatsBarHudElement.y(cfg, kind), w, h)) {
                // One bar out of reach is repaired on its own: resetting the set would also wipe
                // the other five bars' positions, scales and sizes over a single mistake. Each bar
                // lands on its own row of the column, so the set does not come apart.
                StatsBarHudElement.reset(cfg, kind);
            }
        }
        for (Entry e : REPAIRED) {
            if (offScreen(e.x().applyAsInt(cfg), e.y().applyAsInt(cfg), w, h)) {
                e.setX().accept(cfg, e.defaultX());
                e.setY().accept(cfg, e.defaultY());
            }
        }
    }
}
