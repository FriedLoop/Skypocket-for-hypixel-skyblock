package dev.skypocket.diagnostics;

import dev.skypocket.SkyPocketLog;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reports at startup which of the {@code require = 0} injections in this build no longer resolve.
 *
 * <p>Most of this mod's injections are {@code require = 0} (see the note on {@code EntityMixin}):
 * when a target method is renamed or removed, the affected cosmetic feature silently stops working
 * instead of aborting mixin application. The cost of that choice is silence - a player whose glow
 * filter no longer applies cannot tell whether the toggle is broken or the hook never landed. This
 * check turns that silence into one WARN line naming the features that are off.
 *
 * <h2>Where the target list comes from</h2>
 *
 * <p>{@code mixin-targets.txt}, generated at build time by {@code generateMixinTargetManifest} from
 * the preprocessed and Bloom-rewritten mixin sources. One line per target:
 * {@code declaringClass \t methodName \t feature}.
 *
 * <p>Two earlier designs are recorded here because both looked correct and both were wrong:
 *
 * <ul>
 *   <li><b>A hand-written table.</b> Fourteen entries against forty-odd handlers. It named
 *       {@code LivingEntity#getAttackAnim}, which 26.3 compiles to {@code getSwingAnimation}, and
 *       {@code ItemInHandRenderer#swingArm}, whose class 26.3 renames to
 *       {@code FirstPersonHandsAndItemsRenderer}. Both were reported missing on 26.3 while working
 *       fine, and everything else was never probed at all.</li>
 *   <li><b>Self-registration from a static block in each mixin.</b> This survived a full offline
 *       verification - the blocks were in the bytecode and a {@code Class.forName} test fired them -
 *       and then produced "no mixin targets registered" in the real game on both versions. Mixin
 *       owns that package: its classes are transformed and are never class-initialised by the JVM,
 *       so a static block inside one only runs if something explicitly loads it, which nothing
 *       does. <b>The offline test could not have caught this, because it did the loading itself.</b>
 *   </li>
 * </ul>
 *
 * <p>Reading a generated file avoids both: the list is derived from the same sources that were
 * compiled, so it cannot drift, and nothing has to be initialised at runtime.
 *
 * <p>Diagnostic only. Every step is wrapped: a broken diagnostic must not become a crash source.
 */
public final class MixinTargetCheck {
    private static final SkyPocketLog LOGGER = SkyPocketLog.of("mixin");

    /**
     * Packed by {@code generateMixinTargetManifest}; see the class comment for the format.
     *
     * <p>Path is root-relative: the generator writes it under {@code generated/mixinTargets/skypocket/}
     * and {@code processResources} packs that directory as-is, so it lands at {@code /skypocket/}.
     * An earlier version wrote {@code dev/skypocket/mixin-targets.txt} while this constant said
     * {@code /skypocket/...}, and the probe would have reported "resource missing" at runtime - the
     * same class of mistake as the static-block design: correct-looking, only wrong when actually run.
     */
    private static final String MANIFEST = "/skypocket/mixin-targets.txt";

    /** Never instantiated. */
    private MixinTargetCheck() {
    }

    /** One injection target: the class mixed into, the method, and what breaks without it. */
    private record Target(String declaringClass, String methodName, String feature) {
    }

    /**
     * Logs one WARN naming every target that could not be found, or one DEBUG line when all are
     * present.
     *
     * <p>Called once from the client initialiser.
     */
    public static void report() {
        List<Target> targets;
        try {
            targets = readManifest();
        } catch (Throwable t) {
            LOGGER.warn("could not read {}; the mixin probe is not running: {}", MANIFEST, t.toString());
            return;
        }
        if (targets.isEmpty()) {
            // A build with no require = 0 injections is possible in principle, but not in this mod:
            // every feature that hooks vanilla goes through one. Empty means the generator produced
            // nothing, which is a build bug worth saying out loud rather than reporting "all clear".
            LOGGER.warn("{} listed no mixin targets; the generator that writes it found none, so "
                    + "silent injection failures will not be reported", MANIFEST);
            return;
        }

        Map<String, List<String>> missingByFeature = new LinkedHashMap<>();
        try {
            for (Target target : targets) {
                if (!hasMethod(target.declaringClass(), target.methodName())) {
                    missingByFeature
                            .computeIfAbsent(target.feature(), k -> new ArrayList<>())
                            .add(target.declaringClass() + "#" + target.methodName());
                }
            }
        } catch (Throwable t) {
            LOGGER.debug("mixin probe aborted: {}", t.toString());
            return;
        }

        if (missingByFeature.isEmpty()) {
            LOGGER.debug("all {} mixin targets present", targets.size());
            return;
        }
        // One line, keyed by feature: the reader wants to know which feature is off, not which of
        // forty class#method pairs failed.
        LOGGER.warn("{} mixin target(s) not found in this Minecraft version; those features are "
                + "disabled: {}", missingByFeature.size(), missingByFeature);
    }

    /** How many targets the manifest listed; lets a test prove the file was actually packed. */
    public static int targetCount() {
        try {
            return readManifest().size();
        } catch (Throwable t) {
            return 0;
        }
    }

    private static List<Target> readManifest() throws Exception {
        InputStream in = MixinTargetCheck.class.getResourceAsStream(MANIFEST);
        if (in == null) {
            throw new IllegalStateException("resource missing from the jar");
        }
        List<Target> targets = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                String[] parts = line.split("\t", 3);
                if (parts.length == 3 && !parts[0].isBlank() && !parts[1].isBlank()) {
                    targets.add(new Target(parts[0], parts[1], parts[2]));
                }
            }
        }
        return targets;
    }

    /**
     * Whether {@code className} declares a method with this name. Never throws.
     *
     * <p>Inherited declarations count: several targets are overridden up a class chain, and Mixin
     * finds them there too.
     *
     * <p><b>Loaded without initialising.</b> {@code Class.forName(name)} runs the class's static
     * initialiser, and a Minecraft class's initialiser touches registries and codecs that are not
     * ready at the point this report runs. Doing so raised {@code NoClassDefFoundError} /
     * {@code NoSuchMethodError}, which was then indistinguishable from "the method is gone" - a
     * offline test reported eight features as broken while they worked. Reflection over method
     * signatures needs no initialisation, so {@code initialize = false} is both correct and safer.
     */
    private static boolean hasMethod(String className, String methodName) {
        try {
            ClassLoader loader = MixinTargetCheck.class.getClassLoader();
            Class<?> current = Class.forName(className, false, loader);
            while (current != null) {
                for (Method method : current.getDeclaredMethods()) {
                    if (method.getName().equals(methodName)) {
                        return true;
                    }
                }
                current = current.getSuperclass();
            }
            return false;
        } catch (Throwable t) {
            return false;
        }
    }
}
