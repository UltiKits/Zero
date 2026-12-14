import { readdirSync, readFileSync } from 'node:fs';
import { join } from 'node:path';

export type ProjectInfo = {
  /** The version in the reactor POM, without a `-SNAPSHOT` suffix. */
  version: string;
  /** The newest filed release note, if any. */
  latestRelease: string | null;
};

function compareVersions(left: string, right: string): number {
  const a = left.split('.').map((part) => Number.parseInt(part, 10) || 0);
  const b = right.split('.').map((part) => Number.parseInt(part, 10) || 0);
  for (let index = 0; index < Math.max(a.length, b.length); index += 1) {
    const difference = (a[index] ?? 0) - (b[index] ?? 0);
    if (difference !== 0) {
      return difference;
    }
  }
  return 0;
}

/**
 * Read the project version from the reactor POM and the newest release note from `docs/releases`.
 * This runs at build time (the home page is statically rendered), so the numbers cannot drift from
 * the repository the way a hardcoded badge would.
 */
export function projectInfo(): ProjectInfo {
  const repoRoot = join(process.cwd(), '..');

  let version = '0.0.0';
  try {
    const pom = readFileSync(join(repoRoot, 'pom.xml'), 'utf8');
    const match = pom.match(/<version>([^<]+)<\/version>/);
    if (match?.[1]) {
      version = match[1].replace('-SNAPSHOT', '');
    }
  } catch {
    // The build is always run from `website/`; keep a stable value if the POM is unavailable.
  }

  let releases: string[] = [];
  try {
    releases = readdirSync(join(repoRoot, 'docs', 'releases'))
      .filter((file) => /^\d+\.\d+\.\d+\.md$/.test(file))
      .map((file) => file.replace(/\.md$/, ''))
      .sort(compareVersions);
  } catch {
    // No release notes yet.
  }

  return {
    version,
    latestRelease: releases.at(-1) ?? null,
  };
}
