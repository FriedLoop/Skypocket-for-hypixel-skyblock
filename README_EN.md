<p align="center">
  <img src="versions/26.2-fabric/src/main/resources/assets/skypocket/icon.png" width="96" alt="SkyPocket">
</p>

# SkyPocket

[简体中文](README.md) · **English**

[![CurseForge](https://img.shields.io/badge/CurseForge-F16436?logo=curseforge&logoColor=white)](https://www.curseforge.com/minecraft/mc-mods/skypocket-for-hypixel-skyblock)

SkyPocket is a client-side Fabric mod for **Hypixel SkyBlock**. Track commissions and drill fuel while mining, see fishing hotspots on the water, and check a Slayer boss’s health and timer above its head.

Search for features in the settings panel, drag HUD elements into place, and customize the theme and colors. The interface supports English and Simplified Chinese.

Choose a theme under Settings → Appearance → Theme. The built-in Dark (default) and Light themes are read-only. To customize one, select it and click + in Settings → Debug → Theme Studio. Existing JSON files, including Dark.json and Light.json, remain under Custom.

Interface sounds are on by default at 50% volume. Under Settings → Sounds, you can adjust or disable opening, click and slider feedback. Existing interface sound preferences are preserved.

[Download on CurseForge](https://www.curseforge.com/minecraft/mc-mods/skypocket-for-hypixel-skyblock) · [GitHub Releases](https://github.com/FriedLoop/Skypocket-for-hypixel-skyblock/releases) · [Features](#features) · [Report an issue](https://github.com/FriedLoop/Skypocket-for-hypixel-skyblock/issues)

## Getting started

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) for Minecraft **26.2** or **26.3** and use **Java 25**.
2. Download [Fabric API](https://modrinth.com/mod/fabric-api) and get SkyPocket from [CurseForge](https://www.curseforge.com/minecraft/mc-mods/skypocket-for-hypixel-skyblock) or [GitHub Releases](https://github.com/FriedLoop/Skypocket-for-hypixel-skyblock/releases). Choose the files for your Minecraft version and place both JARs in your instance’s `mods` folder. For 26.3, choose the file starting with `skypocket-26.3-fabric-`. Skip files ending in `-sources.jar`.
3. In game, press **Right Shift** by default or type `/skypocket` to open settings. You can also open them through [Mod Menu](https://modrinth.com/mod/modmenu) if installed.

### Adjusting the HUD

Select **Edit HUD** on a module page to jump to its visible HUD element. If several are visible, choose one from the list. You can also open **HUD Positions** from the bottom of the panel. Drag an element to move it and use the scroll wheel to resize the selected element.

Each module groups controls, sizes, and colors by function on one page. Right-click a HUD element in the editor to see just its settings. **Reset to Defaults** restores eligible options for the whole module on the module page or just the selected element in the pop-up. Both keep the module’s on/off state and HUD positions. Changing or resetting the radar’s appearance affects all Slayer modules that share it.

## Features

### Mining

- Sort commissions and check remaining fuel while holding a drill.
- Track your mining ability cooldown. Enable **Pickaxe Ability** in SkyBlock’s `/widgets` menu to see the countdown.
- Use block outlines and sound cues to time your next block. Adjust the timing to suit your play style.

### Fishing

- Mark hotspots on the water and customize their appearance and display distance.
- Show a warning when a Legendary or Mythic sea creature spawns.
- Track the charge of Thunder in a Bottle, Storm in a Bottle or Hurricane in a Bottle.

### Slayer and combat

- Show boss health and timers on name tags, including remaining shield hits for Voidgloom Seraph.
- Track your T1–T5 Sven Packmaster on the shared boss radar. In T5 fights, mark the boss with an arrow and hide unpossessed summons.
- Track Yang Glyphs and Nukekubi heads on the Enderman Slayer radar. A separate HUD alert can warn you when your Voidgloom throws a beacon.
- Spider Slayer Helper outlines your T5 egg sacs. Track the boss and eggs independently on the shared radar. An uncertain group of four that may be yours initially uses your color. Groups spawned up to 15 ticks apart can pair even with gaps in entity IDs. After pairing, your chosen color marks the likely local group and its complement marks the other if ownership is uncertain. Identical boss positions can leave the colors arbitrary. Only confirmed local targets appear on radar.
- Use Blaze Slayer Helper to see which dagger and attunement to use. Follow the overhead arrow and radar to the vulnerable target, watch pillar timers and avoid highlighted fire pits.
- Enable Quazii laser prediction to see the beam’s estimated direction after latency compensation, even while Quazii is immune. You can keep the original beam visible for comparison.
- Merge damage numbers, highlight players and Ender Dragons, and disable camera shake when hit.

### HUD and items

- Display health and mana as classic icons or modern bars, and track skill progress.
- Review items gained or lost, highlight drops by rarity, and scroll through long tooltips.
- Resize held items and reposition their names.

### Visibility, chat and utilities

- Hide players near NPCs or the Hub spawn, grass, arrows and other players’ Jerry gifts.
- Customize your crosshair, block outlines, hitboxes and post-processing effects.
  - Draw on a 16×16 grid or choose from eight built-ins and your saved designs. Hover to preview, click to apply and right-click to duplicate, rename or delete. Undo a stroke, a clear or a preset switch.
  - Use Save as for a new design or confirm Save changes to update your own preset. Target tint settings apply across all designs.
- Use Time Changer and Weather Changer under Render to set the client clock and weather independently. The sky, moon phase, rain sounds and splashes follow your settings. Server time and weather stay unchanged.
- Merge repeated chat messages and customize the text and sound of mention alerts.
- Toggle sprint and display FPS, TPS, ping, a clock and the world day count.

## License

Copyright (C) 2026 bitveil

SkyPocket is licensed under the GNU LGPL v3 or later. See [LICENSE](LICENSE), [LICENSE.GPL-3.0](LICENSE.GPL-3.0) and [third-party notices](THIRD-PARTY-NOTICES.md).
