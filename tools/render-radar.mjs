/**
 * Builds the HUD boss-radar sprites from their source artwork.
 *
 * Outputs (under versions/26.2-fabric/src/main/resources/assets/skypocket/textures/gui/sprites/radar):
 *   radar_triangle.png     Lucide `triangle` (ISC), recoloured to white so it can be tinted per draw.
 *   entity_icons_16.png    Copy of the pinned Entity-Icons 16x16 sheet (CC0), sampled by UV.
 *
 * Sources live under tools/lucide-svg/triangle.svg and tools/entity-icons/16x16_sheet.png.
 * Usage: node tools/render-radar.mjs (from the repo root, or from tools/ with `node render-radar.mjs`).
 */

import { Resvg } from '@resvg/resvg-js';
import { copyFileSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const outDir = join(here, '..', 'versions', '26.2-fabric', 'src', 'main', 'resources',
  'assets', 'skypocket', 'textures', 'gui', 'sprites', 'radar');
mkdirSync(outDir, { recursive: true });

function renderSvg(svg, width, height) {
  return new Resvg(svg, {
    fitTo: { mode: 'width', value: width },
    background: 'rgba(0,0,0,0)',
  }).render().asPng();
}

const triangleSvg = readFileSync(join(here, 'lucide-svg', 'triangle.svg'), 'utf8')
  .replace('stroke="currentColor"', 'stroke="#FFFFFF"');
writeFileSync(join(outDir, 'radar_triangle.png'), renderSvg(triangleSvg, 96, 96));

copyFileSync(join(here, 'entity-icons', '16x16_sheet.png'),
  join(outDir, 'entity_icons_16.png'));

console.log('wrote radar sprites to', outDir);
