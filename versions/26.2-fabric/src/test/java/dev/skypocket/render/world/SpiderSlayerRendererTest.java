package dev.skypocket.render.world;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SpiderSlayerRendererTest {
    @Test void rotatesHuePreservingAlphaAndContrastsNeutralColors() {
        assertEquals(0x804f79ff, SpiderSlayerRenderer.complement(0x80ffd54f));
        assertEquals(0xff00ffff, SpiderSlayerRenderer.complement(0xffff0000));
        assertEquals(0x60ffffff, SpiderSlayerRenderer.complement(0x60000000));
        assertEquals(0xff303030, SpiderSlayerRenderer.complement(0xffaaaaaa));
    }
}
