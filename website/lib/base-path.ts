const configured = (process.env.NEXT_PUBLIC_BASE_PATH ?? '').replace(/\/$/, '');

/**
 * The Next.js `basePath` the site was built with. Empty for local development, `/Zero` on GitHub Pages.
 * Every URL that bypasses `next/link` (fetch targets, raw `<img>`, external tooling) must go through
 * `withBasePath`.
 */
export const basePath = configured === '/' ? '' : configured;

export function withBasePath(path: string): string {
  const normalized = path.startsWith('/') ? path : `/${path}`;
  return `${basePath}${normalized}`;
}
