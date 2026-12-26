package dev.skypocket.update;

import dev.skypocket.update.UpdateManifest.Build;
import dev.skypocket.update.UpdateManifest.Release;
import dev.skypocket.update.UpdateVersion.Channel;

import java.time.Instant;
import java.util.Comparator;
import java.util.Locale;

/** Side-effect free. A later pending release must not hide an available older one. */
public final class UpdateResolver {
    public enum Platform {
        AUTO, CURSEFORGE, GITHUB;

        public String key() { return name().toLowerCase(Locale.ROOT); }

        public static Platform fromKey(String key) {
            for (Platform platform : values()) if (platform.key().equals(key)) return platform;
            return AUTO;
        }
    }
    public enum Status { AVAILABLE, IGNORED, WAITING, INCOMPATIBLE, CURRENT, AHEAD, NO_BUILD }

    public record Environment(UpdateVersion installed, String minecraft, UpdateVersion loader, int javaVersion) {}
    public record Preferences(Channel channel, Platform platform, UpdateVersion ignored) {}
    public record Candidate(Release release, Build build) {
        public Instant fallbackAt() { return release.publishedAt().plus(UpdatePolicy.AUTO_FALLBACK); }
    }

    /** Optional details are null when absent. Only AVAILABLE should trigger a notification. */
    public record Result(Status status, Candidate recommended, Platform destination,
                         Candidate pending, Instant nextDeadline, Candidate incompatible) {}

    private UpdateResolver() {}

    public static Result resolve(UpdateManifest manifest, Environment env, Preferences prefs, Instant now) {
        Candidate available = null;
        Candidate pending = null;
        Candidate incompatible = null;
        Instant deadline = null;
        Platform destination = null;
        Status status = Status.NO_BUILD;
        var newestFirst = Comparator.comparing(Release::version).reversed();
        for (Release release : manifest.releases().stream().sorted(newestFirst).toList()) {
            Build build = release.minecraft().get(env.minecraft());
            if (build == null || !prefs.channel().accepts(release.version().channel())) continue;
            int order = release.version().compareTo(env.installed());
            if (order <= 0) {
                status = order == 0 ? Status.CURRENT : Status.AHEAD;
                break;
            }
            Candidate candidate = new Candidate(release, build);
            if (env.loader().compareTo(build.loader()) < 0 || env.javaVersion() < build.javaVersion()) {
                if (incompatible == null) incompatible = candidate;
                continue;
            }
            Platform platform = prefs.platform();
            boolean confirmed = build.confirmedAt(now);
            if (platform != Platform.GITHUB && !confirmed) {
                Instant cutoff = candidate.fallbackAt();
                if (platform == Platform.CURSEFORGE || now.isBefore(cutoff)) {
                    if (pending == null) pending = candidate;
                    if (platform == Platform.AUTO && (deadline == null || cutoff.isBefore(deadline))) {
                        deadline = cutoff;
                    }
                    continue;
                }
            }
            available = candidate;
            destination = platform == Platform.GITHUB || !confirmed
                    ? Platform.GITHUB : Platform.CURSEFORGE;
            break;
        }
        if (available != null) {
            status = available.release().version().equals(prefs.ignored()) ? Status.IGNORED : Status.AVAILABLE;
        } else if (pending != null) {
            status = Status.WAITING;
        } else if (incompatible != null) {
            status = Status.INCOMPATIBLE;
        }
        return new Result(status, available, destination, pending, deadline, incompatible);
    }
}
