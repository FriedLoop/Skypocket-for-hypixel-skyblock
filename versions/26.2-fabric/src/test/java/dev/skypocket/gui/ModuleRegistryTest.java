package dev.skypocket.gui;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class ModuleRegistryTest {

    @Test
    void duplicateIdKeepsFirstAndRejectsSecond() {
        String id = "test_duplicate_id";
        Feature first = new Module(id, "first", Category.HUD, () -> true, value -> { }, List.of());
        Feature second = new Module(id, "second", Category.HUD, () -> true, value -> { }, List.of());

        ModuleRegistry.register(first);
        ModuleRegistry.register(second);

        assertEquals(1, ModuleRegistry.features().stream().filter(f -> f.id().equals(id)).count());
        assertSame(first, ModuleRegistry.byId(id));
    }

    @Test
    void featuresViewIsUnmodifiable() {
        boolean rejected = false;
        try {
            ModuleRegistry.features().clear();
        } catch (UnsupportedOperationException expected) {
            rejected = true;
        }
        assertEquals(true, rejected);
    }
}
