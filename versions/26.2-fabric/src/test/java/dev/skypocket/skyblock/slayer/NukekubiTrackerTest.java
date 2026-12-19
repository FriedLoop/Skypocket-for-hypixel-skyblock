package dev.skypocket.skyblock.slayer;

import dev.skypocket.skyblock.slayer.EndermanSlayerHelper.BossSnapshot;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NukekubiTrackerTest {
    private static final BossSnapshot LOCAL = new BossSnapshot(1, "local", Vec3.ZERO);

    @Test
    void acceptsMeasuredLocalOffsetsWithUnrelatedBossesNearby() {
        var other = new BossSnapshot(2, "other", new Vec3(2, 0, 0));
        for (double dx : new double[]{0.074, 0.352, 0.644}) {
            assertTrue(NukekubiTracker.uniqueLocalSource(new Vec3(dx, 2.21875, 0), List.of(LOCAL, other)));
        }
    }

    @Test
    void rejectsUnknownForeignAndAmbiguousLaunchesRegardlessOfOrder() {
        var point = new Vec3(0, 2.2, 0);
        assertFalse(NukekubiTracker.uniqueLocalSource(point, List.of()));
        for (String owner : List.of("unknown", "other", "local")) {
            var competing = new BossSnapshot(2, owner, new Vec3(0.8, 0, 0));
            if (!owner.equals("local")) assertFalse(NukekubiTracker.uniqueLocalSource(point, List.of(competing)));
            assertFalse(NukekubiTracker.uniqueLocalSource(point, List.of(competing, LOCAL)));
            assertFalse(NukekubiTracker.uniqueLocalSource(point, List.of(LOCAL, competing)));
        }
    }

    @Test
    void launchUsesHorizontalRadiusAndSignedHeight() {
        var bosses = List.of(LOCAL);
        assertTrue(NukekubiTracker.uniqueLocalSource(new Vec3(0, 1.8, 1), bosses));
        assertTrue(NukekubiTracker.uniqueLocalSource(new Vec3(1, 2.6, 0), bosses));
        assertFalse(NukekubiTracker.uniqueLocalSource(new Vec3(0.8, 2.2, 0.8), bosses));
        assertFalse(NukekubiTracker.uniqueLocalSource(new Vec3(0, -2.2, 0), bosses));
        assertFalse(NukekubiTracker.uniqueLocalSource(new Vec3(0, 2.61, 0), bosses));
        assertFalse(NukekubiTracker.uniqueLocalSource(new Vec3(0, 1.79, 0), bosses));
    }

    @Test
    void identifiesSkinWithoutDependingOnProfileMetadata() {
        String skin = "https://textures.minecraft.net/texture/"
                + "eb07594e2df273921a77c101d0bfdfa1115abed5b9b2029eb496ceba9bdbb4b3";
        assertTrue(NukekubiTracker.matchesTexture(Base64.getEncoder().encodeToString(skin.getBytes(StandardCharsets.UTF_8))));
        assertFalse(NukekubiTracker.matchesTexture("invalid!"));
        assertFalse(NukekubiTracker.matchesTexture("e30="));
    }
}
