package dev.skypocket.sound;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SoundGainTest {
    @Test void preservesUnityAndProtectsAgainstInvalidGain() {
        for (float value : new float[]{0f, .25f, .99f, 1f, Float.NaN, Float.POSITIVE_INFINITY})
            assertEquals(1f, SoundGain.boost(value));
        assertEquals(SoundGain.boost(2f), SoundGain.boost(3f));
        assertNull(SoundRequest.parse("test.mp3", 0f, 1f));
    }

    @Test void nativeBuiltinAndMp3UseTheSameDecibelCurve() {
        for (String id : new String[]{"minecraft:entity.experience_orb.pickup",
                "skypocket:builtin.chat_mention", "test.mp3", "other:alert"}) {
            for (int percent = 100; percent <= 200; percent++) {
                var request = SoundRequest.parse(id, percent / 100f, 1f);
                double db = 20 * Math.log10(SoundGain.boost(request.volume()));
                assertEquals((percent - 100) / 10.0, db, 0.00001);
            }
        }
    }
}
