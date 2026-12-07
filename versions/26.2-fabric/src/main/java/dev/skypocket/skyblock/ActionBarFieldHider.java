package dev.skypocket.skyblock;

import dev.skypocket.chat.ComponentRanges;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Removes from the action bar only the fields the HUD already draws itself.
 *
 * <h2>Why this exists</h2>
 *
 * <p>The old behaviour was a single switch that cancelled the action bar's whole draw call. That hid
 * the fields this module replaces - health, mana, defense, vitality - but it also hid the fields it
 * does not replace: Soulflow armour stacks, dungeon bow tiers, secret counts, and anything Hypixel
 * adds later. On a dungeon run those are the numbers a player is watching, so "hide the duplicate"
 * was really "hide the information".
 *
 * <p>So the bar is rewritten rather than skipped: replaced fields are dropped, everything else is
 * kept, and the survivors keep their colours.
 *
 * <h2>Split into sections, judge each one</h2>
 *
 * <p>Hypixel separates the fields with runs of three or more spaces - five between most fields, four
 * before a sword ticker, twelve around a race timer - sometimes with colour codes in between. So the
 * line is cut on those runs, each section is judged on its own, and the survivors are rejoined with
 * five spaces.
 *
 * <p>This is the structure the reference implementations use (SkyblockAddons, Skysoft), and it is
 * deliberately not "find each field and widen it to its boundaries". That approach needed offset
 * arithmetic, separator widening, and merging of overlapping ranges - three things that each produced
 * a visible bug, the last of them deleting text across a surviving field. Cutting first makes overlap
 * impossible: a section either goes or it stays, and it cannot be half of each.
 *
 * <h2>What decides a section goes</h2>
 *
 * <p>Its <b>glyph</b>, plus one structural case: a section containing {@code (} is the skill-gain
 * segment. The glyphs are {@code \uE010} heart, {@code \uE003} mind, {@code \uE008} defense and
 * {@code \uE028} vitality; they are what the field <em>is</em>, unlike the colour in front of the
 * number, which live samples show varying with status rather than with the field.
 *
 * <p>Anything else - the region name, Soulflow armour, bow tiers, secrets - matches nothing and stays,
 * so a field added by a future update simply keeps showing instead of being swallowed.
 */
public final class ActionBarFieldHider {

    /** Glyph marking a health section. */
    private static final char HEALTH = '\uE010';
    /** Glyph marking a mana section; its overflow part lives in the same section. */
    private static final char MANA = '\uE003';
    /** Glyph marking a defense section. */
    private static final char DEFENSE = '\uE008';
    /** Glyph marking a vitality section. */
    private static final char VITALITY = '\uE028';

    /**
     * The four stat cores, matched on colour-stripped text.
     *
     * <p>Each covers the value and its glyph and nothing else - no trailing words, no appended
     * counters. That is deliberate: what follows a core is something this mod does not replace, so the
     * match must stop at the glyph and leave the rest in place. The patterns are the shapes documented
     * by the reference implementation (SkyblockAddons' {@code regex.json}) minus its optional
     * attachments, which are exactly the parts that must survive here.
     */
    private static final Pattern HEALTH_CORE =
            Pattern.compile("[\\d,.]+/[\\d,.]+\uE010");
    /**
     * Mana and, when present, its overflow part.
     *
     * <p>The overflow ({@code "600ʬ"}) is drawn as part of the mana bar, so it goes with mana. It sits
     * in the same section, separated by a single space - not a separator - which is why it has to be
     * part of this pattern rather than a section of its own.
     */
    private static final Pattern MANA_CORE =
            Pattern.compile("[\\d,.]+/[\\d,.]+\uE003(?: ?-?[\\d,.]+\uE017)?");
    private static final Pattern DEFENSE_CORE =
            Pattern.compile("[\\d,.]+\uE008");
    private static final Pattern VITALITY_CORE =
            Pattern.compile("[\\d,.]+/[\\d,.]+\uE028");

    /**
     * The separator between sections: three or more spaces, with optional colour codes interleaved.
     *
     * <p>Read it as: an optional code, then one space, then at least two more (optional code + one
     * space) units - three spaces total at minimum. Codes are optional at every position because
     * Hypixel sometimes emits a colour change between the spaces ({@code "§a §b   "}).
     *
     * <p>Three is the floor because that is the reference implementation's, and live samples agree:
     * five spaces between most sections, four before a sword ticker, twelve around a race timer - but
     * never two, which is why two can safely be treated as normal spacing inside a section.
     */
    private static final Pattern SEPARATOR = Pattern.compile(
            "(?:\u00A7.)* (?:(?:\u00A7.)* ){2,}");

    /** The separator the output is built with, matching what the server normally uses. */
    private static final String JOINER = "     ";

    /**
     * The skill-gain segment, recognised by its shape rather than by position.
     *
     * <p>It is the only section with a bracketed progress readout, but "contains a bracket" is too
     * loose to delete on: the reference implementation can decide that way because its chain of
     * checks has already ruled out every other section type and because it replaces many more things
     * than this mod does. Here the section is matched on its actual leading shape - a gain amount, the
     * skill name, then the bracket:
     *
     * <pre>
     * +10.9 Combat (313,937.1/600,000)
     * +2 Farming (1.01%)
     * +0 Runecrafting (118,084/0)
     * </pre>
     *
     * <p>The skill name is {@code [A-Za-z]+} rather than a list of the skills this mod knows: the
     * tracker keeps a whitelist for deciding <em>which icon to draw</em>, and reusing that list here
     * would mean a skill added by a future update stopped being hidden. What matters for deletion is
     * only that this really is the gain line.
     *
     * <p>Matched against the section with its colour codes removed, so {@code "§3+10.9 Combat"} and
     * {@code "§5+§d30 §5Runecrafting"} both fit.
     */
    private static final Pattern SKILL_SECTION =
            Pattern.compile("\\+[\\d,.]+[kKmMbB]?\\s+[A-Za-z]+\\s*\\(.*\\)");

    /**
     * The drill-fuel readout, matched with the same pattern {@link DrillFuelTracker} reads.
     *
     * <p>Reused rather than restated: the two have to agree on what the fuel section is, and they
     * already drifted once - a local copy omitted the magnitude suffix, so {@code "217,083/50k Drill
     * Fuel"} was parsed by the tracker (and drawn by its bar) while this class failed to recognise it
     * and left the original on screen. The tracker's pattern is anchored on the word {@code Drill}, so
     * a bare number pair cannot be mistaken for fuel.
     */
    private static final Pattern DRILL_FUEL = DrillFuelTracker.FUEL;

    private ActionBarFieldHider() {
    }

    /**
     * Registers the rewrite hook. Called once from the client initializer.
     *
     * <h2>Order against the parsers - this is load-bearing</h2>
     *
     * <p>Fabric runs {@code MODIFY_GAME} <em>before</em> {@code GAME}, and passes the modified
     * component on to the {@code GAME} listeners. That is why {@link PlayerStatsTracker} and
     * {@link SkillDisplayTracker} listen on {@code ALLOW_GAME}, which runs before any of this: they
     * must parse the message as received, because the sections removed here are exactly the sections
     * they read. Had they stayed on {@code GAME} they would see the bar already stripped, and the HUD
     * would blank out the moment the hiding started working.
     *
     * <p>It holds because the decision below is made from the <em>config</em> - which fields the HUD
     * draws - and never from a parsed value, so nothing here depends on their output.
     */
    public static void init() {
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.MODIFY_GAME.register(
                (message, overlay) -> {
                    if (!overlay) {
                        return message;   // only the action bar; chat is not touched
                    }
                    if (!dev.skypocket.net.SkyBlockDetector.isActive()) {
                        return message;
                    }
                    return rewrite(message);
                });
    }

    /**
     * Rewrites one action bar message.
     *
     * @param message the component exactly as received
     * @return a component with the replaced sections dropped, or {@code message} unchanged when nothing
     *         is replaced or the structure cannot be mapped
     */
    public static Component rewrite(Component message) {
        if (message == null) {
            return null;
        }
        ModConfig cfg = ConfigManager.get();
        boolean hideStats = cfg.statsDisplayBlock.statsEnabled;
        boolean hideSkill = cfg.skillDisplayBlock.skillDisplayEnabled;
        boolean hideDrill = cfg.drillFuelBarBlock.drillFuelBarEnabled;
        if (!hideStats && !hideSkill && !hideDrill) {
            return message;
        }

        // getString(), never a stripped copy: ComponentRanges walks the component in these very
        // coordinates, so a range computed anywhere else deletes the wrong text.
        String text = message.getString();
        if (text.isEmpty()) {
            return message;
        }

        List<int[]> deletions = new ArrayList<>(4);
        Matcher matcher = SEPARATOR.matcher(text);
        int sectionStart = 0;
        int separatorStart = -1;
        while (matcher.find()) {
            int before = deletions.size();
            addReplacedSpans(text, sectionStart, matcher.start(), hideStats, hideSkill, hideDrill,
                    deletions);
            if (deletions.size() > before && isWholeSection(text, sectionStart, matcher.start(),
                    deletions.subList(before, deletions.size()))) {
                // A section removed in full leaves no slot behind. It takes the separator on one side
                // with it: the one in front normally, and the one after it when there is nothing in
                // front (the head of the line). Taking neither leaves the padding the removed section
                // used to have, which is what pushed the survivors along the bar.
                if (separatorStart >= 0) {
                    deletions.add(new int[] {separatorStart, sectionStart});
                } else {
                    deletions.add(new int[] {matcher.start(), matcher.end()});
                }
            }
            separatorStart = matcher.start();
            sectionStart = matcher.end();
        }
        int before = deletions.size();
        addReplacedSpans(text, sectionStart, text.length(), hideStats, hideSkill, hideDrill, deletions);
        if (deletions.size() > before && isWholeSection(text, sectionStart, text.length(),
                deletions.subList(before, deletions.size())) && separatorStart >= 0) {
            deletions.add(new int[] {separatorStart, sectionStart});
        }

        if (deletions.isEmpty()) {
            return message;
        }
        return ComponentRanges.withoutRanges(message, merge(deletions));
    }

    /**
     * Adds the spans of one section that the HUD replaces.
     *
     * <h2>Why a section is not all-or-nothing</h2>
     *
     * <p>Hypixel attaches things to a stat field with no full separator in front of them. A live
     * sample reads:
     *
     * <pre>
     * §65,385/5,010❤  §64⚔
     * </pre>
     *
     * <p>Two spaces - not the three a separator needs - so the health readout and the Soulflow stack
     * count arrive as one section. Deleting the section because it contains the heart glyph also
     * deleted the stacks, which this mod does not display and must therefore keep. The same happens to
     * the bow tier after defense ({@code "❈§a |||§a§l  T3!"}).
     *
     * <p>So a section is matched for its <em>core</em> - the value and its glyph - and only that span
     * is dropped. Whatever trails it stays, which is why the Soulflow count and the bow tier survive
     * without this class having to know what they are. That is the same reason the reference
     * implementation needs a dedicated pass to peel Soulflow stacks off the health section
     * (SkyblockAddons' {@code parseCrimsonArmorAbilityStack}), except that recognising nothing is
     * cheaper and safer than recognising everything.
     */
    private static void addReplacedSpans(String text, int from, int to, boolean hideStats,
                                         boolean hideSkill, boolean hideDrill, List<int[]> out) {
        if (from >= to) {
            return;
        }
        String section = text.substring(from, to);

        if (hideStats) {
            addCore(text, from, section, HEALTH_CORE, out);
            addCore(text, from, section, MANA_CORE, out);
            addCore(text, from, section, DEFENSE_CORE, out);
            addCore(text, from, section, VITALITY_CORE, out);
        }
        if (hideDrill) {
            // The fuel readout is a section to itself: nothing rides on it. Taken whole, or the word
            // would be left behind with a number-less gap in front of it.
            Matcher m = DRILL_FUEL.matcher(stripCodes(section));
            if (m.find() && m.start() == 0) {
                out.add(new int[] {from, to});
            }
        }
        if (hideSkill) {
            Matcher m = SKILL_SECTION.matcher(stripCodes(section));
            if (m.find()) {
                // The skill line is a whole section by itself and has nothing appended to it, so the
                // match covers everything worth deleting. Its span is measured on the stripped text,
                // which would be the wrong coordinate space, so the section is taken whole instead.
                out.add(new int[] {from, to});
            }
        }
    }

    /**
     * Whether the spans just recorded cover the section from end to end.
     *
     * <p>Only then does the section leave nothing behind, and only then may the separator beside it go.
     * A partially replaced section keeps its separator: what survived is a field in its own right and
     * needs the gap it has always had.
     */
    private static boolean isWholeSection(String text, int from, int to, List<int[]> spans) {
        if (spans.isEmpty()) {
            return false;
        }
        int covered = 0;
        for (int[] span : spans) {
            covered += Math.min(span[1], to) - Math.max(span[0], from);
        }
        return covered >= to - from;
    }

    /**
     * Finds where one stat core sits inside a section and records its span in whole-message
     * coordinates.
     *
     * <p>The core is matched on the colour-stripped section so the offsets it reports are offsets into
     * the stripped text; they are then mapped back by walking the original and counting only the
     * characters the pattern could have seen. The mapping is a lookup, not arithmetic on code counts,
     * because the two strings differ by exactly the codes removed.
     *
     * <p>What happens to the surrounding blank space depends on whether anything survives:
     *
     * <ul>
     *   <li><b>Nothing survives</b> - the section was only this field. The blanks and the codes belong
     *       to the removed field, so the span is padded out to them; otherwise the survivors would
     *       keep a double-width gap. The caller then drops the separator in front of the section, as a
     *       fully removed section leaves no slot behind.</li>
     *   <li><b>Something survives</b> - the section also carries a Soulflow count or a bow tier. Then
     *       only the core goes and the space stays: it is the gap the survivor used to have, and
     *       deleting it is what made the tier collide with the count.</li>
     * </ul>
     *
     * <p>The colour code that introduces the field is treated differently again, depending on whether
     * what survives carries a code of its own:
     *
     * <ul>
     *   <li><b>It does not</b> - the healing wand ticker is written {@code "❤+§c120▆"}, with a bare
     *       {@code +} that has no code of its own and inherits the one in front. That code has to stay
     *       or the {@code +} falls back to white.</li>
     *   <li><b>It does</b> - a Soulflow count or a bow tier is written with its own code
     *       ({@code "❤  §64⚔"}, {@code "❈§a |||"}). The code in front belonged to the removed field
     *       and is deleted with it, or the survivor would open with a second, redundant one.</li>
     * </ul>
     */
    private static void addCore(String text, int sectionStart, String section, Pattern core,
                                List<int[]> out) {
        String stripped = stripCodes(section);
        Matcher m = core.matcher(stripped);
        if (!m.find()) {
            return;
        }
        int start = section.length() == stripped.length()
                ? m.start()
                : originalIndex(section, m.start());
        int end = section.length() == stripped.length()
                ? m.end()
                : originalEnd(section, m.end());

        boolean wholeSection = m.start() == 0 && m.end() == stripped.length();
        if (wholeSection) {
            // Everything in the section is this field, so take the codes that introduce it and the
            // blanks on both sides.
            start = codeStart(section, start);
            while (start > 0 && section.charAt(start - 1) == ' ') {
                start--;
            }
            while (end < section.length() && section.charAt(end) == ' ') {
                end++;
            }
        } else if (m.start() == 0) {
            // The field starts the section and something trails it. Take the single space that
            // separated them - it belonged to the field - but stop there.
            while (end < section.length() && section.charAt(end) == ' ') {
                end++;
            }
            if (survivorCarriesItsOwnCode(section, end)) {
                start = codeStart(section, start);
            }
        }
        out.add(new int[] {sectionStart + start, sectionStart + end});
    }

    /**
     * Whether the text that survives from {@code from} opens with a colour code of its own.
     *
     * <p>Decides whether the removed field's leading code may be deleted with it. Spaces are skipped
     * first: they are part of the gap, not of the surviving content.
     */
    private static boolean survivorCarriesItsOwnCode(String section, int from) {
        int i = from;
        while (i < section.length() && section.charAt(i) == ' ') {
            i++;
        }
        return i < section.length() && section.charAt(i) == '\u00A7';
    }

    /**
     * Maps an index in the colour-stripped text back to the same character in the original.
     *
     * <p>Walks the original, skipping {@code §x} pairs, until {@code strippedIndex} visible characters
     * have been passed. An index equal to the stripped length maps past the last visible character, and
     * any codes trailing it are deliberately not consumed: they introduce whatever comes next.
     */
    private static int originalIndex(String section, int strippedIndex) {
        int visible = 0;
        int i = 0;
        while (i < section.length()) {
            if (section.charAt(i) == '\u00A7' && i + 1 < section.length()) {
                i += 2;
                continue;
            }
            if (visible == strippedIndex) {
                return i;
            }
            visible++;
            i++;
        }
        return section.length();
    }

    /**
     * The index just past the character that ends a core, skipping forward over nothing.
     *
     * <p>{@link #originalIndex} answers "where does the character at this stripped offset begin", which
     * is right for a start and wrong for an end: the end must point past the last matched character,
     * and the codes that follow it belong to whatever comes next. Reading the end as a start is what
     * deleted the {@code §a} that introduced the bow tier, leaving the tier to inherit the defense
     * colour.
     */
    private static int originalEnd(String section, int strippedEnd) {
        int visible = 0;
        int i = 0;
        while (i < section.length()) {
            if (section.charAt(i) == '\u00A7' && i + 1 < section.length()) {
                i += 2;
                continue;
            }
            visible++;
            i++;
            if (visible == strippedEnd) {
                return i;
            }
        }
        return section.length();
    }

    /** Walks back over the {@code §x} pairs that introduce the text starting at {@code index}. */
    private static int codeStart(String section, int index) {
        int start = index;
        while (start >= 2 && section.charAt(start - 2) == '\u00A7') {
            start -= 2;
        }
        return start;
    }

    /** The section with its colour codes removed, so patterns see only what a player reads. */
    private static String stripCodes(String section) {
        StringBuilder out = new StringBuilder(section.length());
        int i = 0;
        while (i < section.length()) {
            if (section.charAt(i) == '\u00A7' && i + 1 < section.length()) {
                i += 2;
            } else {
                out.append(section.charAt(i));
                i++;
            }
        }
        return out.toString();
    }

    /** Sorts and coalesces deletions that touch, so the rebuild walks the text once per gap. */
    private static List<int[]> merge(List<int[]> ranges) {
        ranges.sort((a, b) -> Integer.compare(a[0], b[0]));
        List<int[]> out = new ArrayList<>(ranges.size());
        for (int[] range : ranges) {
            if (!out.isEmpty() && range[0] <= out.get(out.size() - 1)[1]) {
                int[] last = out.get(out.size() - 1);
                last[1] = Math.max(last[1], range[1]);
            } else {
                out.add(new int[] {range[0], range[1]});
            }
        }
        return out;
    }
}
