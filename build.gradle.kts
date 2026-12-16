import groovy.json.JsonSlurper
import java.util.zip.ZipFile
import java.lang.module.ModuleDescriptor
import org.gradle.api.plugins.BasePluginExtension
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.language.jvm.tasks.ProcessResources

/** Windows PowerShell 5.1 locally; PowerShell 7 (pwsh) on Linux/macOS CI runners. */
val guardShell: List<String> =
    if (System.getProperty("os.name").lowercase().contains("win")) {
        listOf("powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File")
    } else {
        listOf("pwsh", "-NoProfile", "-File")
    }

plugins {
    // Version of loom is pinned here because every version subproject shares this script.
    id("net.fabricmc.fabric-loom")
    id("dev.deftu.gradle.tools.bloom")
}

/** Subproject name carries the target version: "26.2-fabric" -> project "26.2-fabric", mc "26.2". */
val mcProject: String = project.name
val mcVersion: String = mcProject.removeSuffix("-fabric")

/** Per-version property, e.g. `fabric_version.26.2`; missing keys fail loudly instead of defaulting. */
fun versioned(name: String, fallback: String? = null): String =
    (project.findProperty("$name.$mcVersion")?.toString() ?: fallback)
        ?: throw AssertionError("gradle.properties needs '$name.$mcVersion' for $mcProject")

/** Numeric Minecraft version comparison, used to gate the Bloom rules. */
fun atLeast(version: String): Boolean =
    ModuleDescriptor.Version.parse(mcVersion) >= ModuleDescriptor.Version.parse(version)


/** "26.3" -> 260300, the same encoding the preprocessor uses for its version nodes. */
fun versionCode(v: String): Int {
    val parts = v.split(".").map { it.toIntOrNull() ?: 0 }
    return (parts.getOrElse(0) { 0 } * 10000) + (parts.getOrElse(1) { 0 } * 100)
            + parts.getOrElse(2) { 0 }
}

/**
 * Resolves `//#if MC>=260300` style directives for one target version.
 *
 * <p>The multiversion plugin in use does not generate one version's tree from another here, so this
 * does it explicitly: only `MC` and integer literals are understood, which is all the build needs.
 * Nested blocks are supported, `//#elseif` and `//#else` included.
 */
fun resolveDirectives(text: String, mc: Int): String {
    fun eval(expr: String): Boolean {
        val e = expr.trim()
        val m = Regex("([A-Za-z_][A-Za-z0-9_]*|\\d+)\\s*(>=|<=|==|!=|>|<)\\s*([A-Za-z_][A-Za-z0-9_]*|\\d+)")
                .find(e) ?: return e == "true"
        fun value(token: String): Long = if (token == "MC") mc.toLong() else token.toLongOrNull() ?: 0L
        val left = value(m.groupValues[1])
        val right = value(m.groupValues[3])
        return when (m.groupValues[2]) {
            ">=" -> left >= right
            "<=" -> left <= right
            "==" -> left == right
            "!=" -> left != right
            ">" -> left > right
            else -> left < right
        }
    }

    val out = StringBuilder(text.length)
    // Each frame: whether the enclosing block is active, whether this one is, whether else was seen.
    val active = ArrayDeque<Boolean>()
    val taken = ArrayDeque<Boolean>()
    val elseSeen = ArrayDeque<Boolean>()
    fun live(): Boolean = active.all { it }

    text.lineSequence().forEach { line ->
        val trimmed = line.trim()
        when {
            trimmed.startsWith("//#if ") -> {
                val ok = eval(trimmed.removePrefix("//#if "))
                active.addLast(live() && ok)
                taken.addLast(ok)
                elseSeen.addLast(false)
            }
            trimmed.startsWith("//#elseif ") -> {
                if (taken.isEmpty()) return@forEach
                val parentLive = active.dropLast(1).all { it }
                val already = taken.last()
                val ok = !already && eval(trimmed.removePrefix("//#elseif "))
                active.removeLast()
                active.addLast(parentLive && ok)
                taken.removeLast()
                taken.addLast(already || ok)
            }
            trimmed == "//#else" -> {
                if (taken.isEmpty()) return@forEach
                val parentLive = active.dropLast(1).all { it }
                val already = taken.last()
                active.removeLast()
                active.addLast(parentLive && !already)
                elseSeen.removeLast()
                elseSeen.addLast(true)
            }
            trimmed == "//#endif" -> {
                if (active.isNotEmpty()) active.removeLast()
                if (taken.isNotEmpty()) taken.removeLast()
                if (elseSeen.isNotEmpty()) elseSeen.removeLast()
            }
            else -> if (live()) out.appendLine(line)
        }
    }
    return out.toString()
}
version = project.property("mod_version").toString()
group = project.property("maven_group").toString()

configure<BasePluginExtension> {
    archivesName.set("${project.property("archives_base_name")}-$mcProject")
}

repositories {
    // ModMenu (only used for the optional config-screen entrypoint)
    maven { name = "TerraformersMC"; url = uri("https://maven.terraformersmc.com/releases/") }
    // JLayer (MP3 decoding for custom mention-alert sounds)
    mavenCentral()
}

// Essential Loom adds a repository named "MavenCentralLWJGL" that takes exclusive ownership of
// org.lwjgl resolution. For 26.2 it points at Maven Central, but 26.2 needs
// org.lwjgl:lwjgl-freetype:3.4.1-mojang-2.15.0.3 - one of Mojang's own FreeType builds, which exists
// only on libraries.minecraft.net. Because the repository claims the whole group, the "Mojang"
// repository that loom also registers is never consulted, and the build fails saying the module does
// not exist. 26.3 asks for 3.4.3-mojang-2.15.0 by a route that does not trip this, which is why only
// one version broke, and why clearing the Gradle cache never helped: nothing was cached to begin with.
//
// Pointing that repository's URL at Mojang's host fixes it without touching resolution rules: the
// name and its exclusivity stay as loom set them, only the host changes.
repositories.whenObjectAdded {
    if (this is MavenArtifactRepository && name == "MavenCentralLWJGL") {
        setUrl("https://libraries.minecraft.net/")
    }
}

dependencies {
    "minecraft"("com.mojang:minecraft:$mcVersion")

    implementation("net.fabricmc:fabric-loader:${versioned("loader_version")}")
    implementation("net.fabricmc.fabric-api:fabric-api:${versioned("fabric_version")}")

    // ModMenu is optional: compile against it, but do not require it at runtime.
    compileOnly("com.terraformersmc:modmenu:${versioned("modmenu_version")}")

    // JLayer decodes MP3 for custom mention-alert sounds (bundled into the mod jar).
    implementation("javazoom:jlayer:1.0.1")
    "include"("javazoom:jlayer:1.0.1")

    // Tests cover the UI kernel's pure logic - layout arithmetic, style resolution, paint-pass
    // selection - none of which touches Minecraft. See the ui-kernel test source set below.
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

/**
 * Source rewrites applied per target version, on top of what the preprocessor copies over.
 *
 * <p>Rules are plain substring replacements and are applied in order, so a more specific rule must come
 * before a shorter one that would match its prefix.
 */
bloom {
    if (atLeast("26.3")) {
        // 26.3 renumbered the mouse buttons (left is 1 there, 0 before), so every literal comparison
        // is routed through one helper that knows the difference.
        replacement("event.button() == 0",
                "dev.skypocket.gui.widget.MouseButtons.isLeft(event.button())")
        replacement("event.button() != 0",
                "!dev.skypocket.gui.widget.MouseButtons.isLeft(event.button())")
        replacement("event.button() == 1",
                "dev.skypocket.gui.widget.MouseButtons.isRight(event.button())")

        // Renames that are pure spelling / package moves.
        // Only part of the package moved: Std140Builder / Std140SizeCalculator stayed behind.
        replacement("com.mojang.blaze3d.buffers.GpuBuffer",
                "com.mojang.renderpearl.api.buffers.GpuBuffer")
        replacement("com.mojang.blaze3d.buffers.TransientMemory",
                "com.mojang.renderpearl.api.buffers.TransientMemory")
        replacement("net.minecraft.world.entity.monster.EnderMan",
                "net.minecraft.world.entity.monster.Enderman")
        // The import was qualified but the usages are bare, so both forms need the rule.
        replacement("EnderMan", "Enderman")
        replacement("import net.minecraft.client.renderer.ItemInHandRenderer;",
                "import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;")
        replacement("@Mixin(ItemInHandRenderer.class)",
                "@Mixin(FirstPersonHandsAndItemsRenderer.class)")
        // The GPU abstraction moved out of blaze3d into the RenderPearl API.
        replacement("com.mojang.blaze3d.textures.", "com.mojang.renderpearl.api.textures.")
        replacement("com.mojang.blaze3d.pipeline.RenderPipeline",
                "com.mojang.renderpearl.api.pipeline.RenderPipeline")
        replacement("com.mojang.blaze3d.pipeline.DepthStencilState",
                "com.mojang.renderpearl.api.pipeline.DepthStencilState")
        replacement("com.mojang.blaze3d.platform.CompareOp",
                "com.mojang.renderpearl.api.pipeline.CompareOp")
        replacement("com.mojang.blaze3d.GpuFormat", "com.mojang.renderpearl.api.GpuFormat")

        // 26.3 replaced GLFW with an SDL-backed window layer; keys come from InputConstants now.
        replacement("import org.lwjgl.glfw.GLFW;", "")
        replacement("import org.lwjgl.glfw.GLFW", "")
        replacement("InputConstants.Type.KEYSYM", "InputConstants.Type.KEYBOARD")
        // Both the imported and the fully-qualified form collapse to the same InputConstants constant.
        replacement("org.lwjgl.glfw.GLFW.GLFW_KEY_",
                "com.mojang.blaze3d.platform.InputConstants.KEY_")
        replacement("GLFW.GLFW_KEY_", "com.mojang.blaze3d.platform.InputConstants.KEY_")
        // 26.3 renamed the modifier and keypad keys (there is no KEY_ENTER / KEY_KP_ENTER at all).
        replacement("InputConstants.KEY_KP_ENTER", "InputConstants.KEY_RETURN")
        replacement("InputConstants.KEY_ENTER", "InputConstants.KEY_RETURN")
        replacement("InputConstants.KEY_LEFT_SHIFT", "InputConstants.KEY_LSHIFT")
        replacement("InputConstants.KEY_RIGHT_SHIFT", "InputConstants.KEY_RSHIFT")
        replacement("InputConstants.KEY_LEFT_CONTROL", "InputConstants.KEY_LCONTROL")
        replacement("InputConstants.KEY_RIGHT_CONTROL", "InputConstants.KEY_RCONTROL")
        replacement("org.lwjgl.glfw.GLFW.GLFW_CURSOR_NORMAL",
                "com.mojang.blaze3d.platform.InputConstants.CURSOR_NORMAL")
    }
}

val modMetadata = mapOf(
    "version" to project.version.toString(),
    "minecraftVersion" to mcVersion,
    "loaderVersion" to versioned("loader_version"),
    "javaVersion" to versioned("java_version")
)
tasks.named<ProcessResources>("processResources") {
    inputs.properties(modMetadata)
    filesMatching("fabric.mod.json") {
        expand(modMetadata)
    }
}

val notices = listOf("LICENSE", "LICENSE.GPL-3.0", "LICENSE.LGPL-2.1",
    "THIRD-PARTY-NOTICES.md", "tools/ICON-LICENSES.md")
tasks.withType<Jar>().configureEach {
    from(rootProject.projectDir) { include(notices) }
}

// Check the distributable itself, including version-specific resource expansion.
val checkModJar by tasks.registering {
    group = "verification"
    val archive = tasks.named<Jar>("jar").flatMap { it.archiveFile }
    inputs.file(archive)
    doLast {
        ZipFile(archive.get().asFile).use { zip ->
            for (path in notices + "assets/skypocket/font/OFL.txt") {
                check((zip.getEntry(path)?.size ?: 0L) > 0) { "Missing or empty: $path" }
            }
            val metadata = zip.getInputStream(zip.getEntry("fabric.mod.json")).use {
                JsonSlurper().parse(it) as Map<*, *>
            }
            val deps = metadata["depends"] as Map<*, *>
            check(metadata["version"] == modMetadata["version"])
            check(metadata["license"] == "LGPL-3.0-or-later")
            check(deps["minecraft"] == mcVersion) { "Expected Minecraft $mcVersion, got ${deps["minecraft"]}" }
            check(deps["fabricloader"] == ">=${modMetadata["loaderVersion"]}")
            check(deps["java"] == ">=${modMetadata["javaVersion"]}")
        }
    }
}
tasks.named("check") { dependsOn(checkModJar) }

// Sources are generated. The hand-edited tree lives in versions/<mainProject>/src with //#if
// directives; resolveSources writes the resolved copy for this version into build/preprocessed, and
// the source set points there. That way one file can carry both branches without the unused one
// breaking the compile.
val mainProjectName: String = rootProject.file("versions/mainProject").readText().trim()
val preprocessedDir = layout.buildDirectory.dir("preprocessed").get().asFile

// Generated at configuration time: a task here would need every consumer (javac, Bloom, jars,
// resources) to declare a dependency on it, and missing one is a hard failure in Gradle 9. The tree is
// small, so resolving it eagerly is cheaper than that bookkeeping.
run {
    if (preprocessedDir.exists()) {
        preprocessedDir.deleteRecursively()
    }
    rootProject.file("versions/$mainProjectName/src").copyRecursively(preprocessedDir, overwrite = true)
    val target = versionCode(mcVersion)
    preprocessedDir.walkTopDown()
        .filter { it.isFile && it.extension in setOf("java", "kt", "json", "mcmeta", "fsh", "vsh") }
        .forEach { file ->
            val text = file.readText()
            if (text.contains("//#if")) {
                file.writeText(resolveDirectives(text, target))
            }
        }
}
configure<org.gradle.api.tasks.SourceSetContainer> {
    named("main") {
        java.setSrcDirs(listOf(File(preprocessedDir, "main/java")))
        resources.setSrcDirs(listOf(File(preprocessedDir, "main/resources")))
    }
    named("test") {
        // Only the tests. The kernel's own classes are NOT compiled here: they live in
        // preprocessed/main/java, and `testImplementation` inherits `main`, so they are already on
        // the test classpath and compile as part of the main source set.
        //
        // There used to be a `java.include(uiKernelSources.map { ... })` line here, with a comment
        // promising that a kernel class growing a Minecraft import would fail this build. It could
        // never do that: the patterns pointed at files that are not in this source set at all, so
        // the include matched nothing, and even a matching include could not have helped - the
        // Minecraft types are on the compile classpath regardless (see ADR-0007, which records the
        // probe that proved it). The real guard is tools/check-kernel-purity.ps1, which reads the
        // compiled bytecode. Removed here so the next reader is not told about a check that does
        // not exist.
        java.setSrcDirs(listOf(File(preprocessedDir, "test/java")))
        // Compile every test under src/test/java. A package allow-list silently skipped tests added
        // under any package it did not name (config/feature/hud/net/util...), which made a green
        // build indistinguishable from tests that never ran.
        resources.setSrcDirs(listOf(File(preprocessedDir, "test/resources")))
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    testLogging {
        events("passed", "skipped", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

configure<JavaPluginExtension> {
    withSourcesJar()
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(versioned("java_version", "25").toInt()))
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}

/**
 * Fails the build when the documentation no longer matches the tree.
 *
 * The specific failure worth guarding: documentation that was accurate when written and quietly
 * wrong later. Three cases so far - a class comment claiming a layout feature did not exist after
 * it did, the package list missing a package that had been added, and the notes saying there was no
 * test screen after one had been written.
 *
 * The check also enforces the kernel's dependency direction: imports of any upper layer from `ui/`.
 * That overlaps with check-kernel-purity.ps1, which looks at the compiled bytecode - on purpose.
 * The source scan catches a violation in any file, including one that is never compiled into a given
 * version; the bytecode scan catches what the source scan cannot see, such as a fully-qualified
 * reference written inline. ADR-0007 is about exactly this: a guard that is only claimed to work is
 * not a guard, so both are verified independently.
 */
tasks.register<Exec>("checkKernelPurity") {
    group = "verification"
    description = "Fails if ui/ reaches for a live game object instead of using a UiPlatform service."
    val script = rootProject.file("tools/check-kernel-purity.ps1")
    onlyIf { script.exists() }
    // Runs against compiled classes, so it has to follow compilation.
    mustRunAfter(tasks.named("classes"))
    commandLine(guardShell + script.absolutePath)
    isIgnoreExitValue = false
}

tasks.register<Exec>("checkDocs") {
    group = "verification"
    description = "Verifies docs/ still matches the package layout and dependency direction."
    val script = rootProject.file("tools/check-docs.ps1")
    onlyIf { script.exists() }
    commandLine(guardShell + script.absolutePath)
    isIgnoreExitValue = false
}

tasks.register<Exec>("checkIconAtlas") {
    group = "verification"
    description = "Fails if the icon atlas PNGs do not match the dimensions AtlasSize.java assumes."
    val script = rootProject.file("tools/check-icon-atlas.ps1")
    onlyIf { script.exists() }
    commandLine(guardShell + script.absolutePath)
    isIgnoreExitValue = false
}

tasks.register<Exec>("checkPackageDeps") {
    group = "verification"
    description = "Fails if a top-level package dependency leaves the documented matrix."
    val script = rootProject.file("tools/check-package-deps.ps1")
    onlyIf { script.exists() }
    commandLine(guardShell + script.absolutePath)
    isIgnoreExitValue = false
}

tasks.named("check") { dependsOn("checkDocs", "checkKernelPurity", "checkIconAtlas", "checkPackageDeps") }

/**
 * Generates `mixin-targets.txt`: the list of `require = 0` injection targets this build actually
 * contains, read out of the same source tree that gets compiled.
 *
 * <h2>Why this is generated instead of hand-written or self-registered</h2>
 *
 * <p>The startup probe started as a hand-written table of fourteen `(class, method)` pairs and was
 * wrong in both directions - it named methods that no longer existed on a given version (the source
 * uses `//#if` to inject a different method per version) and it missed most of the forty-odd
 * handlers. So the obvious next step was to have each mixin register itself from a static block.
 *
 * <p><b>That cannot work, and the live log proved it.</b> Mixin owns the annotated package: the
 * classes in it are transformed and never class-initialised by the JVM, so `static {}` inside a
 * mixin runs only if something explicitly loads it. The probe printed "no mixin targets registered"
 * on both 26.2 and 26.3 - inside the game, nothing had ever run the blocks.
 *
 * <p>Generating from source is the version-safe way to know the truth: this runs on the preprocessed
 * and Bloom-rewritten tree, so a target that `//#if` or a `replacement(...)` changed is recorded in
 * its post-rewrite spelling. The runtime probe then only has to read a text file and reflect.
 *
 * <h2>Format</h2>
 *
 * <p>One target per line, tab separated: {@code declaringClass \t methodName \t feature}. Feature
 * text is free-form and may contain anything but a tab.
 */
val generateMixinTargetManifest by tasks.registering {
    group = "build"
    description = "Records every require = 0 mixin target so the startup probe can verify them."

    // Bloom rewrites the preprocessed tree into build/bloom. Both are build outputs, and which one
    // is current depends on whether bloomReplaceJava has run yet - so the clean generated tree
    // cannot be depended on. The authoritative input is the hand-written source plus the two
    // rewrite stages, and the simplest honest approximation available to a plain task is the bloom
    // copy when it exists, falling back to the preprocessed one.
    //
    // `bloomReplaceJava` is wired as a dependency instead, so this always runs after the rewrites.
    dependsOn(tasks.named("bloomReplaceJava"))

    val targetRoots = listOf(
        layout.buildDirectory.dir("bloom/main/java/dev/skypocket/mixin"),
        layout.buildDirectory.dir("preprocessed/main/java/dev/skypocket/mixin"),
    )
    inputs.files(targetRoots.map { fileTree(it) { include("**/*.java") } })
        .withPropertyName("mixinSources")
    outputs.dir(layout.buildDirectory.dir("generated/mixinTargets"))
    // `@Inject(...)` contains nested parentheses (`at = @At("HEAD")`), so a balanced-bracket regex is
    // the wrong tool. Splitting on the annotation boundary and taking everything up to the next
    // annotation or member works because these annotations are always a single logical line:
    // Kotlin indices stay simple and the scan cannot silently truncate at the first inner `)`.
    val injectBlock = Regex("""@Inject\s*\(""")
    val requireZero = Regex("""require\s*=\s*0""")
    val methodAttr = Regex("""method\s*=\s*((?:"[^"]*"\s*\+?\s*)+)""")
    val stringLiteral = Regex(""""([^"]*)"""")
    val mixinAttr = Regex("""@Mixin\s*\(\s*([\w.]+)\s*\.class""")
    // `@Mixin(Camera.class)` names the class by its simple name; the probe needs the binary name.
    val importAttr = Regex("""^\s*import\s+([\w.]+);""", RegexOption.MULTILINE)

    /**
     * The text of one annotation starting at [from] (the index just past `@Inject(`), ending at the
     * matching close paren. Counts nesting.
     */
    fun annotationBody(code: String, from: Int): String {
        var depth = 1
        var i = from
        while (i < code.length && depth > 0) {
            when (code[i]) {
                '(' -> depth++
                ')' -> depth--
            }
            i++
        }
        return code.substring(from, maxOf(from, i - 1))
    }

    doLast {
        val root = targetRoots.map { it.get().asFile }.firstOrNull { it.isDirectory }
            ?: throw GradleException("no mixin sources found; looked in $targetRoots")
        val outFile = layout.buildDirectory.get().asFile
            .resolve("generated/mixinTargets/skypocket/mixin-targets.txt")
        outFile.parentFile.mkdirs()

        val lines = mutableListOf<String>()
        var mixins = 0
        var injections = 0

        root.listFiles { f -> f.extension == "java" }?.sortedBy { it.name }?.forEach { file ->
            val text = file.readText()
            // Strip block and line comments so a commented-out @Inject is not recorded. The feature
            // text is read from the static block's track(...) call by simple name matching below.
            val code = text
                .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), "")
                .replace(Regex("""//[^\n]*"""), "")

            val mixinSimple = mixinAttr.find(code)?.groupValues?.get(1) ?: return@forEach
            mixins++

            // Resolve to a binary name through the imports: `@Mixin(Camera.class)` alone gives the
            // simple name, and `Class.forName("Camera")` fails, which would report every target as
            // missing - the exact failure this generator exists to avoid. A same-package or
            // fully-qualified form needs no resolution and is left as-is.
            val importing = importAttr.findAll(code)
                .map { it.groupValues[1] }
                .firstOrNull { it.substringAfterLast('.') == mixinSimple }
            val mixinName = importing ?: mixinSimple

            // What a reader needs to know when this target goes missing. Read from a dedicated line
            // in the class Javadoc rather than the first sentence: prose Javadoc contains {@code},
            // {@link} and markdown emphasis, all of which would leak into the log line.
            //
            //   * <p>Probe: 原版 HUD 替换
            val doc = Regex("""<p>Probe:\s*([^\n<*]+)""").find(text)
                ?.groupValues?.get(1)?.trim() ?: file.nameWithoutExtension
            val feature = doc.replace("\t", " ")

            injectBlock.findAll(code).forEach { m ->
                val body = annotationBody(code, m.range.last + 1)
                // `require` omitted means "use injectors.defaultRequire", which skypocket.mixins.json
                // sets to 1; such injections fail loudly on their own and are not recorded here.
                if (!requireZero.containsMatchIn(body)) {
                    return@forEach
                }
                val attr = methodAttr.find(body) ?: return@forEach
                // "name" or "name(Ldesc;)R", possibly concatenated over several literals.
                val spec = stringLiteral.findAll(attr.groupValues[1])
                    .joinToString("") { it.groupValues[1] }
                val name = spec.substringBefore('(').substringAfterLast(';')
                if (name.isNotEmpty()) {
                    lines += listOf(mixinName, name, feature).joinToString("\t")
                    injections++
                }
            }
        }

        outFile.writeText(lines.sorted().joinToString("\n", postfix = "\n"))
        logger.lifecycle("mixin targets: $injections require = 0 target(s) from $mixins mixin(s) -> $outFile")
    }
}

// The manifest is a resource, so it has to exist before processResources packs it.
tasks.named<ProcessResources>("processResources") {
    dependsOn(generateMixinTargetManifest)
    from(layout.buildDirectory.dir("generated/mixinTargets"))
}

tasks.register("printSources") {
    doLast {
        val ss = project.extensions.getByType<org.gradle.api.tasks.SourceSetContainer>().getByName("main")
        println("SOURCESET java=" + ss.java.srcDirs)
        println("SOURCESET resources=" + ss.resources.srcDirs)
        ss.java.srcDirs.forEach { d -> println("  $d exists=${d.exists()}") }
        println("PROJECTDIR=" + project.projectDir)
    }
}
