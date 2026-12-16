package dev.skypocket.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileNameTest {

    @Test
    void acceptsOrdinaryNames() {
        assertTrue(FileName.usable("Dark"));
        assertTrue(FileName.usable("我的主题"));
        assertTrue(FileName.usable("v1.2"));
        assertTrue(FileName.usable("a b"));
    }

    @Test
    void rejectsPathsAndReservedNames() {
        for (String bad : new String[]{
                "", " ", ".", "..", "../x", "a/b", "a\\b", "C:\\x", "a:b", "CON", "con.json",
                "NUL", "COM1", "LPT9", "a\tb", "trailing.", "trailing ", "a..b"
        }) {
            assertFalse(FileName.usable(bad), "should reject: " + bad);
        }
    }

    @Test
    void resolveStaysInsideBase(@TempDir Path base) {
        Path target = FileName.resolve(base, "theme", ".json");
        assertTrue(target != null && target.startsWith(base.toAbsolutePath().normalize()));
        assertEquals(base.toAbsolutePath().normalize().resolve("theme.json"), target);
        assertNull(FileName.resolve(base, "../escape", ".json"));
        assertNull(FileName.resolve(base, "a/b", ".json"));
    }
}
