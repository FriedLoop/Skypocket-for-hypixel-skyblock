package dev.skypocket.diagnostics;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class BlazeCaptureTest {
    @Test
    void pillarUsesChangingHitsAndDoesNotTreatPitsAsPillars() {
        assertTrue(BlazeCapture.pillar("§6§l2s §c§l8 hits"));
        assertTrue(BlazeCapture.pillar("1s 1 hit"));
        assertFalse(BlazeCapture.pillar("Fire Pits!"));
        assertFalse(BlazeCapture.pillar("AURIC ♨5 03:42"));
    }

    @Test
    void capturesDemonBodiesAndPossiblePitVisuals() {
        for (String type : new String[]{"blaze", "wither_skeleton", "zombified_piglin", "guardian", "armor_stand",
                "text_display", "block_display", "item_display", "falling_block", "area_effect_cloud"}) {
            assertTrue(BlazeCapture.candidate(type), type);
        }
        assertFalse(BlazeCapture.candidate("player"));
    }

    @Test
    void tracePreservesUnicodeOrderAndReportsDroppedPackets(@TempDir Path dir) throws IOException {
        BlazeTrace log = new BlazeTrace(dir);
        log.event("entity", 42, "ⓆⓊⒶⓏⒾⒾ\nIMMUNE", null);
        for (int i = 0; i < 256; i++) assertTrue(log.acceptParticle());
        assertFalse(log.acceptParticle());
        assertNull(log.advance());
        assertTrue(log.acceptParticle());
        log.event("block", 3, 4, 5, "air");
        log.finish("world change");
        var rows = Files.readAllLines(log.file).stream().map(s -> JsonParser.parseString(s).getAsJsonArray()).toList();
        assertEquals(5, rows.size());
        assertEquals("ⓆⓊⒶⓏⒾⒾ\nIMMUNE", rows.get(1).get(4).getAsString());
        assertTrue(rows.get(1).get(5).isJsonNull());
        assertEquals("particlesDropped", rows.get(2).get(2).getAsString());
        assertEquals(1, rows.get(2).get(3).getAsInt());
        assertEquals(1, rows.get(3).get(0).getAsInt());
        assertEquals("world change", rows.getLast().get(3).getAsString());
    }
}
