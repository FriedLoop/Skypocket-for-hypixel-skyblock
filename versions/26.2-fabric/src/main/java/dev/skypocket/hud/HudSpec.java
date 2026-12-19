package dev.skypocket.hud;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;
import java.util.Objects;
import java.util.function.ObjDoubleConsumer;
import java.util.function.ObjIntConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;

/**
 * What the framework needs to know about a HUD element in order to place, edit and migrate it
 * without a hand-written table entry.
 *
 * <p>These facts used to be spread over three places, and adding an element meant editing all of
 * them: an enum constant plus a {@code SPECS} entry plus two {@code switch} arms in
 * {@code HudPositionEditorScreen}, and a position mapping in {@code HudPositionSync}. Declaring them
 * once here lets each of those be derived.
 *
 * <h2>Why this lives in {@code hud/} and not next to {@code FeatureModule}</h2>
 *
 * <p>The type describes a HUD element, and both of its consumers are here or below: the position
 * editor ({@code gui → hud}) and, once derived, {@code HudPositionSync} itself. A feature only
 * <em>describes</em> its element through this type, which keeps the dependency pointing
 * {@code feature → hud} - the same direction three features already import their HUD element in.
 *
 * <p>It has no dependency outside the JDK on purpose. The accessors take {@code Object} rather than
 * {@code ModConfig} so that moving this class between packages can never pull {@code config} into
 * the {@code hud} layer's dependency set by accident. Callers pass the real config object through;
 * the spec never casts it.
 *
 * <h2>Completeness is enforced by the builder</h2>
 *
 * <p>The editor's {@code computeLines} and {@code label} are {@code switch} <em>expressions</em>,
 * which the compiler refuses to accept when a constant is missing - that is the existing safety net.
 * A derived table loses it, so the equivalent guarantee moves here: {@link Builder#build()} rejects
 * a spec that has not supplied everything the editor will ask for. A feature that forgets one fails
 * at registration (startup), not when the player opens the editor.
 *
 * <h2>Status</h2>
 *
 * <p><b>All 23 targets the position editor knows have a spec</b>, and the editor reads position,
 * scale, lines, label, owning feature, editor visibility and box from it. Nothing in
 * {@code HudPositionEditorScreen} decides anything by looking at a target's name any more: its
 * remaining {@code Target.X} comparisons are unreachable switch arms that keep the switches
 * exhaustive, plus the preview branches - and previewing is painting, which stays the element's job
 * rather than becoming metadata.
 *
 * <p>Likewise {@code HudPositionSync} builds every one of its entries through
 * {@link #defaultX()}/{@link #defaultY()}, so a fallback position is written down once. The
 * held-item name is the one element that is not in that table at all, because it stores a hotbar
 * offset rather than a position; that is a property of the element, not a gap.
 */
public final class HudSpec {

    private final String label;
    private final Supplier<List<String>> lines;
    private final ToIntFunction<Object> x;
    private final ObjIntConsumer<Object> setX;
    private final ToIntFunction<Object> y;
    private final ObjIntConsumer<Object> setY;
    private final ToDoubleFunction<Object> scale;
    private final ObjDoubleConsumer<Object> setScale;
    private final int defaultX;
    private final int defaultY;
    private final Visibility visibility;
    private final Predicate<Object> positionLocked;
    private final Supplier<String> moduleId;
    private final String targetName;
    private final boolean synced;
    private final Bounds bounds;
    private final Resizable resizable;
    private final ToIntFunction<Object> lineHeight;
    private final ToIntFunction<Object> previewColor;
    private final Preview preview;

    private HudSpec(Builder builder) {
        this.label = builder.label;
        this.lines = builder.lines;
        this.x = builder.x;
        this.setX = builder.setX;
        this.y = builder.y;
        this.setY = builder.setY;
        this.scale = builder.scale;
        this.setScale = builder.setScale;
        this.defaultX = builder.defaultX;
        this.defaultY = builder.defaultY;
        this.visibility = builder.visibility;
        this.positionLocked = builder.positionLocked;
        this.moduleId = builder.moduleId;
        this.targetName = builder.targetName;
        this.synced = builder.synced;
        this.bounds = builder.bounds;
        this.resizable = builder.resizable;
        this.lineHeight = builder.lineHeight;
        this.previewColor = builder.previewColor;
        this.preview = builder.preview;
    }

    /**
     * Whether the editor shows a handle for this element right now.
     *
     * <p>Only the editor consults this. Runtime conditions (no data yet, not on SkyBlock) must NOT
     * take part: the player has to be able to position an element before it has anything to show.
     */
    @FunctionalInterface
    public interface Visibility {
        boolean isVisible(Object config);
    }

    /**
     * How big an element is, for the editor's selection frame.
     *
     * <p>Most elements are a block of text, whose box the editor can derive from the lines and the
     * font. Two kinds cannot be derived that way: a row that puts an item icon beside its text (the
     * icon is 16 units wide and the text starts after it), and a log of several rows each containing
     * an icon (the row pitch is not the text line height). For those, the element supplies its own
     * measurement here and the editor stops guessing.
     *
     * <p>Only the <em>size</em> is declared, never the position: the origin stays the stored
     * {@code x}/{@code y}, so the editor's drag maths is unchanged. And only measurement is declared,
     * never drawing - a preview stays the element's own {@code preview()} method, because how an
     * element paints is not metadata.
     */
    @FunctionalInterface
    public interface Bounds {
        /**
         * Fills {@code out} with {@code {x, y, width, height}} of the element's box.
         *
         * <p>The returned origin is the stored position; the caller supplies it so this method does
         * not have to know how positions are stored. Width and height must already include the
         * element's {@code scale}, which is why the scale is passed in rather than applied by the
         * caller: the icon gap and the text width are rounded separately in the live draw path, and
         * applying the scale afterwards would move the edge a pixel.
         */
        void measure(Object config, int originX, int originY, List<String> lines, float scale,
                     int[] out);
    }

    /**
     * An element whose width and height are stored separately, so a drag on an edge resizes it.
     *
     * <p>The sizes are in the element's own local units, before the scale - the editor divides the
     * cursor's distance by the scale itself, which is what keeps a scaled bar's resize from running
     * away. They are read and written through this interface rather than through
     * {@code StatsBarHudElement}, so the editor no longer has to know which storage a bar uses.
     */
    public interface Resizable {
        int width(Object config);

        void setWidth(Object config, int value);

        int height(Object config);

        void setHeight(Object config, int value);

        /** Bounds for one axis, so a resize handle cannot make the element invisible. */
        int minWidth();

        int maxWidth();

        int minHeight();

        int maxHeight();
    }

    /** The name shown in the editor's selected-target readout and settings card title. */
    public String label() {
        return label;
    }

    /**
     * The id of the feature that owns this element, which the editor's settings card opens.
     *
     * <p>Defaults to the feature's own id, because the common case is one element per feature.
     * Elements that belong to a shared feature (the six stat bars all belong to
     * {@code stats_display}) override it.
     */
    public String moduleId() {
        return moduleId.get();
    }

    /**
     * The {@code HudPositionEditorScreen.Target} constant this element maps to.
     *
     * <p>Must match the enum constant name exactly. It is a string rather than the enum because the
     * enum is private to the editor: exposing it would make every feature depend on screen
     * internals, and the name is already the stable key the editor uses elsewhere.
     */
    public String targetName() {
        return targetName;
    }

    /** Whether {@code HudPositionSync} rescales this element when the window changes. */
    public boolean synced() {
        return synced;
    }

    /** The element's current text lines, used to measure its bounding box while dragging. */
    public List<String> lines() {
        return lines.get();
    }

    public int x(Object config) {
        return x.applyAsInt(config);
    }

    /** Preserve manual coordinates during auto placement, including GUI resize and repair. */
    public boolean positionLocked(Object config) {
        return positionLocked.test(config);
    }

    public void setX(Object config, int value) {
        if (!positionLocked(config)) setX.accept(config, value);
    }

    public int y(Object config) {
        return y.applyAsInt(config);
    }

    public void setY(Object config, int value) {
        if (!positionLocked(config)) setY.accept(config, value);
    }

    public double scale(Object config) {
        return scale.applyAsDouble(config);
    }

    public void setScale(Object config, double value) {
        setScale.accept(config, value);
    }

    /** Where {@code HudPositionSync} puts the element when it is found off-screen. */
    public int defaultX() {
        return defaultX;
    }

    public int defaultY() {
        return defaultY;
    }

    public boolean visible(Object config) {
        return visibility == null || visibility.isVisible(config);
    }

    /**
     * The element's box, or {@code null} when it is plain text the editor can measure itself.
     *
     * <p>Normally called through {@link #measureInto}, which falls back to the editor's text
     * measurement.
     */
    public Bounds bounds() {
        return bounds;
    }

    /**
     * Whether the element can be resized independently of its scale, or {@code null} when it cannot.
     *
     * <p>Most HUD elements are text: they grow only by scaling, so the editor gives them one corner
     * handle. The six stat bars and the drill fuel bar are rectangles whose width and height are
     * separate stored values, so they get three handles - width, height, both - and the editor has to
     * ask the element which it is rather than checking a hardcoded list of target names.
     */
    public Resizable resizable() {
        return resizable;
    }

    /** Line height for the editor's preview, falling back to {@code fallback} when not overridden. */
    public int lineHeight(Object config, int fallback) {
        return lineHeight == null ? fallback : lineHeight.applyAsInt(config);
    }

    /** Colour used for a generic text preview; white when not overridden. */
    public int previewColor(Object config) {
        return previewColor == null ? 0xFFFFFFFF : previewColor.applyAsInt(config);
    }

    /** Custom preview painter, or {@code null} to let the editor draw the spec's lines as text. */
    public Preview preview() {
        return preview;
    }

    /** Paints an element's editor preview; the editor has already translated/scaled the pose. */
    @FunctionalInterface
    public interface Preview {
        void draw(GuiGraphicsExtractor graphics, Object config);
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builds a {@link HudSpec}, rejecting anything the editor would later fail to answer.
     *
     * <p>Deliberately strict: a missing accessor here would otherwise become a null dereference in
     * the editor, which is exactly the class of failure the switch expressions used to prevent.
     */
    public static final class Builder {
        private String label;
        private Supplier<List<String>> lines;
        private ToIntFunction<Object> x;
        private ObjIntConsumer<Object> setX;
        private ToIntFunction<Object> y;
        private ObjIntConsumer<Object> setY;
        private ToDoubleFunction<Object> scale;
        private ObjDoubleConsumer<Object> setScale;
        private int defaultX;
        private int defaultY;
        private Visibility visibility;
        private Predicate<Object> positionLocked = c -> false;
        private Supplier<String> moduleId;
        private String targetName;
        private boolean synced = true;
        private Bounds bounds;
        private Resizable resizable;
        private ToIntFunction<Object> lineHeight;
        private ToIntFunction<Object> previewColor;
        private Preview preview;

        private Builder() {
        }

        public Builder label(String value) {
            this.label = value;
            return this;
        }

        /**
         * Supplies the element's current text lines, used to measure its box while dragging.
         *
         * <p>Called from the editor's mouse path as well as its draw path, so it must be cheap and
         * must not have side effects. Elements that cache their measurement per frame keep doing so
         * inside this supplier.
         */
        public Builder lines(Supplier<List<String>> value) {
            this.lines = value;
            return this;
        }

        public Builder x(ToIntFunction<Object> getter, ObjIntConsumer<Object> setter) {
            this.x = getter;
            this.setX = setter;
            return this;
        }

        public Builder y(ToIntFunction<Object> getter, ObjIntConsumer<Object> setter) {
            this.y = getter;
            this.setY = setter;
            return this;
        }

        /**
         * Position scale.
         *
         * <p>{@code double} because that is what the existing {@code Spec} record carries: the editor
         * formats it with two decimals and the slider steps in 0.05, so an {@code int} would lose the
         * fraction. Implementations store a {@code float} and cast, exactly as they do today.
         */
        public Builder scale(ToDoubleFunction<Object> getter, ObjDoubleConsumer<Object> setter) {
            this.scale = getter;
            this.setScale = setter;
            return this;
        }

        /** Fallback position used when the stored one ends up entirely off-screen. */
        public Builder defaults(int x, int y) {
            this.defaultX = x;
            this.defaultY = y;
            return this;
        }

        /** The feature whose settings the editor opens for this element. */
        public Builder moduleId(String value) {
            Objects.requireNonNull(value);
            return moduleId(() -> value);
        }

        /** A shared element can open the settings of its currently active helper. */
        public Builder moduleId(Supplier<String> value) {
            this.moduleId = value;
            return this;
        }

        /**
         * The editor target this element maps to; must equal a {@code Target} constant name.
         *
         * <p>Not defaulted to the label: labels are localized Chinese text, target names are
         * identifiers, and silently deriving one from the other would turn a typo into a
         * wrong-element binding rather than a visible failure.
         */
        public Builder target(String value) {
            this.targetName = value;
            return this;
        }

        /**
         * Keeps this element out of {@code HudPositionSync}; use it for elements whose stored value
         * is an offset from a vanilla anchor rather than a screen position.
         */
        public Builder excludeFromPositionSync() {
            this.synced = false;
            return this;
        }

        public Builder positionLockedWhen(Predicate<Object> value) {
            this.positionLocked = Objects.requireNonNull(value);
            return this;
        }

        /** Editor visibility; omit to always show a handle. */
        public Builder visibleWhen(Visibility value) {
            this.visibility = value;
            return this;
        }

        /**
         * Supplies the element's own measurement, for elements that are not plain text.
         *
         * <p>Omit it and the editor measures the {@link #lines()} with the HUD font. That is correct
         * for every element whose box is its text block; an element that draws an item icon beside
         * the text, or several rows of them, has a box the text measurement cannot express.
         */
        public Builder bounds(Bounds value) {
            this.bounds = value;
            return this;
        }

        /**
         * Marks the element as independently resizable in width and height.
         *
         * <p>Omit it for text, which only ever changes size by scaling.
         */
        public Builder resizable(Resizable value) {
            this.resizable = value;
            return this;
        }

        /** Supplies a preview line height that depends on the element's own font metrics. */
        public Builder lineHeight(ToIntFunction<Object> value) {
            this.lineHeight = value;
            return this;
        }

        /** Colour for the generic text preview. */
        public Builder previewColor(ToIntFunction<Object> value) {
            this.previewColor = value;
            return this;
        }

        /** Custom preview painter, for elements that are not plain text lines. */
        public Builder preview(Preview value) {
            this.preview = value;
            return this;
        }

        public HudSpec build() {
            // Each check names the missing part, because a registration failure at startup is the
            // only chance to say which feature is incomplete.
            Objects.requireNonNull(label, "HudSpec.label is required");
            Objects.requireNonNull(lines, "HudSpec.lines is required");
            Objects.requireNonNull(x, "HudSpec.x is required");
            Objects.requireNonNull(setX, "HudSpec.setX is required");
            Objects.requireNonNull(y, "HudSpec.y is required");
            Objects.requireNonNull(setY, "HudSpec.setY is required");
            Objects.requireNonNull(scale, "HudSpec.scale is required");
            Objects.requireNonNull(setScale, "HudSpec.setScale is required");
            Objects.requireNonNull(moduleId, "HudSpec.moduleId is required");
            Objects.requireNonNull(targetName, "HudSpec.target is required");
            return new HudSpec(this);
        }
    }
}
