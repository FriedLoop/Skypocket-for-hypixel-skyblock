package dev.skypocket.sound;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.i18n.Localization;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Local diagnostics share the alert backend. Slot controls only stop their own handles. */
public final class SoundProbe {
    private static final SoundProbe MAIN = new SoundProbe();
    private static final SoundProbe SECOND = new SoundProbe();
    private SoundPlayback handle;

    private SoundProbe() {}

    public static LiteralArgumentBuilder<FabricClientCommandSource> command() {
        var root = ClientCommands.literal("soundtest").executes(ctx ->
                feedback("/skypocket soundtest native|tone|mp3|delay|second [volume] [pitch]\n"
                        + "mention|ability|break · pair · status · stop (A) · clear (A+B)\n"
                        + Localization.tr("cache 查询缓存 · warm 预热已选文件 · flush 清空缓存")));
        for (String mode : List.of("native", "tone", "mp3", "delay", "second")) {
            root.then(ClientCommands.literal(mode).executes(ctx -> run(mode, 0.5f, 1))
                    .then(ClientCommands.argument("volume", FloatArgumentType.floatArg(0, 2))
                            .executes(ctx -> run(mode, FloatArgumentType.getFloat(ctx, "volume"), 1))
                            .then(ClientCommands.argument("pitch", FloatArgumentType.floatArg(0.5f, 2))
                                    .executes(ctx -> run(mode, FloatArgumentType.getFloat(ctx, "volume"),
                                            FloatArgumentType.getFloat(ctx, "pitch"))))));
        }
        for (String module : List.of("mention", "ability", "break"))
            root.then(ClientCommands.literal(module).executes(ctx -> configured(module)));
        root.then(ClientCommands.literal("cache").executes(ctx ->
                feedback(Localization.tr("声音缓存统计") + "\n" + SoundManager.cacheStatus())));
        root.then(ClientCommands.literal("warm").executes(ctx -> feedback(warming(SoundManager.warmConfigured()))));
        root.then(ClientCommands.literal("flush").executes(ctx -> feedback(flushed(SoundManager.flush()))));
        root.then(ClientCommands.literal("pair").executes(ctx -> {
            run("mp3", 0.35f, 1);
            return run("pair", 0.35f, 0.75f);
        }));
        root.then(ClientCommands.literal("status").executes(ctx ->
                feedback("reloads=" + SoundManager.reloads() + "\nA: " + MAIN.status() + "\nB: " + SECOND.status())));
        root.then(ClientCommands.literal("stop").executes(ctx -> {
            MAIN.stop();
            return feedback("A · " + Localization.tr("音频测试已停止"));
        }));
        root.then(ClientCommands.literal("clear").executes(ctx -> {
            clear();
            return feedback("A+B · " + Localization.tr("音频测试已停止"));
        }));
        return root;
    }

    static String warming(int count) {
        return count == 0 ? Localization.tr("没有需要预热的自定义音效")
                : Localization.tr("已安排预热 %d 个自定义音效").formatted(count);
    }

    static void warmed(SoundWarmup.Result result) {
        feedback(Localization.tr("预热完成 · 成功 %d · 失败 %d · 跳过 %d")
                .formatted(result.ready(), result.failed(), result.skipped()));
    }

    static String flushed(PcmCache.Reset removed) {
        return Localization.tr("已清理声音缓存 · 移除 %d 项（%d B）· 取消 %d 个在途任务")
                .formatted(removed.entries(), removed.bytes(), removed.pending());
    }

    private static int configured(String module) {
        var cfg = ConfigManager.get();
        var chat = cfg.mentionAlertBlock;
        var skill = cfg.miningAbilityReminderBlock;
        var mining = cfg.miningBreakPredictBlock;
        MAIN.stop();
        MAIN.handle = switch (module) {
            case "mention" -> SoundManager.playTracked(chat.mentionAlertSound, chat.mentionAlertVolume, chat.mentionAlertPitch);
            case "ability" -> SoundManager.playTracked(skill.miningAbilityReminderSound, skill.miningAbilityReminderVolume,
                    skill.miningAbilityReminderPitch);
            case "break" -> SoundManager.playTracked(mining.miningBreakSound, mining.miningBreakSoundVolume,
                    mining.miningBreakSoundPitch);
            default -> throw new IllegalArgumentException(module);
        };
        return feedback("A · " + module + " · " + MAIN.status());
    }

    private static int run(String mode, float volume, float pitch) {
        SoundProbe slot = (mode.equals("second") || mode.equals("pair")) ? SECOND : MAIN;
        slot.stop();
        if (volume == 0) return feedback(Localization.tr("音量为零，已跳过"));
        slot.handle = switch (mode) {
            case "native" -> SoundManager.playTracked(SoundManager.DEFAULT_SOUND, volume, pitch);
            case "mp3", "pair", "delay" -> SoundManager.decode(FabricLoader.getInstance().getGameDir()
                    .resolve("skypocket/sound-test/probe.mp3"), volume, pitch, mode.equals("delay"), PlaybackPurpose.PREVIEW);
            default -> SoundManager.tone(volume, pitch);
        };
        return feedback((slot == MAIN ? "A" : "B") + " · " + slot.status());
    }

    private String status() {
        return handle == null ? Localization.tr("未运行") : handle.status();
    }

    private void stop() {
        if (handle != null) handle.stop();
        handle = null;
    }

    static void clear() {
        MAIN.stop();
        SECOND.stop();
    }

    private static int feedback(String message) {
        var player = Minecraft.getInstance().player;
        if (player != null) player.sendSystemMessage(Component.literal("[SkyPocket] " + message));
        return 1;
    }
}
