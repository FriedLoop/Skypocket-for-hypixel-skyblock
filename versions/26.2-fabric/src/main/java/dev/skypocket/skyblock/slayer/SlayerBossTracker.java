package dev.skypocket.skyblock.slayer;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.net.ClientSession;
import dev.skypocket.net.SkyBlockDetector;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.animal.wolf.WolfVariant;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.spider.CaveSpider;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.zombie.Zombie;

import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Client-thread boss identities shared by nametags, combat assists and radar, independent of visibility. */
public final class SlayerBossTracker {
    private static final double SCAN_RANGE = 32;
    private static final long WOLF_LABEL_GRACE_MS = 10_000;
    private static final double SLAYER_SCALE = 1.1;
    private static final Map<Entity, Boss> BY_BODY = new IdentityHashMap<>();
    private static final Map<Entity, Boss> BY_STAND = new IdentityHashMap<>();
    private static final Map<Wolf, Long> T5_LAST_SEEN = new IdentityHashMap<>();
    private static final List<Boss> VOIDGLOOMS = new ArrayList<>();
    private static BiConsumer<Entity, Entity> infernoObserver;

    /** Optional diagnostic consumer of the local body and health label. Pass null to detach. */
    public static void observeInferno(BiConsumer<Entity, Entity> observer) {
        infernoObserver = observer;
    }

    private SlayerBossTracker() {}

    public static void init() {
        ClientSession.registerLevelScoped(SlayerBossTracker::reset);
    }

    /** The owner is unknown until a spatially unambiguous owner line appears. */
    record Boss(Entity boss, Entity stand, String name, String text, String owner) {
        boolean local(String player) {
            return SlayerLabelBinding.isOwnedBy(owner, player);
        }

        boolean wolf() {
            return isWolf(name);
        }
    }

    static Collection<Boss> bosses() {
        return BY_BODY.values();
    }

    static List<Boss> voidglooms() {
        return VOIDGLOOMS;
    }

    static Iterable<Wolf> packmasters() {
        return T5_LAST_SEEN.keySet();
    }

    static boolean needsVoidgloom(ModConfig cfg) {
        var enderman = cfg.endermanSlayerHelperBlock;
        return enderman.endermanHelperEnabled && (enderman.endermanHelperHideOtherLasers
                || enderman.endermanHelperZeroPingLaser || enderman.endermanHelperRadarEnabled
                || enderman.yangGlyphAlert);
    }

    // Keep an unpaired T5 label as a competitor until its body and owner resolve.
    private static final List<Entity> SPIDER_LABELS = new ArrayList<>();

    static List<Entity> spiderLabels() { return SPIDER_LABELS; }
    static Boss binding(Entity label) { return BY_STAND.get(label); }

    static boolean isSpider(String name) {
        return "Tarantula Broodfather".equals(name) || "Conjoined Brood".equals(name);
    }

    static boolean needsBoss(ModConfig cfg, String name) {
        return cfg.slayerNametagBlock.slayerNametagEnabled
                || (isSpider(name) && cfg.spiderSlayerHelperBlock.active())
                || ("Inferno Demonlord".equals(name) && (infernoObserver != null || cfg.blazeSlayerHelperBlock.enabled))
                || (isWolf(name) && cfg.wolfSlayerHelperBlock.wolfHelperEnabled)
                || ("Voidgloom Seraph".equals(name) && needsVoidgloom(cfg));
    }

    public static void scan() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        ModConfig cfg = ConfigManager.get();
        boolean active = cfg.spiderSlayerHelperBlock.active() || infernoObserver != null || cfg.blazeSlayerHelperBlock.enabled || cfg.slayerNametagBlock.slayerNametagEnabled
                || cfg.wolfSlayerHelperBlock.wolfHelperEnabled || needsVoidgloom(cfg);
        if (!active || level == null || mc.player == null || !SkyBlockDetector.isActive()) {
            reset();
            return;
        }

        SPIDER_LABELS.clear();
        // Keep live bindings outside discovery range. Drop both indexes before admitting replacements.
        BY_STAND.values().removeIf(b -> b.stand.isRemoved() || gone(b.boss) || !needsBoss(cfg, b.name));
        BY_BODY.clear();
        for (Boss bound : BY_STAND.values()) BY_BODY.put(bound.boss, bound);
        List<Entity> labels = level.getEntities(mc.player, mc.player.getBoundingBox().inflate(SCAN_RANGE),
                e -> e instanceof ArmorStand || e instanceof Display.TextDisplay);
        for (Entity stand : labels) {
            if (BY_STAND.containsKey(stand)) continue;
            String text = SlayerLabelBinding.textOf(stand);
            if (cfg.blazeSlayerHelperBlock.enabled && text != null) BlazeSlayerHelper.discover(stand, text);
            String name = nameOf(text);
            if (name == null || !needsBoss(cfg, name)) continue;
            Entity body = SlayerLabelBinding.resolveBody(stand, e -> matchesBody(e, name));
            if (body == null && "Packmaster Soul".equals(name)) {
                // T5's fast-moving body can outrun the narrow name-line box.
                var nearby = level.getEntities(stand, stand.getBoundingBox().inflate(2, 3, 2),
                        e -> matchesBody(e, name));
                if (nearby.size() == 1) body = nearby.getFirst();
            }
            if (body == null || BY_BODY.containsKey(body)) {
                if (cfg.spiderSlayerHelperBlock.needsEggs() && isSpider(name) && tierOf(name, text) == 5)
                    SPIDER_LABELS.add(stand);
                continue;
            }
            Boss bound = new Boss(body, stand, name, text, null);
            BY_STAND.put(stand, bound);
            BY_BODY.put(body, bound);
        }

        VOIDGLOOMS.clear();
        long now = System.currentTimeMillis();
        var bindings = BY_STAND.entrySet().iterator();
        while (bindings.hasNext()) {
            var entry = bindings.next();
            Boss bound = entry.getValue();
            String text = SlayerLabelBinding.textOf(bound.stand);
            String name = nameOf(text);
            if (name == null || (!name.equals(bound.name) && !matchesBody(bound.boss, name))) {
                bindings.remove();
                BY_BODY.remove(bound.boss);
                continue;
            }
            String owner = bound.owner;
            // Already bound split labels bypass discovery, including when the helper was just enabled.
            if (cfg.blazeSlayerHelperBlock.enabled && BlazeSlayerHelper.isSplit(name)) {
                BlazeSlayerHelper.discover(bound.stand, text);
            }
            if (owner == null) owner = SlayerLabelBinding.ownerNear(level, bound.stand, BY_STAND.keySet());
            if (!text.equals(bound.text) || !java.util.Objects.equals(owner, bound.owner)) {
                bound = new Boss(bound.boss, bound.stand, name, text, owner);
                entry.setValue(bound);
                BY_BODY.put(bound.boss, bound);
            }
            if (cfg.spiderSlayerHelperBlock.needsEggs() && isSpider(name) && tierOf(name, text) == 5)
                SPIDER_LABELS.add(bound.stand);
            if ("Voidgloom Seraph".equals(name)) VOIDGLOOMS.add(bound);
            if (infernoObserver != null && "Inferno Demonlord".equals(name)
                    && bound.local(mc.player.getName().getString())) {
                infernoObserver.accept(bound.boss, bound.stand);
            }
            if (cfg.wolfSlayerHelperBlock.wolfHelperEnabled && "Packmaster Soul".equals(name)
                    && bound.boss instanceof Wolf wolf) {
                T5_LAST_SEEN.put(wolf, now);
            }
        }
        // Only the T5 world assists bridge label loss. Radar and nametags need a current binding.
        if (!cfg.wolfSlayerHelperBlock.wolfHelperEnabled) T5_LAST_SEEN.clear();
        T5_LAST_SEEN.entrySet().removeIf(e -> gone(e.getKey()) || now - e.getValue() > WOLF_LABEL_GRACE_MS);
    }

    static void reset() {
        SPIDER_LABELS.clear();
        BY_BODY.clear();
        BY_STAND.clear();
        T5_LAST_SEEN.clear();
        VOIDGLOOMS.clear();
    }

    static boolean gone(Entity entity) {
        return entity.isRemoved() || !entity.isAlive()
                || (entity instanceof LivingEntity living && living.getHealth() <= 0f);
    }

    static boolean matchesBody(Entity entity, String name) {
        if (!(entity instanceof LivingEntity living) || gone(entity)) return false;
        if (BlazeSlayerHelper.isSplit(name)) return BlazeSlayerHelper.matchesSplitBody(entity, name);
        boolean scaled = living.getAttributeValue(Attributes.SCALE) >= SLAYER_SCALE;
        // An invisible T5 riding a summon is still the boss.
        if (entity instanceof Wolf wolf) return wolfBody(name, wolf.isBaby(), scaled, variantOf(wolf));
        if (!scaled) return false;
        if (entity.isInvisible() && !wearsArmour(entity)) return false;
        return switch (name) {
            case "Revenant Horror", "Atoned Horror" -> entity instanceof Zombie;
            case "Tarantula Broodfather", "Conjoined Brood" -> entity instanceof Spider && !(entity instanceof CaveSpider);
            case "Voidgloom Seraph" -> entity instanceof EnderMan;
            case "Inferno Demonlord" -> entity instanceof Blaze;
            default -> false;
        };
    }

    static boolean wolfBody(String name, boolean baby, boolean scaled, String variant) {
        if (baby || !scaled) return false;
        return ("Sven Packmaster".equals(name) && "minecraft:pale".equals(variant))
                || ("Packmaster Soul".equals(name) && "minecraft:snowy".equals(variant));
    }

    /** A wolf's coat as a registry key, or null when it cannot be read. */
    static String variantOf(Wolf wolf) {
        try {
            Holder<WolfVariant> holder =
                    ((dev.skypocket.mixin.WolfVariantAccessor) wolf).sky$getVariant();
            ClientLevel level = Minecraft.getInstance().level;
            if (holder == null || level == null) {
                return null;
            }
            Identifier key = level.registryAccess()
                    .lookupOrThrow(net.minecraft.core.registries.Registries.WOLF_VARIANT)
                    .getKey(holder.value());
            return key == null ? null : key.toString();
        } catch (Exception e) {
            return null;
        }
    }

    /** Whether an entity has anything in an equipment slot. */
    private static boolean wearsArmour(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        return !living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()
                || !living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).isEmpty()
                || !living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.LEGS).isEmpty()
                || !living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET).isEmpty();
    }

    static String nameOf(String text) {
        if (text == null) return null;
        String line = text.trim();
        if (!line.endsWith("\u2764") && !line.endsWith("\u2764 \uE01A") && !line.endsWith(" Hits")) return null;
        return bossNameIn(line);
    }

    static boolean isSlayerText(String text) {
        return nameOf(text) != null;
    }

    private static String bossNameIn(String stripped) {
        if (stripped == null) {
            return null;
        }
        String best = null;
        for (String candidate : BOSS_NAMES) {
            if (stripped.contains(candidate) && (best == null || candidate.length() > best.length())) {
                best = candidate;
            }
        }
        return best;
    }

    static boolean isWolf(String name) {
        return "Sven Packmaster".equals(name) || "Packmaster Soul".equals(name);
    }

    /**
     * Boss names as they appear in the floating text.
     *
     * <p>Checked with {@code contains} on the colour-stripped line. These are the five slayer bosses;
     * minibosses and demons are deliberately absent, because this feature does not redraw them.
     */
    private static final List<String> BOSS_NAMES = List.of(
            "Revenant Horror",
            // Revenant T5 is renamed, the same way Packmaster Soul and Conjoined Brood are. The card
            // never appeared for it because the name was not in this list at all.
            "Atoned Horror",
            "Tarantula Broodfather",
            // The tarantula's second phase renames itself. Without this the phase-2 card was never
            // recognised, so the fight lost its redraw halfway through and the vanilla text stayed.
            "Conjoined Brood",
            "Sven Packmaster",
            // Packmaster T5 is a different name, not a renamed Sven: "Sven Packmaster" is not a
            // substring of it, so without this entry the tier was never recognised at all.
            "Packmaster Soul",
            "Voidgloom Seraph",
            "Inferno Demonlord", BlazeSlayerHelper.QUAZII, BlazeSlayerHelper.TYPHOEUS);

    /**
     * The names tier five uses instead of its own.
     *
     * <p>Each rework so far renamed the boss rather than numbering it, so these lines carry no roman
     * numeral at all - see {@link #tierOf}.
     */
    private static final java.util.Set<String> TIER_FIVE_NAMES = java.util.Set.of(
            "Packmaster Soul", "Atoned Horror", "Conjoined Brood");

    /**
     * The tier, as the roman numeral after the boss name.
     *
     * <p>Live text reads {@code "[Lv655] \uE078 Voidgloom Seraph IV 100 Hits"}: {@code [Lv655]} is the
     * mob's level, and a separate roman numeral after the name is the slayer tier. An earlier pattern
     * looked for {@code Lv} followed by roman characters, which only ever matched the level - a broken
     * input that quietly produced tier 0 for every boss.
     */
    private static final Pattern TIER =
            Pattern.compile("(?:Horror|Broodfather|Packmaster|Seraph|Demonlord)\\s+(?<tier>[IVX]+)");
    static int tierOf(String bossName, String stripped) {
        int parsed = parseTier(stripped);
        if (parsed > 0) {
            return parsed;
        }
        return TIER_FIVE_NAMES.contains(bossName) ? 5 : 0;
    }

    static int parseTier(String stripped) {
        Matcher m = TIER.matcher(stripped);
        return m.find() ? romanToInt(m.group("tier")) : 0;
    }
    /** Roman numeral to int, for the tier suffix. Returns 0 for anything unexpected. */
    static int romanToInt(String roman) {
        return switch (roman.toUpperCase(Locale.ROOT)) {
            case "I" -> 1;
            case "II" -> 2;
            case "III" -> 3;
            case "IV" -> 4;
            case "V" -> 5;
            default -> 0;
        };
    }

}
