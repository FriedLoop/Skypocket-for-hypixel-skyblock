#!/usr/bin/env pwsh
# Enforces that the UI kernel does not reference Minecraft.
#
# Reading the bytecode rather than relying on a compile failure: Minecraft is on the compile
# classpath, so a `ui` class that imports net.minecraft compiles perfectly well. The previous guard
# was a source-set include list, which looked like a guard but proved nothing - a deliberate probe
# that added `net.minecraft.client.Minecraft` to ui/Size.java compiled and passed the whole test
# suite.
#
# Not every reference is a violation. Some types have to cross the boundary:
#
#   GuiGraphicsExtractor  the draw entry point. UiPainter, RenderCache and UiPage all take it
#                         because painting has to start somewhere real.
#   input events          MC fires the events; the kernel's adapter for them (InputKeys) is where
#                         the platform types are translated. That is its whole job.
#   Minecraft             reaching into the game for a service - window scale, clipboard. This is
#                         the one that belongs behind an interface, because it is avoidable.
#
# So the check allows the first two categories and fails on anything that reaches for a service.
#
# Second job: report kernel classes that have grown a Minecraft dependency *at all*. That is not a
# violation of the rule above - the boundary types are allowed - but every `ui` class that needs
# net.minecraft stops being unit-testable, and the point of the layering is that most of them do not
# need it. The list of testable classes used to live in build.gradle.kts as `uiKernelSources`, where
# it was consumed by an include that matched nothing; it is checked here instead, where it can
# actually fail.
#
#   ./tools/check-kernel-purity.ps1

# Kernel classes with no Minecraft dependency, and therefore coverable by plain JUnit.
# Adding a class here is a statement that it can be tested without a game launch; if it later grows
# a net.minecraft reference, this check reports it.
$testableKernel = @(
    'ui/Box', 'ui/Dimension', 'ui/Insets', 'ui/LayoutEngine', 'ui/Painted', 'ui/Rect',
    'ui/ScrollView', 'ui/Size', 'ui/Style', 'ui/Text', 'ui/TextMeasurer', 'ui/TextWeight',
    'ui/UiElement', 'ui/UiPainter',
    'ui/input/InputRouter', 'ui/input/KeyEvent', 'ui/input/Keys', 'ui/input/Modifiers',
    'ui/input/PointerEvent', 'ui/input/PreeditEvent', 'ui/input/TextInputEvent', 'ui/input/WheelEvent',
    'ui/widget/Scrollbar', 'ui/widget/WidgetPalette', 'ui/widget/Control', 'ui/widget/ColorField',
    'ui/widget/Dropdown',
    'ui/Clipboard', 'ui/GuiScale', 'ui/UiPlatform'
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$problems = New-Object System.Collections.ArrayList

# Check every version that has compiled classes, not one hard-coded path. The script used to read
# only versions/26.2-fabric, and because build.gradle.kts runs it for both subprojects that meant
# 26.3 was never checked at all - a violation in a 26.3-only branch (inside //#if MC>=260300) would
# have passed silently while the same code failed on 26.2.
$versionRoots = @(
    Get-ChildItem (Join-Path $root 'versions') -Directory |
        Where-Object {
            $candidate = Join-Path $_.FullName 'build/classes/java/main/dev/skypocket'
            Test-Path $candidate
        } |
        ForEach-Object { [pscustomobject]@{ Name = $_.Name; Classes = (Join-Path $_.FullName 'build/classes/java/main/dev/skypocket') } }
)

if ($versionRoots.Count -eq 0) {
    Write-Host 'kernel purity: no compiled classes, run a build first'
    exit 0
}

# Types that legitimately cross the boundary, with the reason.
$allowedTypes = @(
    'net/minecraft/client/gui/GuiGraphicsExtractor',   # draw entry point
    'net/minecraft/client/input/KeyEvent',             # platform input, adapted by InputKeys
    'net/minecraft/client/input/CharacterEvent',
    'net/minecraft/client/input/PreeditEvent',
    'net/minecraft/client/input/MouseButtonEvent'
)

# Reaching for a live game object is always avoidable - it means a service hid inside a widget.
$forbiddenPatterns = @(
    'net/minecraft/client/Minecraft'
)

function Get-PlatformReferences {
    param([System.IO.FileInfo] $File)
    $text = [Text.Encoding]::ASCII.GetString([IO.File]::ReadAllBytes($File.FullName))
    $refs = @()
    foreach ($m in [regex]::Matches($text, 'net/minecraft/[\w/$]+')) {
        $name = $m.Value
        if ($allowedTypes -contains $name) { continue }
        # Nested and inner classes resolve to the outer name plus $.
        $outer = ($name -split '\$')[0]
        if ($allowedTypes -contains $outer) { continue }
        if ($refs -notcontains $name) { $refs += $name }
    }
    return $refs
}

# --- kernel classes: everything in ui/ except ui/mc, for every version --------------------
foreach ($version in $versionRoots) {
    $uiDir = Join-Path $version.Classes 'ui'
    if (-not (Test-Path $uiDir)) { continue }
    Get-ChildItem $uiDir -Recurse -Filter *.class | ForEach-Object {
        $rel = $_.FullName.Substring($version.Classes.Length + 1) -replace '\\', '/'
        if ($rel -like 'ui/mc/*') { return }
        $refs = Get-PlatformReferences $_
        if ($refs.Count -gt 0) {
            [void]$problems.Add("$($version.Name)/$rel references $($refs -join ', ') - use a UiPlatform service instead")
        }
    }
}

# --- classes that are supposed to stay Minecraft-free -------------------------------------
# Checked on 26.2 only: the source is shared, so a class that reaches net.minecraft does so on both
# versions; scanning twice would just duplicate every message.
$primary = $versionRoots | Where-Object { $_.Name -eq '26.2-fabric' } | Select-Object -First 1
if ($null -eq $primary) { $primary = $versionRoots[0] }

foreach ($relPath in $testableKernel) {
    $classFile = Join-Path $primary.Classes ($relPath + '.class')
    if (-not (Test-Path $classFile)) {
        [void]$problems.Add("$relPath is listed as a testable kernel class but no compiled class was found - update the list or restore the class")
        continue
    }
    $text = [Text.Encoding]::ASCII.GetString([IO.File]::ReadAllBytes($classFile))
    $m = [regex]::Match($text, 'net/minecraft/[\w/$]+')
    if ($m.Success) {
        [void]$problems.Add("$relPath is listed as testable but references $($m.Value) - it is no longer unit-testable, move it out of the kernel or take it off the list")
    }
}

if ($problems.Count -eq 0) {
    Write-Host 'kernel purity OK - ui/ reaches the platform only through its declared boundary types'
    exit 0
}
Write-Host "kernel purity: $($problems.Count) violation(s)"
foreach ($p in $problems) { Write-Host "  - $p" }
exit 1

