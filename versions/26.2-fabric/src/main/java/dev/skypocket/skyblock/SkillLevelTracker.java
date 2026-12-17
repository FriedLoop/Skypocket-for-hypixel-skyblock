package dev.skypocket.skyblock;

import net.minecraft.client.Minecraft;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the current level of a skill from Hypixel's tab list.
 *
 * <p>The tab list is the only server-provided level source. It is parsed on demand
 * (only when an ActionBar line has a percentage instead of current/total), so the
 * normal XP path never scans the tab list.
 */
public final class SkillLevelTracker {
    /**
     * One pattern per skill, compiled once.
     *
     * <p>It used to be built inside {@link #level}, which compiled a fresh {@link Pattern} on every
     * ActionBar line with a percentage - the one path that also scans and sorts the whole tab list,
     * so the cheapest saving was worth taking.
     */
    private static final Map<SkillDisplayTracker.Skill, Pattern> PATTERNS = patterns();
    private static final Set<String> OTHER_SKILL_LABELS = Set.of(
            "alchemy", "carpentry", "dungeoneering", "hunting", "runecrafting", "social", "taming");

    private SkillLevelTracker() {
    }

    private static Map<SkillDisplayTracker.Skill, Pattern> patterns() {
        Map<SkillDisplayTracker.Skill, Pattern> out =
                new EnumMap<>(SkillDisplayTracker.Skill.class);
        for (SkillDisplayTracker.Skill skill : SkillDisplayTracker.Skill.values()) {
            out.put(skill, Pattern.compile("(?i)\\b" + Pattern.quote(skill.displayName())
                    + "\\s+(\\d+)\\s*:\\s*(?:MAX|[\\d.,]+%?)"));
        }
        return out;
    }

    public static int level(SkillDisplayTracker.Skill skill) {
        if (skill == null) {
            return -1;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return -1;
        }
        Pattern pattern = PATTERNS.get(skill);
        if (pattern == null) {
            return -1;
        }
        List<String> lines = TabListText.allLines(mc);
        for (String line : lines) {
            Matcher matcher = pattern.matcher(line);
            if (matcher.find()) {
                try {
                    return Integer.parseInt(matcher.group(1));
                } catch (NumberFormatException ignored) {
                    return -1;
                }
            }
        }
        return -1;
    }

    /** Whether a Tab entry label names a skill followed by its level. */
    public static boolean isSkillLabel(String label) {
        int separator = label.lastIndexOf(' ');
        if (separator < 0 || separator == label.length() - 1) {
            return false;
        }
        String level = label.substring(separator + 1);
        if (!level.chars().allMatch(Character::isDigit)) {
            return false;
        }
        String name = label.substring(0, separator).stripTrailing();
        for (SkillDisplayTracker.Skill skill : SkillDisplayTracker.Skill.values()) {
            if (name.equalsIgnoreCase(skill.displayName())) {
                return true;
            }
        }
        return OTHER_SKILL_LABELS.contains(name.toLowerCase(Locale.ROOT));
    }
}
