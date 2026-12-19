package dev.skypocket.skyblock.slayer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.HashMap;
import java.util.Map;

/** Ground blocks are keyed by their actual elevation, including raised carpet and steps. */
final class FirePits {
    enum Stage { PREDICTED, RED, YELLOW, BLACK, FIRE }
    record Tile(Stage stage, int start, int expires) {}
    private final Map<BlockPos, Tile> tiles = new HashMap<>();
    private final Map<BlockPos, Integer> red = new HashMap<>();
    private int nextWave;

    boolean empty() { return tiles.isEmpty() && red.isEmpty(); }

    void reset() {
        tiles.clear();
        red.clear();
        nextWave = 0;
    }

    Map<BlockPos, Tile> snapshot(int now, boolean predict) {
        red.values().removeIf(t -> now - t > 3);
        tiles.values().removeIf(tile -> now >= tile.expires || (!predict && tile.stage == Stage.PREDICTED));
        return Map.copyOf(tiles);
    }

    void change(BlockPos pos, Stage stage, int now, boolean predict) {
        pos = pos.immutable();
        if (stage == Stage.RED) {
            red.put(pos, now);
            // Any of the five packets can complete the cross. Never assume packet order.
            check(pos, now, predict);
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                BlockPos neighbor = pos.relative(dir);
                for (int dy = -1; dy <= 1; dy++) check(neighbor.above(dy), now, predict);
            }
            return;
        }
        if (stage == Stage.FIRE || stage == null) {
            BlockPos floor = pos.below();
            Tile tile = tiles.get(floor);
            if (tile == null) return;
            if (stage == Stage.FIRE && tile.stage == Stage.BLACK)
                tiles.put(floor, new Tile(Stage.FIRE, tile.start, now + 65));
            else if (stage == null && tile.stage == Stage.FIRE) tiles.remove(floor);
            return;
        }
        Tile old = tiles.get(pos);
        if (old != null && (stage == Stage.YELLOW && old.stage == Stage.RED
                || stage == Stage.BLACK && (old.stage == Stage.RED || old.stage == Stage.YELLOW))) {
            tiles.put(pos, new Tile(stage, old.start, now + 22));
        }
    }

    private void check(BlockPos center, int now, boolean predict) {
        if (!red.containsKey(center)) return;
        BlockPos[] cross = new BlockPos[5];
        cross[0] = center;
        int i = 1;
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockPos side = center.relative(dir);
            for (int dy = -1; dy <= 1; dy++) {
                BlockPos p = side.above(dy);
                if (red.containsKey(p)) {
                    cross[i++] = p;
                    break;
                }
            }
        }
        if (i != 5) return;
        for (BlockPos p : cross) {
            red.remove(p);
            for (int dy = -1; dy <= 1; dy++) {
                BlockPos guess = p.above(dy);
                Tile old = tiles.get(guess);
                if (old != null && old.stage == Stage.PREDICTED) tiles.remove(guess);
            }
            tiles.put(p, new Tile(Stage.RED, now, now + 24));
        }
        if (now < nextWave) return;
        nextWave = now + 40;
        if (!predict) return;
        int delay = 0;
        for (int dx : new int[]{-3, 3}) for (int dz : new int[]{-3, 3}) {
            BlockPos p = center.offset(dx, 0, dz);
            delay += 5;
            Tile guess = new Tile(Stage.PREDICTED, now + delay, now + delay + 5);
            tiles.putIfAbsent(p, guess);
            for (Direction dir : Direction.Plane.HORIZONTAL) tiles.putIfAbsent(p.relative(dir), guess);
        }
    }
}
