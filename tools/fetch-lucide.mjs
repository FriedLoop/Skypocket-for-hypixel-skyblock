/**
 * Downloads the Lucide SVGs this icon set uses, into tools/lucide-svg/.
 *
 * Why a script instead of committing the files
 * --------------------------------------------
 * The SVG files are small and the build does not read them - only render-icons.mjs does, at
 * development time, to regenerate the atlas. Keeping the fetch step explicit means the version is
 * recorded in one place (LUCIDE_VERSION below) rather than implied by whatever was last downloaded,
 * and it makes the licence position unambiguous: these are unmodified files from one tagged release.
 *
 * The files are committed anyway, so a normal build never needs the network. This script exists for
 * updating the set or auditing where it came from.
 *
 * Source and licence
 * ------------------
 * https://unpkg.com/lucide-static@<version>/icons/<name>.svg
 * Lucide is ISC licensed; each downloaded file carries its own @license comment. See
 * ICON-LICENSES.md next to this script.
 *
 * jsDelivr and raw.githubusercontent.com were both unreachable from this machine (connection
 * reset); unpkg worked. If unpkg ever fails too, the npm package can be installed directly:
 *   npm pack lucide-static@<version>  &&  tar -xzf lucide-static-*.tgz
 */

import { mkdirSync, writeFileSync, readFileSync, existsSync, readdirSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const OUT_DIR = join(here, 'lucide-svg');

/**
 * Pinned. Bump this and re-run both scripts to update the icon set.
 *
 * 1.85.0 is the first release carrying `person-running`. Every icon this set already used draws
 * identically in 1.81.0 and 1.85.0, so the bump only adds glyphs - it changes nothing on screen.
 */
const LUCIDE_VERSION = '1.85.0';

/**
 * The files to fetch, read out of render-icons.mjs rather than listed here.
 *
 * This used to be a hand-kept array, and it drifted exactly as you would expect: it still named the
 * original eleven icons while the renderer referenced forty-six, so a fresh clone could not
 * regenerate the atlas. Deriving the list means the two scripts cannot disagree about what the set
 * contains - the renderer's tables are the single source.
 *
 * A missing SVG is not caught here; render-icons.mjs fails on one and names it.
 */
function iconNames() {
  const src = readFileSync(join(here, 'render-icons.mjs'), 'utf8');
  const names = new Set();
  // Only entries that do not name another source family. The renderer gained a `source` field when
  // the GitHub mark arrived from Octicons and the Modrinth mark from Simple Icons; without this
  // filter the fetch would ask unpkg for Lucide icons that do not exist and fail on every run.
  for (const m of src.matchAll(/\{ name: '[^']+', file: '([^']+)'(, source: '([^']+)')? \}/g)) {
    const [, file, , source] = m;
    if (source && source !== 'lucide') {
      continue;
    }
    names.add(file);
  }
  if (names.size === 0) {
    throw new Error('no `file:` entries found in render-icons.mjs - did its table format change?');
  }
  return [...names].sort();
}

/**
 * Whether the copy on disk is already the pinned version.
 *
 * The old check was `existsSync` alone, which made a LUCIDE_VERSION bump a no-op: the files were
 * always "already present", so the version recorded here and the files it described could disagree
 * forever. The licence comment at the top of each file carries the version, so compare against that.
 */
function isCurrent(path, version) {
  if (!existsSync(path)) {
    return false;
  }
  const head = readFileSync(path, 'utf8').slice(0, 200);
  return head.includes(`lucide-static v${version}`);
}

async function main() {
  mkdirSync(OUT_DIR, { recursive: true });
  let failed = 0;
  const names = iconNames();
  let updated = 0;

  for (const name of names) {
    const url = `https://unpkg.com/lucide-static@${LUCIDE_VERSION}/icons/${name}.svg`;
    const dest = join(OUT_DIR, `${name}.svg`);

    if (isCurrent(dest, LUCIDE_VERSION)) {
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
      updated++;
      console.log(`  ${name.padEnd(20)} ${body.length}B`);
    } catch (e) {
      failed++;
      console.error(`  ${name.padEnd(20)} FAILED: ${e.message}`);
      console.error(`             ${url}`);
    }
  }

  console.log(`\n${names.length} icons, ${updated} written, ${failed} failed.`);

  // Files the renderer no longer references. Reported rather than deleted: a glyph that is briefly
  // unused while a mapping is being moved should not vanish from the tree, and the licence file
  // names specific icons, so a silent removal could leave it describing files that are gone.
  const onDisk = readdirSync(OUT_DIR).filter((f) => f.endsWith('.svg'))
    .map((f) => f.slice(0, -'.svg'.length));
  const orphans = onDisk.filter((n) => !names.includes(n));
  if (orphans.length) {
    console.log(`  unused (kept, no longer referenced): ${orphans.sort().join(', ')}`);
  }

  if (failed) {
    throw new Error(`${failed} of ${names.length} icons could not be fetched.`);
  }
}

main().catch((e) => {
  console.error(e.message);
  process.exit(1);
});
