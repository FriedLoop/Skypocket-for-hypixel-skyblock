package dev.skypocket.skyblock.slayer;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EggBatchTest {
    private final EggBatch<Object> batch = new EggBatch<>();
    private final Object local = new Object(), remote = new Object(), unknown = new Object();

    private EggBatch.Head<Object> add(int id, int tick, double y, Object... labels) {
        var head = new EggBatch.Head<Object>(id, tick, y);
        for (var label : labels) head.include(label);
        head.ready = true;
        batch.remember(head);
        return head;
    }

    private EggBatch.Head<Object> wave(int base, int tick, double height, Object owner) {
        // Deliberately receive the ID sequence out of order.
        add(base + 12, tick, height, owner);
        var ambiguous = add(base + 4, tick, height, remote, local);
        add(base, tick, height, owner);
        add(base + 8, tick, height, local, remote);
        return ambiguous;
    }

    @Test void singleSourceNeverWaitsForItsSiblingsOrHistory() {
        var single = add(100, 7, 90, local);
        assertSame(local, batch.resolve(single, 7));
        batch.overflow(7);
        assertSame(local, batch.resolve(single, 7));
        batch.clear();
        assertSame(local, batch.resolve(single, 7));
        single.ready = false;
        assertNull(batch.resolve(single, 7));
    }

    @Test void sameHeightTwoBossGeometryOnlyFillsInTheLocalWave() {
        var localPos = new net.minecraft.world.phys.Vec3(0, 80, 0);
        var otherPos = localPos.add(5, 0, 0);
        for (int wave = 0; wave < 2; wave++) {
            double direction = wave == 0 ? 1 : -1;
            var origin = wave == 0 ? localPos : otherPos;
            var owner = wave == 0 ? local : remote;
            var heads = new java.util.ArrayList<EggBatch.Head<Object>>();
            for (int i = 0; i < 4; i++) {
                var point = origin.add((i - 1) * direction, 8, 0);
                var head = add(100 + wave * 20 + i * 4, 0, point.y);
                if (TarantulaEggTracker.near(point, localPos)) head.include(local);
                if (TarantulaEggTracker.near(point, otherPos)) head.include(remote);
                heads.add(head);
            }
            assertSame(owner, batch.resolve(heads.getFirst(), 0));
            assertNull(batch.resolve(heads.getLast(), 0));
            for (var head : heads) assertSame(owner, batch.resolve(head, 2));
        }
    }

    @Test void recordedIdRangesStaySeparateWithSimulatedOverlapAndReversedOwners() {
        var a = wave(1706812, 156, 95.78125, local);
        var b = wave(1706832, 158, 94.78125, remote);
        assertSame(local, batch.resolve(a, 158));
        assertSame(remote, batch.resolve(b, 160));
        batch.expire(304);
        var c = wave(1707792, 304, 94.78125, remote);
        var d = wave(1707862, 310, 96.78125, local);
        assertSame(remote, batch.resolve(c, 312));
        assertSame(local, batch.resolve(d, 312));
        assertNull(batch.resolve(a, 312));
    }

    @Test void twoTickWindowUsesPacketTimeNotNameOrEquipmentTime() {
        var a = add(100, 5, 90, local, remote);
        var b = add(104, 7, 90.1, local);
        add(108, 6, 90, local, unknown);
        add(112, 5, 90, local, remote);
        assertNull(batch.resolve(a, 8));
        b.ready = false;
        assertNull(batch.resolve(a, 9));
        b.ready = true;
        assertSame(local, batch.resolve(a, 11));
        b.ready = false;
        assertNull(batch.resolve(a, 12));
    }

    @Test void allFourAmbiguousCanStillHaveExactlyOneCommonIdentity() {
        var a = add(100, 0, 90, local, remote);
        add(104, 0, 90, unknown, local);
        add(108, 0, 90, local, remote, unknown);
        add(112, 0, 90, remote, local);
        assertSame(local, batch.resolve(a, 2));
    }

    @Test void noVotingOrEliminationWithConflictsAndTies() {
        var a = add(100, 0, 90, local, remote);
        add(104, 0, 90, local);
        add(108, 0, 90, local);
        add(112, 0, 90, remote);
        assertNull(batch.resolve(a, 2));
        for (int i = 200; i <= 212; i += 4) a = add(i, 0, 90, local, remote);
        assertNull(batch.resolve(a, 2));
        assertSame(unknown, batch.resolve(waveWithUnknown(), 2));
        assertFalse(TarantulaEggTracker.localSource("Tarantula Broodfather", "Tarantula Broodfather V", null, "me"));
    }

    private EggBatch.Head<Object> waveWithUnknown() {
        var head = add(300, 0, 90, local, unknown);
        add(304, 0, 90, unknown);
        add(308, 0, 90, unknown, remote);
        add(312, 0, 90, unknown);
        return head;
    }

    @Test void incompleteWrongStrideWrongTimeAndHeightCannotResolve() {
        var a = add(100, 0, 90, local, remote);
        add(104, 0, 90, local);
        add(108, 0, 90, local);
        assertNull(batch.resolve(a, 5));
        add(113, 0, 90, local);
        assertNull(batch.resolve(a, 5));
        add(112, 3, 90, local);
        assertNull(batch.resolve(a, 5));
        add(200, 0, 90.101, local);
        add(204, 0, 90, local);
        add(208, 0, 90, local);
        assertNull(batch.resolve(add(212, 0, 90, local, remote), 5));
    }

    @Test void lateFifthStandVetoesEveryShiftEvenBeforeItsMetadataArrives() {
        var a = wave(100, 0, 90, local);
        assertNull(batch.resolve(a, 1));
        var extra = add(116, 2, 90, local, remote);
        extra.ready = false;
        assertNull(batch.resolve(a, 2));
        extra.ready = true;
        assertNull(batch.resolve(extra, 4));
        assertNull(batch.resolve(a, 4));
    }

    @Test void fourHeadResolverDoesNotCutWindowsAcrossTwoBatches() {
        var a = wave(100, 0, 90, local);
        var b = wave(116, 0, 90, remote);
        for (var head : List.of(a, b)) assertNull(batch.resolve(head, 3));
    }

    @Test void heightOrTimeGapCanSeparateContiguousRanges() {
        var a = wave(100, 0, 90, local);
        var b = wave(116, 1, 91, remote);
        var c = wave(132, 4, 91, local);
        assertSame(local, batch.resolve(a, 6));
        assertSame(remote, batch.resolve(b, 6));
        assertSame(local, batch.resolve(c, 6));
    }

    @Test void resetOverflowAndCatchUpDoNotFabricateWaves() {
        var a = wave(100, 0, 90, local);
        var catchUp = new EggBatch.Head<Object>(104, 0, 90);
        catchUp.include(local);
        catchUp.include(remote);
        catchUp.ready = true;
        assertNull(batch.resolve(catchUp, 2));
        batch.overflow(0);
        assertNull(batch.resolve(a, 2));
        batch.clear();
        assertNull(batch.resolve(a, 2));
        assertSame(local, batch.resolve(wave(100, 0, 90, local), 2));
    }

    private EggBatch.Side owner(Object label) {
        if (label == local) return EggBatch.Side.LOCAL;
        if (label == remote) return EggBatch.Side.OTHER;
        return EggBatch.Side.UNKNOWN;
    }

    private List<EggBatch.Head<Object>> eight(int id, int tick) {
        var result = new java.util.ArrayList<EggBatch.Head<Object>>();
        for (int i = 0; i < 8; i++) result.add(add(id + 4 * i, tick, 106.78125));
        return result;
    }

    @Test void recordedSecondWaveConfirmsOnlyLastFourDespiteThreeAmbiguousHeads() {
        var wave = eight(1277893, 193);
        double[][] points = {{-495.5,-660.5},{-496.5,-661.5},{-495.5,-662.5},{-496.5,-663.5},
                {-496.5,-665.5},{-496.5,-667.5},{-493.5,-664.5},{-497.5,-666.5}};
        for (int i = 0; i < 8; i++) {
            double x = points[i][0], z = points[i][1];
            double dl = Math.hypot(x + 494.6611328125, z + 666.021728515625);
            double dr = Math.hypot(x + 497.0986328125, z + 661.771728515625);
            if (dl <= 4.5) wave.get(i).include(local, dl * dl);
            if (dr <= 4.5) wave.get(i).include(remote, dr * dr);
        }
        assertEquals(3, wave.stream().filter(EggBatch.Head::ambiguous).count());
        batch.pair(wave.getFirst(), 195, this::owner, l -> false);
        for (int i = 0; i < 8; i++) {
            assertEquals(i < 4 ? EggBatch.Mark.OTHER : EggBatch.Mark.LOCAL, wave.get(i).mark);
            assertSame(i < 4 ? remote : local, wave.get(i).assigned);
        }
    }

    @Test void recordedOverlapRequiresLocalParticipationAndLocksStableTieWithoutClaimingOwner() {
        var wave = eight(1276915, 7);
        for (var h : wave) {
            h.include(remote, 4);
            h.include(local, 4);
        }
        batch.pair(wave.getFirst(), 9, l -> EggBatch.Side.UNKNOWN, l -> false);
        assertNull(wave.getFirst().mark);
        batch.pair(wave.getFirst(), 9, l -> EggBatch.Side.UNKNOWN, l -> true);
        for (int i = 0; i < 8; i++) {
            assertEquals(i < 4 ? EggBatch.Mark.TIE_LOCAL : EggBatch.Mark.TIE_OTHER, wave.get(i).mark);
            assertNull(wave.get(i).assigned);
        }
        batch.pair(wave.getFirst(), 11, this::owner, l -> false);
        assertEquals(EggBatch.Mark.TIE_LOCAL, wave.getFirst().mark);
    }

    @Test void ambiguousPairUsesFrozenGroupDistancesRatherThanIdOrIterationOrder() {
        var wave = eight(100, 0);
        for (int i = 0; i < 8; i++) {
            wave.get(i).include(local, i < 4 ? 9 : 1);
            wave.get(i).include(remote, i < 4 ? 1 : 9);
            wave.get(i).include(local, 99);
        }
        batch.pair(wave.getFirst(), 1, this::owner, l -> false);
        assertNull(wave.getFirst().mark);
        wave.getLast().ready = false;
        batch.pair(wave.getFirst(), 2, this::owner, l -> false);
        assertNull(wave.getFirst().mark);
        wave.getLast().ready = true;
        batch.pair(wave.getFirst(), 5, this::owner, l -> false);
        assertEquals(EggBatch.Mark.GUESS_OTHER, wave.getFirst().mark);
        assertEquals(EggBatch.Mark.GUESS_LOCAL, wave.getLast().mark);
        assertSame(local, wave.getLast().assigned);
    }

    @Test void remoteOnlyThirdBossContradictionAndNineHeadsNeverTriggerDualColors() {
        var wave = eight(100, 0);
        for (var h : wave) { h.include(local); h.include(remote); }
        batch.pair(wave.getFirst(), 2, l -> EggBatch.Side.OTHER, l -> true);
        assertNull(wave.getFirst().mark);
        wave.getLast().include(unknown);
        batch.pair(wave.getFirst(), 2, this::owner, l -> true);
        assertNull(wave.getFirst().mark);
        batch.clear();
        wave = eight(100, 0);
        for (var h : wave) h.include(local);
        wave.get(2).include(remote);
        batch.pair(wave.getFirst(), 2, this::owner, l -> true);
        assertNull(wave.getFirst().mark);
        for (var h : wave) h.include(remote);
        add(132, 0, 106.78125, remote).ready = false;
        for (var h : wave) batch.pair(h, 3, this::owner, l -> true);
        assertTrue(wave.stream().allMatch(h -> h.mark == null));
    }

    @Test void fullSpanHeightTimeMissingAndOverflowBlockEightHeadGuesses() {
        for (String reason : List.of("height", "time", "missing", "overflow", "leading", "twelve")) {
            batch.clear();
            var first = add(100, 0, 90, local, remote);
            for (int i = 1; i < 8; i++) {
                if (reason.equals("missing") && i == 3) continue;
                add(100 + i * 4, reason.equals("time") && i == 4 ? 3 : 0,
                        reason.equals("height") && i == 4 ? 90.11 : 90, local, remote);
            }
            if (reason.equals("overflow")) batch.overflow(1);
            if (reason.equals("leading")) add(96, 0, 90, local, remote);
            if (reason.equals("twelve")) wave(132, 0, 90, local);
            batch.pair(first, 6, this::owner, l -> true);
            assertNull(first.mark, reason);
        }
    }

    @Test void onlyOneHalfHasAnAnchorSoTheOtherRemainsAnEstimate() {
        var wave = eight(100, 0);
        for (var h : wave) {
            if (h != wave.getFirst()) h.include(remote);
            h.include(local);
        }
        batch.pair(wave.getFirst(), 2, this::owner, l -> false);
        assertEquals(EggBatch.Mark.GUESS_LOCAL, wave.get(1).mark);
        assertEquals(EggBatch.Mark.GUESS_OTHER, wave.getLast().mark);
    }

    private List<EggBatch.Head<Object>> group(int base, int tick, double height) {
        var heads = new java.util.ArrayList<EggBatch.Head<Object>>();
        for (int i = 0; i < 4; i++) heads.add(add(base + i * 4, tick, height, local, remote));
        return heads;
    }

    private void scan(List<EggBatch.Head<Object>> heads, int now) {
        for (var h : heads) batch.collect(h, now);
        batch.match(now, this::owner, l -> false);
    }

    // egg-1798620775745.jsonl, boss frames 20 and 66. Arrival order and ownership are independent.
    private List<EggBatch.Head<Object>> recorded(int base, int tick, double y, double[][] points) {
        var bosses = tick < 100
                ? List.of(new net.minecraft.world.phys.Vec3(-510.390625,102.795166015625,-726.424072265625),
                          new net.minecraft.world.phys.Vec3(-510.484375,102.795166015625,-726.486572265625))
                : List.of(new net.minecraft.world.phys.Vec3(-516.296875,98.795166015625,-722.549072265625),
                          new net.minecraft.world.phys.Vec3(-510.390625,102.795166015625,-727.455322265625));
        var heads = new java.util.ArrayList<EggBatch.Head<Object>>();
        for (int i = 0; i < points.length; i++) {
            var point = new net.minecraft.world.phys.Vec3(points[i][0], y, points[i][1]);
            var h = add(base + i * 4, tick, y);
            for (var boss : bosses) {
                double dx = point.x - boss.x, dz = point.z - boss.z;
                if (TarantulaEggTracker.near(point, boss))
                    h.include(boss == bosses.getFirst() ? local : remote, dx * dx + dz * dz);
            }
            heads.add(h);
        }
        return heads;
    }

    @Test void recordedSevenTickGapRecolorsFirstGroupAndLocksBoth() {
        var a = recorded(1408507, 57, 110.78125, new double[][]{
                {-513.5,-726.5},{-508.5,-726.5},{-510.5,-726.5},{-510.5,-727.5}});
        scan(a, 58);
        assertFalse(a.getFirst().provisional);
        scan(a, 59);
        for (var h : a) {
            assertTrue(h.provisional);
            assertNull(batch.resolve(h, 59));
            assertNull(h.mark);
        }
        var b = recorded(1408562, 64, 110.78125, new double[][]{
                {-509.5,-724.5},{-509.5,-726.5},{-510.5,-729.5},{-508.5,-725.5}});
        scan(b, 66);
        for (var h : a) {
            assertFalse(h.provisional);
            assertEquals(EggBatch.Mark.GUESS_OTHER, h.mark);
            assertSame(remote, h.assigned);
        }
        for (var h : b) {
            assertEquals(EggBatch.Mark.GUESS_LOCAL, h.mark);
            assertSame(local, h.assigned);
        }
        var third = group(1408650, 68, 110.78125);
        scan(third, 70);
        assertNull(third.getFirst().mark);
        assertEquals(EggBatch.Mark.GUESS_OTHER, a.getFirst().mark);
    }

    @Test void recordedSecondRoundKeepsImmediateSinglesAtDifferentHeights() {
        var a = recorded(1409775, 239, 106.78125, new double[][]{
                {-514.5,-721.5},{-517.5,-721.5},{-519.5,-722.5},{-518.5,-721.5}});
        var b = recorded(1409844, 245, 110.78125, new double[][]{
                {-508.5,-727.5},{-511.5,-725.5},{-512.5,-728.5},{-510.5,-724.5}});
        scan(a, 241);
        scan(b, 247);
        for (var h : a) assertSame(local, batch.resolve(h, 240));
        for (var h : b) assertSame(remote, batch.resolve(h, 250));
        for (var heads : List.of(a, b))
            for (var h : heads) assertFalse(h.provisional || h.mark != null);
    }

    @Test void deadlineUsesBirthEvenAfterHistoryExpiresAndEquipmentIsLate() {
        for (int gap : List.of(15, 16)) {
            batch.clear();
            var a = group(100, 0, 90);
            scan(a, 2);
            batch.expire(gap);
            var b = group(300, gap, 90.1);
            b.getLast().ready = false;
            scan(b, gap + 2);
            assertNull(a.getFirst().mark);
            b.getLast().ready = true;
            scan(b, gap + 9);
            assertEquals(gap == 15, a.getFirst().mark == EggBatch.Mark.TIE_LOCAL);
            assertEquals(gap == 16, a.getFirst().provisional);
            assertEquals(gap == 15, b.getFirst().mark == EggBatch.Mark.TIE_OTHER);
        }
    }

    @Test void invalidPartnersCannotConsumePendingGroup() {
        for (String reason : List.of("lost", "height", "different", "overflow", "reset", "extra", "three")) {
            batch.clear();
            var a = group(100, 0, 90);
            scan(a, 2);
            if (reason.equals("lost")) a.getLast().ready = false;
            if (reason.equals("overflow")) batch.overflow(3);
            if (reason.equals("reset")) batch.clear();
            var b = group(200, 7, reason.equals("height") ? 90.11 : 90);
            if (reason.equals("different")) b.getFirst().include(unknown);
            if (reason.equals("extra")) add(216, 7, 90, local).ready = false;
            if (reason.equals("three")) batch.collect(group(300, 7, 90).getFirst(), 9);
            scan(b, 9);
            assertNull(a.getFirst().mark, reason);
            assertNull(b.getFirst().mark, reason);
        }
    }

    @Test void separatedGroupsWithOppositeAnchorsConfirmInsteadOfGuessing() {
        EggBatch.Head<Object> a = null, b = null;
        var left = add(100, 1, 90, remote);
        var right = add(171, 8, 90, local);
        for (int i = 1; i < 4; i++) {
            a = add(100 + 4 * i, 1, 90, remote, local);
            b = add(171 + 4 * i, 8, 90, local, remote);
        }
        scan(List.of(left), 3);
        assertFalse(a.provisional);
        scan(List.of(right), 10);
        assertEquals(EggBatch.Mark.OTHER, a.mark);
        assertEquals(EggBatch.Mark.LOCAL, b.mark);
        assertSame(local, b.assigned);
    }

    @Test void provisionalRequiresLocalEvidenceAndSurvivesTimeout() {
        var g = group(100, 0, 90);
        batch.collect(g.getFirst(), 2);
        batch.match(2, l -> EggBatch.Side.OTHER, l -> true);
        assertFalse(g.getFirst().provisional);
        batch.match(3, l -> EggBatch.Side.UNKNOWN, l -> false);
        assertFalse(g.getFirst().provisional);
        batch.match(4, l -> EggBatch.Side.UNKNOWN, l -> true);
        batch.expire(50);
        batch.match(50, this::owner, l -> false);
        assertTrue(g.getFirst().provisional);
        assertNull(g.getFirst().assigned);
    }
}
