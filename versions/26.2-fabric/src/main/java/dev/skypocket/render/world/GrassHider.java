package dev.skypocket.render.world;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.feature.HideGrassConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The hide-grass decision, plus the one-shot chunk rebuild that makes a toggle take effect.
 *
 * <p>The decision is made inside the chunk compiler, which runs on a worker thread (vanilla
 * {@code SectionCompiler} and Sodium's {@code ChunkBuilderMeshingTask} both compile off-thread). So
 * the per-category flags are packed into one {@code volatile int} published once per client tick by
 * {@link #tick}, rather than read from the config directly. Reading the config from a worker is what
 * the other features here do, but every one of those runs on the render thread; this one does not,
 * and a stale read would show up as "the toggle sometimes does nothing".
 *
 * <p>The rebuild is not optional. Compiled chunk meshes already hold these blocks' quads, so without
 * it a switch would appear dead until each section happened to be rebuilt for some other reason
 * (walking away, a block update next to it) - which reads as a broken toggle rather than a delay.
 */
public final class GrassHider {

    /** {@code short_grass} and {@code tall_grass}. */
    private static final int GRASS = 1;
    /** {@code fern} and {@code large_fern}. */
    private static final int FERN = 1 << 1;
    /** {@code short_dry_grass} and {@code tall_dry_grass}. */
    private static final int DRY_GRASS = 1 << 2;
    /** {@code bush} and {@code dead_bush}. */
    private static final int BUSHES = 1 << 3;

    /**
     * The effective categories, packed. Zero means nothing is hidden, which is the common case.
     *
     * <p>Packed into one field rather than four booleans so the hot path reads {@code volatile} once
     * instead of up to four times, and so all categories change together rather than one tick apart.
     */
    private static volatile int flags;

    /** Last published value. {@code -1} means "not initialised yet". */
    private static int lastPublished = -1;

    private GrassHider() {
    }

    /**
     * Whether this block state should contribute no geometry. Hot path: once per non-air block per
     * section rebuild.
     *
     * <p>{@code state.is(Block)} resolves to {@code typeHolder().value() == block}, i.e. a single
     * reference comparison with no allocation - it comes from {@code TypedInstance}, which
     * {@code BlockStateBase} implements.
     *
     * <p>Every category names its blocks explicitly. They cannot be caught by class: {@code
     * short_grass} is a {@code TallGrassBlock} while {@code tall_grass} is a {@code DoublePlantBlock},
     * siblings rather than parent and child, so no single {@code instanceof} covers both. The same
     * holds for ferns ({@code fern} is a {@code TallGrassBlock}, {@code large_fern} a
     * {@code DoublePlantBlock}). Where a plant is two blocks tall, its halves are separate block
     * states at separate positions and each is caught on its own.
     */
    public static boolean hides(BlockState state) {
        int active = flags;
        if (active == 0) {
            return false;
        }
        if ((active & GRASS) != 0 && (state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS))) {
            return true;
        }
        if ((active & FERN) != 0 && (state.is(Blocks.FERN) || state.is(Blocks.LARGE_FERN))) {
            return true;
        }
        if ((active & DRY_GRASS) != 0
                && (state.is(Blocks.SHORT_DRY_GRASS) || state.is(Blocks.TALL_DRY_GRASS))) {
            return true;
        }
        return (active & BUSHES) != 0 && (state.is(Blocks.BUSH) || state.is(Blocks.DEAD_BUSH));
    }

    /** Main thread, from the client tick: publish the flags, rebuild once whenever they change. */
    public static void tick() {
        HideGrassConfig cfg = ConfigManager.get().hideGrassBlock;

        // The master switch gates every category, so turning it off restores everything at once
        // without having to remember what the individual switches were set to.
        int now = 0;
        if (cfg.enabled) {
            if (cfg.hideGrass) {
                now |= GRASS;
            }
            if (cfg.hideFern) {
                now |= FERN;
            }
            if (cfg.hideDryGrass) {
                now |= DRY_GRASS;
            }
            if (cfg.hideBushes) {
                now |= BUSHES;
            }
        }

        // Publish before rebuilding: a section that is mid-compile must see the new value, otherwise
        // it could finish with the old geometry and be considered up to date.
        flags = now;

        if (lastPublished == -1) {
            // First tick after launch: nothing has been compiled yet, so there is nothing to rebuild.
            lastPublished = now;
            return;
        }
        if (now == lastPublished) {
            return;
        }
        lastPublished = now;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        // The same entry point as F3+A. Vanilla rebuilds every section from it; Sodium intercepts
        // this method and routes it to its own renderer.reload(), so this one call covers both.
        mc.levelExtractor.allChanged();
    }
}
