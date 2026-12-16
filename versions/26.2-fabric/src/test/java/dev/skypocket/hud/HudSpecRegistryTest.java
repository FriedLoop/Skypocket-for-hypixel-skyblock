package dev.skypocket.hud;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HudSpecRegistryTest {

    @Test
    void duplicateTargetFailsExplicitly() {
        HudSpec spec = spec("TEST_HUD_TARGET_A");
        HudSpecRegistry.register("TEST_HUD_TARGET_A", spec);
        assertSame(spec, HudSpecRegistry.byTarget("TEST_HUD_TARGET_A"));
        assertThrows(IllegalArgumentException.class,
                () -> HudSpecRegistry.register("TEST_HUD_TARGET_A", spec("OTHER")));
    }

    @Test
    void incompleteRegistrationFailsExplicitly() {
        assertThrows(IllegalArgumentException.class, () -> HudSpecRegistry.register("", spec("X")));
    }

    @Test
    void allPreservesAndExposesRegisteredSpecs() {
        HudSpec spec = spec("TEST_HUD_TARGET_B");
        HudSpecRegistry.register("TEST_HUD_TARGET_B", spec);
        assertTrue(HudSpecRegistry.all().contains(spec));
    }

    @Test
    void specCanOptOutOfPositionSync() {
        assertTrue(spec("TEST_HUD_SYNC_DEFAULT").synced());
        HudSpec excluded = HudSpec.builder()
                .label("x").moduleId("m").target("TEST_HUD_SYNC_OFF")
                .lines(List::of)
                .x(c -> 0, (c, v) -> { })
                .y(c -> 0, (c, v) -> { })
                .scale(c -> 1, (c, v) -> { })
                .defaults(0, 0)
                .excludeFromPositionSync()
                .build();
        assertFalse(excluded.synced());
    }

    private static HudSpec spec(String target) {
        return HudSpec.builder()
                .label("x").moduleId("m").target(target)
                .lines(List::of)
                .x(c -> 0, (c, v) -> { })
                .y(c -> 0, (c, v) -> { })
                .scale(c -> 1, (c, v) -> { })
                .defaults(0, 0)
                .build();
    }
}
