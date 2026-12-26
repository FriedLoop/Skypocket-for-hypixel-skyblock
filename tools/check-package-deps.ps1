#!/usr/bin/env pwsh
# Verifies top-level dependencies, the HUD editor boundary and SkyBlock subpackages.
#
# A line in tools/package-deps.baseline exempts an existing violation by its
# "from -> to" key. New violations fail the build; remove baseline entries as
# they are fixed.

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$mainProject = (Get-Content (Join-Path $root 'versions/mainProject') -Raw).Trim()
$srcRoot = Join-Path $root "versions/$mainProject/src/main/java/dev/skypocket"
$problems = New-Object System.Collections.ArrayList

$allowed = @{
    'util'      = @()
    'update'    = @()
    'config'    = @('util')
    'ui'        = @()
    'render'    = @('config', 'util', 'skyblock', 'net', 'i18n')
    'skyblock'  = @('config', 'util', 'chat', 'sound', 'net', 'i18n', 'skyblock')
    'chat'      = @('config', 'util', 'skyblock', 'sound', 'net', 'i18n', 'chat')
    'sound'     = @('config', 'util', 'skyblock', 'chat', 'net', 'i18n', 'sound')
    'tooltip'   = @('config', 'util', 'skyblock', 'chat', 'sound', 'net', 'i18n', 'tooltip')
    'net'       = @('config', 'util', 'skyblock', 'chat', 'sound', 'net', 'i18n')
    'i18n'      = @('config', 'util', 'skyblock', 'chat', 'sound', 'net', 'i18n')
    'feature'   = @('gui', 'ui', 'render', 'config', 'skyblock', 'net', 'chat', 'sound',
                    'i18n', 'tooltip', 'util', 'hud', 'crosshair')
    'hud'       = @('ui', 'render', 'config', 'skyblock', 'net', 'chat', 'sound',
                    'i18n', 'tooltip', 'util', 'hud')
    'crosshair' = @('config', 'util')
    'gui'       = @('ui', 'render', 'config', 'i18n', 'util', 'crosshair', 'gui', 'update')
}

# Mining can read shared SkyBlock data and helpers. The common Action Bar pipeline
# is the only caller inside the SkyBlock package that needs a mining tracker.
$sharedTypes = @{
    'mining'  = @('ParseWatchdog', 'SkillLevelTracker', 'SkyBlockItem', 'TabListText')
    'fishing' = @()
    'slayer'  = @()
}
$miningBridges = @{
    'skyblock/ActionBarInput.java'      = 'DrillFuelTracker'
    'skyblock/ActionBarFieldHider.java' = 'DrillFuelTracker'
}

$baseline = @{}
$baselinePath = Join-Path $PSScriptRoot 'package-deps.baseline'
if (Test-Path -LiteralPath $baselinePath) {
    foreach ($line in (Get-Content -LiteralPath $baselinePath)) {
        $key = $line.Trim()
        if ($key -and -not $key.StartsWith('#')) {
            $baseline[$key] = $true
        }
    }
}

$files = Get-ChildItem -LiteralPath $srcRoot -Recurse -File -Filter *.java
foreach ($file in $files) {
    $rel = $file.FullName.Substring($srcRoot.Length + 1) -replace '\\', '/'
    if ($rel -notmatch '/') { continue }
    $from = ($rel -split '/')[0]
    if ($from -eq 'mixin' -or -not $allowed.ContainsKey($from)) { continue }

    $text = [IO.File]::ReadAllText($file.FullName, [Text.Encoding]::UTF8)
    if ($from -eq 'skyblock') {
        $sourcePackage = ($rel -split '/')[1]
        $skyblockReferences = [regex]::Matches($text, 'dev\.skypocket\.skyblock\.(?:\*|[A-Za-z][A-Za-z0-9_]*)(?:\.[A-Za-z][A-Za-z0-9_]*)?') |
            ForEach-Object { $_.Value } | Sort-Object -Unique
        foreach ($reference in $skyblockReferences) {
            $target = $reference.Substring('dev.skypocket.skyblock.'.Length) -split '\.'
            if ($sharedTypes.ContainsKey($sourcePackage)) {
                if ($target[0] -eq $sourcePackage -or $sharedTypes[$sourcePackage] -contains $target[0]) { continue }
                [void]$problems.Add("$rel references $reference ($sourcePackage may only use its own package and approved shared SkyBlock helpers)")
            } elseif ($sharedTypes.ContainsKey($target[0])) {
                if ($target[0] -eq 'mining' -and $miningBridges.ContainsKey($rel) -and
                        $target[1] -eq $miningBridges[$rel]) { continue }
                [void]$problems.Add("$rel references $reference (shared SkyBlock code may not depend on gameplay packages)")
            }
        }
    }
    $targets = @{}
    foreach ($m in [regex]::Matches($text, 'dev\.skypocket\.([a-z][a-z0-9]*)\.')) {
        $targets[$m.Groups[1].Value] = $true
    }
    foreach ($to in $targets.Keys) {
        if ($to -eq $from) { continue }
        if ($from -eq 'hud' -and $to -eq 'gui' -and $rel.StartsWith('hud/editor/')) { continue }
        if ($from -eq 'ui' -and $to -eq 'render' -and $rel.StartsWith('ui/mc/')) { continue }
        if ($from -eq 'ui' -and $to -eq 'i18n' -and $rel -eq 'ui/mc/McUiPainter.java') { continue }
        if ($to -eq 'mixin') {
            $badMixin = $false
            foreach ($m in [regex]::Matches($text, 'dev\.skypocket\.mixin\.([A-Za-z0-9_]+)')) {
                if (-not $m.Groups[1].Value.EndsWith('Accessor')) { $badMixin = $true }
            }
            if (-not $badMixin) { continue }
        } elseif ($allowed[$from] -contains $to) {
            continue
        }
        $key = "$from -> $to"
        if ($baseline.ContainsKey($key)) { continue }
        [void]$problems.Add("$rel references $to (package $from may not depend on $to)")
    }
}

if ($problems.Count -eq 0) {
    Write-Host 'package deps OK - top-level and SkyBlock mining, fishing and slayer dependencies are consistent'
    exit 0
}
Write-Host "package dep violations: $($problems.Count)"
foreach ($p in $problems) { Write-Host "  - $p" }
exit 1
