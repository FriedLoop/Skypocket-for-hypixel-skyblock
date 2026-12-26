package dev.skypocket.update;

import net.fabricmc.loader.api.SemanticVersion;
import net.fabricmc.loader.api.VersionParsingException;

import java.util.Locale;
import java.util.regex.Pattern;

/** Strict SkyPocket release names, ordered numerically by Fabric. */
public final class UpdateVersion implements Comparable<UpdateVersion> {
    public enum Channel {
        STABLE, BETA, ALPHA;

        public String key() { return name().toLowerCase(Locale.ROOT); }

        public static Channel fromKey(String key) {
            for (Channel channel : values()) if (channel.key().equals(key)) return channel;
            return BETA;
        }

        public boolean accepts(Channel candidate) {
            return candidate == STABLE || this == ALPHA || this == candidate;
        }
    }

    private static final String NUMBER = "(?:0|[1-9][0-9]{0,8})";
    private static final Pattern FORMAT = Pattern.compile("v?(" + NUMBER + "\\." + NUMBER + "\\." + NUMBER
            + "(?:-(alpha|beta)\\." + NUMBER + ")?)");

    private final SemanticVersion value;
    private final Channel channel;

    private UpdateVersion(String version, Channel channel) {
        this.channel = channel;
        try {
            value = SemanticVersion.parse(version);
        } catch (VersionParsingException e) {
            throw new IllegalArgumentException(version, e);
        }
    }

    public static UpdateVersion parse(String raw) {
        var match = FORMAT.matcher(raw);
        if (!match.matches()) throw new IllegalArgumentException("Unsupported SkyPocket version: " + raw);
        return new UpdateVersion(match.group(1), switch (match.group(2)) {
            case null -> Channel.STABLE;
            case "beta" -> Channel.BETA;
            default -> Channel.ALPHA;
        });
    }

    public Channel channel() { return channel; }
    @Override public String toString() { return value.getFriendlyString(); }
    @Override public int compareTo(UpdateVersion other) { return value.compareTo(other.value); }
    @Override public boolean equals(Object obj) {
        return obj instanceof UpdateVersion other && toString().equals(other.toString());
    }
    @Override public int hashCode() { return toString().hashCode(); }
}
