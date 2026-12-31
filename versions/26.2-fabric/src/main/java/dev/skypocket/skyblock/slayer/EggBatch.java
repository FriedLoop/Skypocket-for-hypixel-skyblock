package dev.skypocket.skyblock.slayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

/** Short, level-scoped history of potential top stands. IDs locate siblings, never owners. */
final class EggBatch<T> {
    static final int WINDOW = 2, PAIR_WINDOW = 15;
    // A partner born at the deadline may still be waiting for its helmet or name.
    static final int GROUP_WAIT = PAIR_WINDOW + TarantulaEggTracker.WAIT + WINDOW;
    private static final double HEIGHT = .1;
    private static final int STRIDE = 4, COUNT = 4;

    enum Side { LOCAL, OTHER, UNKNOWN }
    enum Mark { LOCAL, OTHER, GUESS_LOCAL, GUESS_OTHER, TIE_LOCAL, TIE_OTHER }

    static final class Head<T> {
        final int id;
        final long tick;
        final double y;
        private final List<T> labels = new ArrayList<>(2);
        private final List<Double> distances = new ArrayList<>(2);
        boolean ready, grouped, provisional;
        Mark mark;
        T assigned;

        Head(int id, long tick, double y) {
            this.id = id;
            this.tick = tick;
            this.y = y;
        }

        void include(T label) {
            include(label, 0);
        }

        void include(T label, double distanceSquared) {
            if (contains(label)) return;
            labels.add(label);
            distances.add(distanceSquared);
        }

        private double cost(T label) {
            for (int i = 0; i < labels.size(); i++)
                if (labels.get(i) == label) return distances.get(i);
            return Double.POSITIVE_INFINITY;
        }

        private boolean contains(T label) {
            for (T candidate : labels) if (candidate == label) return true;
            return false;
        }

        T unique() { return labels.size() == 1 ? labels.getFirst() : null; }
        boolean ambiguous() { return labels.size() > 1; }
    }

    private final Map<Integer, Head<T>> recent = new HashMap<>();
    private record Group<T>(List<Head<T>> heads, long birth, double low, double high, T a, T b,
                            boolean ambiguous) {
        boolean live() {
            for (var h : heads) if (!h.ready || h.mark != null) return false;
            return true;
        }

        boolean matches(Group<T> other) {
            return this != other && Math.abs(birth - other.birth) <= PAIR_WINDOW
                    && Math.max(high, other.high) - Math.min(low, other.low) <= HEIGHT + 1e-8
                    && ((a == other.a && b == other.b) || (a == other.b && b == other.a));
        }
    }

    private final List<Group<T>> pending = new ArrayList<>();
    private long blockedUntil = -1;

    void remember(Head<T> head) {
        if (recent.size() >= TarantulaEggTracker.LIMIT || recent.putIfAbsent(head.id, head) != null)
            overflow(head.tick);
    }

    void overflow(long tick) {
        pending.clear();
        blockedUntil = tick + TarantulaEggTracker.WAIT + WINDOW;
    }

    void expire(long now) {
        // Retain even removed neighbours as boundary evidence until all overlapping windows expire.
        if (!recent.isEmpty())
            recent.values().removeIf(h -> now - h.tick > TarantulaEggTracker.WAIT + WINDOW);
    }

    void discardPending() { pending.clear(); }

    void clear() {
        pending.clear();
        recent.clear();
        blockedUntil = -1;
    }

    // Run once per possible start, after metadata validation, before publishing either half.
    void pair(Head<T> first, long now, Function<T, Side> ownership, Predicate<T> localLine) {
        var g = isolated(first, now, COUNT * 2);
        if (g != null) assign(g.heads, g.a, g.b, ownership, localLine);
    }

    void collect(Head<T> first, long now) {
        if (pending.size() >= TarantulaEggTracker.LIMIT / COUNT) return;
        var g = isolated(first, now, COUNT);
        if (g == null) return;
        for (var h : g.heads) h.grouped = true;
        pending.add(g);
    }

    // Both paths require a complete run with no compatible neighbours, including pending ones.
    private Group<T> isolated(Head<T> first, long now, int size) {
        if (!first.ready || first.grouped || first.mark != null || now <= blockedUntil
                || now - first.tick < WINDOW || recent.get(first.id) != first
                || adjacent(recent.get(first.id - STRIDE), first)) return null;
        Head<T> last = recent.get(first.id + (size - 1) * STRIDE);
        if (last == null || adjacent(recent.get(first.id + size * STRIDE), last)) return null;
        long birth = first.tick, end = birth;
        double low = first.y, high = low;
        T a = null, b = null;
        boolean ambiguous = true;
        var heads = new ArrayList<Head<T>>(size);
        for (int i = 0; i < size; i++) {
            var h = recent.get(first.id + i * STRIDE);
            if (h == null || !h.ready || h.grouped || h.mark != null || h.labels.isEmpty()) return null;
            birth = Math.min(birth, h.tick);
            end = Math.max(end, h.tick);
            low = Math.min(low, h.y);
            high = Math.max(high, h.y);
            ambiguous &= h.ambiguous();
            for (T label : h.labels) {
                if (a == null) a = label;
                else if (label != a && b == null) b = label;
                else if (label != a && label != b) return null;
            }
            heads.add(h);
        }
        if (b == null || end - birth > WINDOW || now - end < WINDOW || high - low > HEIGHT + 1e-8)
            return null;
        return new Group<>(heads, birth, low, high, a, b, ambiguous);
    }

    private Group<T> partner(Group<T> group) {
        Group<T> found = null;
        for (var other : pending) {
            if (!group.matches(other) || !other.live()) continue;
            if (found != null) return null;
            found = other;
        }
        return found;
    }

    void match(long now, Function<T, Side> ownership, Predicate<T> localLine) {
        if (pending.isEmpty()) return;
        pending.removeIf(g -> now - g.birth >= GROUP_WAIT || !g.live());
        for (var g : pending) {
            if (!g.live()) continue;
            var other = partner(g);
            if (other != null && partner(other) == g) {
                if (g.heads.getFirst().id > other.heads.getFirst().id) continue;
                var heads = new ArrayList<>(g.heads);
                heads.addAll(other.heads);
                assign(heads, g.a, g.b, ownership, localLine);
            }
        }
        for (var g : pending) {
            if (!g.ambiguous || !g.live() || g.heads.getFirst().provisional) continue;
            Side a = ownership.apply(g.a), b = ownership.apply(g.b);
            if (a == b && a != Side.UNKNOWN) continue;
            if (a == Side.LOCAL || b == Side.LOCAL || (a == Side.UNKNOWN && localLine.test(g.a))
                    || (b == Side.UNKNOWN && localLine.test(g.b))) {
                for (var h : g.heads) h.provisional = true;
            }
        }
    }

    private void assign(List<Head<T>> heads, T a, T b, Function<T, Side> ownership, Predicate<T> localLine) {
        // Compare the two possible assignments using only distances frozen at birth.
        double ab = 0, ba = 0;
        boolean leftUnique = false, rightUnique = false;
        for (int i = 0; i < heads.size(); i++) {
            Head<T> h = heads.get(i);
            ab += h.cost(i < COUNT ? a : b);
            ba += h.cost(i < COUNT ? b : a);
            if (h.unique() != null) {
                if (i < COUNT) leftUnique = true;
                else rightUnique = true;
            }
        }
        if (!Double.isFinite(ab) && !Double.isFinite(ba)) return;
        Side sa = ownership.apply(a), sb = ownership.apply(b);
        if (sa == sb && sa != Side.UNKNOWN) return;
        boolean aLocal = sa == Side.LOCAL, bLocal = sb == Side.LOCAL;
        if (!aLocal && !bLocal) {
            aLocal = sa == Side.UNKNOWN && localLine.test(a);
            bLocal = sb == Side.UNKNOWN && localLine.test(b);
            if (!aLocal && !bLocal) return;
        }
        boolean unknownPair = aLocal && bLocal;
        boolean tie = unknownPair || Math.abs(ab - ba) < 1e-6;
        boolean leftLocal = tie || ((ab < ba) == aLocal);
        boolean certain = leftUnique && rightUnique && sa != Side.UNKNOWN && sb != Side.UNKNOWN;
        for (int i = 0; i < heads.size(); i++) {
            Head<T> h = heads.get(i);
            h.provisional = false;
            boolean mine = (i < COUNT) == leftLocal;
            h.assigned = tie ? null : (mine == aLocal ? a : b);
            if (certain) h.mark = mine ? Mark.LOCAL : Mark.OTHER;
            else if (tie) h.mark = mine ? Mark.TIE_LOCAL : Mark.TIE_OTHER;
            else h.mark = mine ? Mark.GUESS_LOCAL : Mark.GUESS_OTHER;
        }
    }

    T resolve(Head<T> head, long now) {
        if (!head.ready) return null;
        // Single-source eggs never wait for a batch and do not require a packet history.
        if (!head.ambiguous()) return head.unique();
        if (now <= blockedUntil || recent.get(head.id) != head) return null;
        for (int offset = 0; offset < COUNT; offset++) {
            int start = head.id - STRIDE * offset;
            Head<T> a = recent.get(start);
            if (a == null || !a.ready) continue;
            Head<T> b = recent.get(start + STRIDE);
            Head<T> c = recent.get(start + 2 * STRIDE);
            Head<T> d = recent.get(start + 3 * STRIDE);
            if (b == null || c == null || d == null || !b.ready || !c.ready || !d.ready) continue;

            long first = Math.min(Math.min(a.tick, b.tick), Math.min(c.tick, d.tick));
            long last = Math.max(Math.max(a.tick, b.tick), Math.max(c.tick, d.tick));
            double low = Math.min(Math.min(a.y, b.y), Math.min(c.y, d.y));
            double high = Math.max(Math.max(a.y, b.y), Math.max(c.y, d.y));
            if (last - first > WINDOW || high - low > HEIGHT + 1e-8 || now - last < WINDOW) continue;
            // A fifth compatible ID permits a shifted partition. Even pending heads veto it.
            if (adjacent(recent.get(start - STRIDE), a) || adjacent(recent.get(start + COUNT * STRIDE), d))
                continue;
            T shared = null;
            for (T label : a.labels) {
                if (!b.contains(label) || !c.contains(label) || !d.contains(label)) continue;
                if (shared != null) return null;
                shared = label;
            }
            return shared;
        }
        return null;
    }

    private boolean adjacent(Head<T> neighbour, Head<T> end) {
        return neighbour != null && Math.abs(end.tick - neighbour.tick) <= WINDOW
                && Math.abs(end.y - neighbour.y) <= HEIGHT + 1e-8;
    }
}
