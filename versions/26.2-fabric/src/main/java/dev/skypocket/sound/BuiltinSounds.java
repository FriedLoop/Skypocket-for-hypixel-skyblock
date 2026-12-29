package dev.skypocket.sound;

import dev.skypocket.config.SoundDefaults;

import java.util.Map;

/** Local resource events. Only these explicit IDs are exposed as bundled presets. */
public final class BuiltinSounds {
    private BuiltinSounds() {}

    public static final Map<String, String> LABELS = Map.ofEntries(
            Map.entry(SoundDefaults.MENU_OPEN, "星屑 · 打开界面"),
            Map.entry(SoundDefaults.BUTTON_CLICK, "轻叩 · 点击"),
            Map.entry(SoundDefaults.SLIDER_TICK, "星芒 · 滑条"),
            Map.entry(SoundDefaults.CHAT_MENTION, "双星 · 聊天提及"),
            Map.entry(SoundDefaults.MINING_READY, "三响 · 技能就绪"),
            Map.entry(SoundDefaults.BLOCK_BREAK, "碎光 · 破坏预测"),
            Map.entry(SoundDefaults.SEA_CREATURE, "浮泡 · 传奇海怪"),
            Map.entry(SoundDefaults.DAGGER_SWITCH, "拔刃 · 匕首切换"),
            Map.entry(SoundDefaults.PILLAR_ALERT, "急令 · 火柱"),
            Map.entry(SoundDefaults.FIRE_PIT, "焰涌 · 火坑"));
}
