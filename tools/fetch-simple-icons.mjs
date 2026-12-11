/**
 * Downloads the Simple Icons this icon set uses, into tools/simple-icons-svg/.
 *
 * Why a third fetch script
 * ------------------------
 * Modrinth publishes no standalone SVG brand pack - `modrinth.com/favicon.svg`,
 * `cdn.modrinth.com/branding/*` and the community art repositories either 404 or are unmaintained.
 * Simple Icons carries the mark in its standard 24-unit grid, which is the same grid Lucide uses,
 * so it needs no scaling to reach the 24px display size.
 *
 * One directory and one script per source keeps the licence boundary legible: `lucide-svg/` is
 * pinned Lucide (ISC/MIT), `octicons-svg/` is pinned Octicons (MIT), and this is Simple Icons (CC0).
 * See ICON-LICENSES.md.
 *
 * Licence
 * -------
 * The SVGs in Simple Icons are released under CC0 1.0. The *marks themselves* are trademarks of
 * their owners; using the Modrinth logo to link to Modrinth is the intended use, exactly as with
 * the GitHub mark next to it.
 *
 * Source
 * ------
 * https://unpkg.com/simple-icons@<version>/icons/<name>.svg
 *
 * Usage
 * -----
 *   node tools/fetch-simple-icons.mjs
 */

import { mkdirSync, writeFileSync, readFileSync, existsSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const OUT_DIR = join(here, 'simple-icons-svg');

/** Pinned. Bump this and re-run this script and render-icons.mjs to update the set. */
const SIMPLE_ICONS_VERSION = '13.0.0';

/**
 * The files to fetch, read out of render-icons.mjs's `source: 'simple-icons'` entries.
 *
 * Derived for the same reason the other two lists are: a hand-kept list drifts away from what the
 * renderer references, and the failure - a missing SVG at render time - names the icon rather than
 * the stale list.
 */
function iconNames() {
  const src = readFileSync(join(here, 'render-icons.mjs'), 'utf8');
  const names = new Set();
  for (const m of src.matchAll(/\{ name: '[^']+', file: '([^']+)', source: 'simple-icons' \}/g)) {
    names.add(m[1]);
  }
  if (names.size === 0) {
    throw new Error("no `source: 'simple-icons'` entries found in render-icons.mjs");
  }
  return [...names].sort();
}

async function main() {
  mkdirSync(OUT_DIR, { recursive: true });
  const names = iconNames();
  let failed = 0;
  let written = 0;

  for (const name of names) {
    const url = `https://unpkg.com/simple-icons@${SIMPLE_ICONS_VERSION}/icons/${name}.svg`;
    const dest = join(OUT_DIR, `${name}.svg`);

    // Simple Icons files carry no licence comment and no version, so the pinned version cannot be
    // read back out of them the way the Lucide files allow. Presence is the whole check; bumping
    // SIMPLE_ICONS_VERSION means deleting the directory to pick up the new release.
    if (existsSync(dest)) {
      console.log(`  ${name.padEnd(20)} up to date`);
      continue;
    }

    try {
      const res = await fetch(url, { signal: AbortSignal.timeout(30_000) });
      if (!res.ok) {
        throw new Error(`HTTP ${res.status}`);
      }
      const body = await res.text();
      if (!body.includes('<svg')) {
        throw new Error('response is not an SVG');
      }
      writeFileSync(dest, body, 'utf8');
      written++;
      console.log(`  ${name.padEnd(20)} ${body.length}B`);
    } catch (e) {
      failed++;
      console.error(`  ${name.padEnd(20)} FAILED: ${e.message}`);
      console.error(`             ${url}`);
    }
  }

  console.log(`\n${names.length} icons, ${written} written, ${failed} failed.`);
  if (failed) {
    throw new Error(`${failed} of ${names.length} icons could not be fetched.`);
  }
}

main().catch((e) => {
  console.error(e.message);
  process.exit(1);
});
