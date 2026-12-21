package dev.skypocket.gui;

import dev.skypocket.i18n.Localization;

import java.util.Arrays;
import java.util.Locale;

/** Each branch inherits only its own ancestors' matches. Siblings never share terms. */
final class SearchQuery {
    enum Field {
        MODULE(100, 85, 70), SETTING(95, 80, 60), GROUP(96, 50, 50);

        final int exact, prefix, contains;

        Field(int exact, int prefix, int contains) {
            this.exact = exact;
            this.prefix = prefix;
            this.contains = contains;
        }

        int score(String name, String token) {
            if (name.equals(token)) return exact;
            if (name.startsWith(token)) return prefix;
            return name.contains(token) ? contains : 0;
        }
    }

    private final String[] words;
    private final String phrase;
    private final boolean[] tagCodes;

    SearchQuery(String text) {
        words = Arrays.stream(text.strip().toLowerCase(Locale.ROOT).split("(?U)\\s+"))
                .distinct().toArray(String[]::new);
        phrase = String.join(" ", words);
        tagCodes = new boolean[words.length];
        for (int i = 0; i < words.length; i++) tagCodes[i] = FeatureTag.isCode(words[i]);
    }

    record Match(int[] scores, int rank, boolean expand) {}

    Match module(Feature feature) {
        int[] tags = new int[words.length];
        for (int i = 0; i < words.length; i++) {
            if (feature.matchesTag(words[i])) tags[i] = 30;
        }
        return match(tags, feature.rawName(), feature.name(), Field.MODULE);
    }

    Match child(Match parent, String label, Field field) {
        // Once a named ancestor matched every word, list its visible subtree in declaration
        // order after direct hits. A badge alone is a module filter, not a named ancestor.
        Match result = match(parent.scores(), label, "", field);
        if (!parent.expand() || result.rank() > 0) return result;
        return new Match(parent.scores(), 1, true);
    }

    private Match match(int[] inherited, String key, String display, Field field) {
        String source = key.toLowerCase(Locale.ROOT);
        String english = Localization.english(key).toLowerCase(Locale.ROOT);
        String current = display.toLowerCase(Locale.ROOT);
        int[] scores = inherited.clone();
        int total = 0;
        boolean complete = true;
        boolean direct = false;
        for (int i = 0; i < words.length; i++) {
            String word = words[i];
            // A complete capability code filters the whole path (e.g. MOV must not match "moving").
            int own = tagCodes[i] ? 0 : Math.max(field.score(source, word), Math.max(field.score(english, word), field.score(current, word)));
            direct |= own > 0;
            scores[i] = Math.max(own, scores[i]);
            complete &= scores[i] > 0;
            total += own > 0 ? own : scores[i];
        }
        if (!complete || (!direct && field != Field.MODULE)) return new Match(scores, 0, false);
        if (words.length > 1) {
            int whole = Math.max(field.score(source, phrase),
                    Math.max(field.score(english, phrase), field.score(current, phrase)));
            if (whole > 0) total = (100 + whole) * words.length;
        }
        return new Match(scores, total, direct && field != Field.SETTING);
    }
}
