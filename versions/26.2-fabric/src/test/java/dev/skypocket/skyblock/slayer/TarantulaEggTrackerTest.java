package dev.skypocket.skyblock.slayer;

import dev.skypocket.config.ModConfig;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static dev.skypocket.skyblock.slayer.TarantulaEggTracker.*;
import static org.junit.jupiter.api.Assertions.*;

class TarantulaEggTrackerTest {
    @Test void coversRecordedTopHeadsAndRejectsWrongHeightOrRadius() {
        var label = new Vec3(-506.62838, 92.80005, -775.02048);
        assertTrue(near(new Vec3(-506.5, 100.78125, -778.5), label));
        assertTrue(near(new Vec3(-498.5, 95.78125, -839.5), new Vec3(-499.41675, 87.78442, -838.52319)));
        assertTrue(near(label.add(4.5, 7.5, 0), label));
        assertTrue(near(label.add(0, 8.5, 4.5), label));
        assertFalse(near(label.add(3.3, 8, 3.3), label));
        assertFalse(near(label.add(0, 7.49, 0), label));
        assertFalse(near(label.add(0, 8.51, 0), label));
        assertFalse(near(label.add(0, -8, 0), label));
    }

    @Test void rejectsCocoonAndUnnamedLowerPartsEvenWithIdenticalSkin() {
        assertTrue(top(true, true, false, true));
        assertFalse(top(true, true, true, false));
        assertFalse(top(true, true, true, true));
        assertFalse(top(true, true, false, false));
        assertFalse(top(true, false, false, true));
        assertFalse(top(false, true, false, true));
    }

    @Test void recognizesRecordedProfileWithoutAcceptingAnotherSkin() {
        String json = """
                {"textures":{"SKIN":{"url":"http://textures.minecraft.net/texture/4ceb0ed8fc2272b3d3d820676d52a38e7b2e8da8c687a233e0dabaa16c0e96df"}}}
                """;
        var encoded = Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        assertTrue(SlayerHead.matchesTexture(encoded, SKIN));
        assertFalse(SlayerHead.matchesTexture(encoded, SKIN.substring(0, 16)));
        assertFalse(NukekubiTracker.matchesTexture(encoded));
        assertFalse(SlayerHead.matchesTexture("!", SKIN));
    }

    @Test void simultaneousUnknownLabelVetoesAndSeparationCannotReassign() {
        var source = new EggBatch.Head<Object>(1, 0, 80);
        Object local = new Object(), unknown = new Object();
        assertNull(source.unique());
        source.include(local);
        source.include(local);
        assertSame(local, source.unique());
        source.include(unknown);
        assertNull(source.unique());
        source.include(local);
        assertNull(source.unique());
    }

    @Test void onlyOwnedBroodfatherVCanCreateEggs() {
        String name = "Tarantula Broodfather";
        String text = name + " V 7.4M/10M❤";
        assertTrue(localSource(name, text, "Abc", "abc"));
        assertFalse(localSource(name, text, "other", "abc"));
        assertFalse(localSource(name, text, null, "abc"));
        assertFalse(localSource(name, name + " IV 2M❤", "abc", "abc"));
        assertFalse(localSource("Conjoined Brood", "Conjoined Brood 12M❤", "abc", "abc"));
    }

    @Test void radarAndHighlightAreIndependentOfNametags() {
        var cfg = new ModConfig();
        cfg.slayerNametagBlock.slayerNametagEnabled = false;
        var s = cfg.spiderSlayerHelperBlock;
        assertFalse(s.active());
        s.enabled = true;
        assertTrue(s.needsEggs());
        assertTrue(SlayerRadar.preferSpider(cfg));
        assertTrue(SlayerBossTracker.needsBoss(cfg, "Conjoined Brood"));
        s.highlight = false;
        assertFalse(s.needsEggs());
        assertTrue(SlayerBossTracker.needsBoss(cfg, "Tarantula Broodfather"));
        s.bossRadar = false;
        assertFalse(SlayerRadar.spiderEnabled(cfg));
        assertFalse(SlayerBossTracker.needsBoss(cfg, "Tarantula Broodfather"));
        s.eggRadar = true;
        assertTrue(s.needsEggs());
        assertTrue(SlayerRadar.enabled(cfg));
        s.radar = false;
        assertFalse(s.active());
        s.highlight = true;
        assertTrue(s.needsEggs());
        assertFalse(SlayerRadar.spiderEnabled(cfg));
    }
}
