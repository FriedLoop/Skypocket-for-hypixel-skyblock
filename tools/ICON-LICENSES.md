# Third-party icon licences

Two sources. Lucide supplies the GUI's icon set; Primer Octicons supplies the one brand mark Lucide
no longer carries.

## Lucide

The ClickGUI's icon set is drawn from [Lucide](https://lucide.dev), used under the ISC licence.

- **Version:** 1.85.0 (`lucide-static`)
- **Files:** `tools/lucide-svg/*.svg` — unmodified copies, fetched by `tools/fetch-lucide.mjs`
- **Used for:** the footer buttons, the sidebar category icons, and the module-card icons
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

`move`, `monitor`, `clock`, `crosshair`, `at-sign`, `chevrons-down`, `arrow-down`

The remainder are original Lucide work under ISC. The module glyphs added for cards that had none -
`sprout`, `tags`, `paw-print`, `person-running` and `file-box` - are all original Lucide.

`tools/lucide-svg/hand.svg` is present but no longer referenced by the renderer; it was the
`hand_item` card's glyph before that module became `file-box`. It is kept rather than deleted, and
`fetch-lucide.mjs` reports it as unused, because it is still a legitimate Lucide file and removing
it would make this document describe a tree that no longer matches.

The MIT text, which applies to the seven icons listed above:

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

## What is not third-party

Everything else in `assets/skypocket/textures/gui/sprites/ui/` is a raster of the SVGs above — there
is no hand-drawn artwork in it.
