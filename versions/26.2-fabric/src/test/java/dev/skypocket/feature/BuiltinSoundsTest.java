package dev.skypocket.feature;

import com.google.gson.JsonParser;
import dev.skypocket.sound.BuiltinSounds;
import dev.skypocket.ui.widget.SoundPickerModel;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import static dev.skypocket.ui.widget.SoundPickerModel.Group.*;
import static org.junit.jupiter.api.Assertions.*;

class BuiltinSoundsTest {
    private static final String CHAT = "skypocket:builtin.chat_mention";

    private SoundPickerModel picker(boolean english) {
        var events = new ArrayList<>(BuiltinSounds.LABELS.keySet());
        events.add("minecraft:ui.button.click");
        events.add("test:other");
        return new SoundPickerModel(events, List.of("chat_mention.mp3"), false, false,
                SoundSettings.presets(english));
    }

    @Test void separatesFourGroupsAndKeepsLibraryFileOnly() {
        var model = picker(false);
        var headings = model.filter("").stream().filter(row -> row.entry() == null).toList();
        assertEquals(List.of(CUSTOM, BUILTIN, MINECRAFT, MOD), headings.stream().map(SoundPickerModel.Row::group).toList());
        assertEquals(List.of(1, 10, 1, 1), headings.stream().map(SoundPickerModel.Row::count).toList());
        assertEquals(1, model.fileCount());
        assertEquals("chat_mention.mp3", model.filterCustom("").getFirst().entry().id());
        assertTrue(model.filterCustom("skypocket").isEmpty());
        assertEquals(BUILTIN, model.find(CHAT).group());
    }

    @Test void bilingualTermsAndStableIdsFindTheSamePreset() {
        for (boolean english : List.of(false, true)) {
            var model = picker(english);
            assertEquals(english ? "Twin Stars · Chat Mention" : "双星 · 聊天提及", model.find(CHAT).name());
            assertEquals(english ? "Soft Tap · Button Click" : "轻叩 · 点击",
                    model.find("skypocket:builtin.button_click").name());
            assertEquals(english ? "Star Glint · Slider Tick" : "星芒 · 滑条",
                    model.find("skypocket:builtin.slider_tick").name());
            assertEquals(english ? "Triple Chime · Mining Ready" : "三响 · 技能就绪",
                    model.find("skypocket:builtin.mining_ready").name());
            assertEquals(english ? "Shattered Light · Block Break" : "碎光 · 破坏预测",
                    model.find("skypocket:builtin.block_break").name());
            assertEquals(english ? "Urgent Signal · Pillar Alert" : "急令 · 火柱",
                    model.find("skypocket:builtin.pillar_alert").name());
            assertEquals(english ? "Ember · Fire Pit" : "焰涌 · 火坑",
                    model.find("skypocket:builtin.fire_pit").name());
            for (var id : BuiltinSounds.LABELS.keySet()) {
                for (var query : List.of(id, picker(false).find(id).name(), picker(true).find(id).name())) {
                    assertFalse(query.isBlank());
                    assertTrue(model.filter(query).stream().anyMatch(r -> r.entry() == model.find(id)), query);
                }
            }
            assertEquals(10, model.filter("内置").getFirst().count());
        }
    }

    @Test void unavailableResourceIsNotOfferedAndFolderFailureDoesNotHidePresets() {
        var model = new SoundPickerModel(List.of(CHAT), List.of(), false, true, SoundSettings.presets(false));
        assertNotNull(model.find(CHAT));
        assertNull(model.find("skypocket:builtin.slider_tick"));
        assertTrue(model.filterCustom("").isEmpty());
        assertNull(model.find("skypocket:custom_stream"));
    }

    @Test void everyPresetHasItsOwnNonStreamingVorbisResource() throws Exception {
        String root = "/assets/skypocket/";
        var paths = new HashSet<String>();
        try (var in = getClass().getResourceAsStream(root + "sounds.json")) {
            assertNotNull(in);
            var json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (String id : BuiltinSounds.LABELS.keySet()) {
                var sounds = json.getAsJsonObject(id.substring("skypocket:".length())).getAsJsonArray("sounds");
                assertEquals(1, sounds.size());
                String path = sounds.get(0).getAsString();
                assertTrue(path.startsWith("skypocket:builtin/"));
                assertTrue(paths.add(path));
                try (var ogg = getClass().getResourceAsStream(root + "sounds/" + path.substring("skypocket:".length()) + ".ogg")) {
                    assertNotNull(ogg, path);
                    String header = new String(ogg.readNBytes(64), StandardCharsets.ISO_8859_1);
                    assertTrue(header.startsWith("OggS") && header.contains("vorbis"));
                }
            }
        }
    }
}
