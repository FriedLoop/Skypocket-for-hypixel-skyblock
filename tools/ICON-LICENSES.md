# Third-party icon licences

Three sources. Lucide supplies the GUI's icon set; Primer Octicons and Simple Icons supply the two
brand marks Lucide no longer carries.

## Lucide

The ClickGUI's icon set is drawn from [Lucide](https://lucide.dev), used under the ISC licence.

- **Version:** 1.85.0 (`lucide-static`)
- **Files:** `tools/lucide-svg/*.svg` — unmodified copies, fetched by `tools/fetch-lucide.mjs`
- **Used for:** the footer buttons, the top bar back/forward and search icons, the sidebar
  category icons, the scrollbar end indicators, and the module-card icons
- **Modification:** the renderer (`tools/render-icons.mjs`) recolours the stroke from
  `currentColor` to white so it can be tinted at draw time. The stroke width is left at Lucide's
  own 2, and the shapes are untouched. The recolouring is applied at render time; the SVG files in
  this repository are the originals.

Each downloaded SVG carries its own licence comment,
`<!-- @license lucide-static v1.85.0 - ISC -->`, at the top of the file.

### The licence text

```
ISC License

Copyright (c) 2026 Lucide Icons and Contributors

Permission to use, copy, modify, and/or distribute this software for any
purpose with or without fee is hereby granted, provided that the above
copyright notice and this permission notice appear in all copies.

THE SOFTWARE IS PROVIDED "AS IS" AND THE AUTHOR DISCLAIMS ALL WARRANTIES
WITH REGARD TO THIS SOFTWARE INCLUDING ALL IMPLIED WARRANTIES OF
MERCHANTABILITY AND FITNESS. IN NO EVENT SHALL THE AUTHOR BE LIABLE FOR
ANY SPECIAL, DIRECT, INDIRECT, OR CONSEQUENTIAL DAMAGES OR ANY DAMAGES
WHATSOEVER RESULTING FROM LOSS OF USE, DATA OR PROFITS, WHETHER IN AN
ACTION OF CONTRACT, NEGLIGENCE OR OTHER TORTIOUS ACTION, ARISING OUT OF
OR IN CONNECTION WITH THE USE OR PERFORMANCE OF THIS SOFTWARE.
```

### A note on the derived files

A subset of Lucide's icons are themselves derived from [Feather](https://feathericons.com) and are
MIT licensed rather than ISC. Lucide's licence page lists them individually. Of the icons used here,
the following appear in that subset and are therefore MIT (Copyright (c) 2013-present Cole Bemis):

`move`, `monitor`, `clock`, `crosshair`, `at-sign`, `chevrons-down`, `arrow-down`, `x`, `layout-grid`,
`chevron-left`, `chevron-right`, `chevron-up`, `chevron-down`, `search`

The Utilities sidebar glyph uses tool-case from the same pinned Lucide release. The Visibility row reuses eye.

The remainder are original Lucide work under ISC. The module glyphs added for cards that had none -
`sprout`, `tags`, `paw-print`, `person-running` and `file-box` - are all original Lucide.

`tools/lucide-svg/triangle.svg` is the Lucide `triangle` glyph used by the boss radar HUD
(`tools/render-radar.mjs`), which rasterises it into `radar_triangle.png` and recolours the stroke
white for runtime tinting. It is fetched from the same pinned Lucide release but is not part of
`tools/render-icons.mjs`; `fetch-lucide.mjs` therefore reports it as unused (it is intentionally
kept).

`tools/lucide-svg/hand.svg` is present but no longer referenced by the renderer; it was the
`hand_item` card's glyph before that module became `file-box`. It is kept rather than deleted, and
`fetch-lucide.mjs` reports it as unused, because it is still a legitimate Lucide file and removing
it would make this document describe a tree that no longer matches.

The MIT text, which applies to the twelve icons listed above:

```
The MIT License (MIT)

Copyright (c) 2013-present Cole Bemis

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## Entity-Icons

The boss radar HUD samples the 16×16 mob sprite sheet from
[Simplexity-Development/Entity-Icons](https://github.com/Simplexity-Development/Entity-Icons).

- **Revision:** `37fa10f1ed7b106dd52800fcb434d97b0d9745e3`
- **Files:** `tools/entity-icons/16x16_sheet.png` and `16x16_sprites.json`; the sheet is copied to
  `assets/skypocket/textures/gui/sprites/radar/entity_icons_16.png` by `tools/render-radar.mjs`
- **Used for:** the mob head icons in the Enderman Slayer Helper boss radar (currently
  `minecraft:enderman`; sampled by UV cell)
- **Licence:** CC0 1.0 Universal (public domain dedication), upstream
  [`LICENSE`](https://github.com/Simplexity-Development/Entity-Icons/blob/37fa10f1ed7b106dd52800fcb434d97b0d9745e3/LICENSE)
- **Modification:** none to the image; runtime slices one 16×16 cell with nearest-neighbour
  sampling and integer destination sizing

## Primer Octicons

The footer's GitHub button uses GitHub's own mark, from [Primer
Octicons](https://primer.style/octicons/), under the MIT licence.

- **Version:** 19.8.0 (`@primer/octicons`)
- **Files:** `tools/octicons-svg/mark-github-16.svg` — an unmodified copy, fetched by
  `tools/fetch-octicons.mjs`
- **Used for:** the footer's GitHub link
- **Why not Lucide:** Lucide removed its brand logos, so there is no `github` icon there to use. The
  mark is GitHub's own artwork, which is the point — it is the logo a player recognises.
- **Modification:** none to the file. The renderer bakes a white `fill` on the root element so the
  atlas can be tinted at draw time; Octicons draws with a filled path rather than Lucide's stroked
  `currentColor`, which is why that step differs from the Lucide icons.

```
MIT License

Copyright (c) GitHub, Inc.

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## Simple Icons

The footer's Modrinth and CurseForge buttons use their respective marks from [Simple Icons](https://simpleicons.org),
whose SVGs are released under CC0 1.0.

- **Version:** 13.0.0 (`simple-icons`)
- **Files:** `tools/simple-icons-svg/modrinth.svg` and `tools/simple-icons-svg/curseforge.svg` — unmodified copies fetched by
  `tools/fetch-simple-icons.mjs`
- **Used for:** the footer's Modrinth and CurseForge links
- **Why not the official brand pack:** Modrinth publishes no standalone SVG bundle. The obvious
  paths (`modrinth.com/favicon.svg`, `cdn.modrinth.com/branding/*`) return 404, and the community
  art repositories are unmaintained. Simple Icons carries the mark on a 24-unit grid, the same grid
  Lucide uses, so it reaches the 24px display size without scaling.
- **Modification:** none to the file. The renderer bakes a white `fill` on the root element so the
  atlas can be tinted at draw time, the same step the Octicons mark needs and for the same reason:
  Simple Icons draws with a filled path rather than a stroked `currentColor`.

The [CurseForge SVG](https://unpkg.com/simple-icons@13.0.0/icons/curseforge.svg) identifies the link to SkyPocket on CurseForge. The CurseForge mark belongs to its owner.

**Trademark.** CC0 covers the SVG files, not the marks they depict. The Modrinth logo is a
trademark of Modrinth; this mod uses it to link to its own Modrinth listing, which is the use the
mark exists for. The same applies to the GitHub mark above.

## What is not third-party

The module atlas also includes SkyPocket artwork from `tools/custom-svg/`, including the
sunrise and rain cloud drawn for Time Changer and Weather Changer.
