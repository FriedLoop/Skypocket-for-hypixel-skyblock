/**
 * Downloads the Primer Octicons this icon set uses, into tools/octicons-svg/.
 *
 * Why a second fetch script
 * -------------------------
 * Lucide dropped brand logos, so `github` is not among its 2490 icons - the GitHub mark has to come
 * from somewhere else. Primer Octicons is GitHub's own set, MIT licensed, and the mark is the one a
 * player already recognises as "this opens GitHub". Keeping it in its own directory and its own
 * script keeps the provenance visible: `lucide-svg/` is one pinned Lucide release, and this is a
 * different project under a different licence (see ICON-LICENSES.md).
 *
 * Why `mark-github-16` and not a 24px variant
 * -------------------------------------------
 * Octicons ships a 16-unit grid; the renderer scales by width, so the 16px source reaches the 24px
 * display size without loss. There is no 24px mark-github in this release - `logo-github-16` is the
 * wordmark, which is unreadable at 24px.
 *
 * The mark is a filled path with no stroke, unlike every Lucide icon here. render-icons.mjs handles
 * that; this script only fetches, and leaves the file unmodified.
 *
 * Source and licence
 * ------------------
 * https://unpkg.com/@primer/octicons@<version>/build/svg/<name>.svg
 * MIT (Copyright GitHub, Inc.). See ICON-LICENSES.md next to the Lucide note.
 *
 * Usage
 * -----
 *   node tools/fetch-octicons.mjs
 */

import { mkdirSync, writeFileSync, readFileSync, existsSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const OUT_DIR = join(here, 'octicons-svg');

/** Pinned. Bump this and re-run both this script and render-icons.mjs to update the set. */
const OCTICONS_VERSION = '19.8.0';

/**
 * The files to fetch, read out of render-icons.mjs's `source: 'octicons'` entries.
 *
 * Derived for the same reason the Lucide list is: a hand-kept list drifts away from what the
 * renderer actually references, and the failure - a missing SVG at render time - names the icon
 * rather than the stale list.
 */
function iconNames() {
  const src = readFileSync(join(here, 'render-icons.mjs'), 'utf8');
  const names = new Set();
  for (const m of src.matchAll(/\{ name: '[^']+', file: '([^']+)', source: 'octicons' \}/g)) {
    names.add(m[1]);
  }
  if (names.size === 0) {
    throw new Error("no `source: 'octicons'` entries found in render-icons.mjs");
  }
  return [...names].sort();
}

async function main() {
  mkdirSync(OUT_DIR, { recursive: true });
  const names = iconNames();
  let failed = 0;
  let written = 0;

  for (const name of names) {
    const url = `https://unpkg.com/@primer/octicons@${OCTICONS_VERSION}/build/svg/${name}.svg`;
    const dest = join(OUT_DIR, `${name}.svg`);

    // Octicons carry no licence comment inside the file, so the version cannot be read back from
    // it the way the Lucide files allow. Presence is the whole check here, and bumping
    // OCTICONS_VERSION means deleting the directory to pick up the new release.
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
