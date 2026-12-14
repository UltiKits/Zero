# UltiKits Zero documentation site

[Content workflow](content/docs/en/development/docs-site.md) · [Shared sources](docs.config.mjs) · [Docs workflow](../.github/workflows/docs.yml)

The site combines [authored pages](content/docs/) with [repository documentation](../docs/README.md) and example READMEs. This directory builds the static site with Next.js 16 and Fumadocs.
Use Node.js 24 to match CI and the pnpm version pinned in [package.json](package.json).

## Local development

Run from `website/`. The site can be built without compiling Java.

```bash
pnpm install --frozen-lockfile
pnpm dev
```

Open [localhost:3000](http://localhost:3000). The dev command syncs content once at startup.
Run `pnpm sync` in another terminal after changing a repository document or API index. Authored
Fumadocs pages live in `content/docs/`. Generated repository pages and API catalog fragments live
in `content/generated/` and `content/generated-assets/`. Never edit generated directories or `out/`
directly.

## Verify a change

```bash
pnpm types:check
pnpm build
pnpm preview
```

The preview serves `out/` at the root. For the GitHub Pages build, use the
[project path instructions](content/docs/en/development/docs-site.md#preview-a-project-path).
The build checks HTML targets, anchors and localized search results. Run `pnpm check:export`
to repeat those checks on an existing export with the same `NEXT_PUBLIC_BASE_PATH`.

English pages use `/docs/…` and Simplified Chinese pages use `/zh-CN/docs/…`. Keep the same
file path under both language directories. Use `meta.json` to place a new article in the sidebar.
Contributor and historical pages retain their original text with a language notice. The legacy
`/docs/getting-started/zh/` address displays a link to the new Chinese introduction.

## Where to edit

| Path | Responsibility |
| --- | --- |
| [content/docs/](content/docs/) | Authored English and Chinese Fumadocs pages with frontmatter and `meta.json` navigation |
| [docs.config.mjs](docs.config.mjs) | Shared-document sources, split headings and API groups |
| [scripts/sync-docs.mjs](scripts/sync-docs.mjs) | Validation, shared-document generation, link rewriting and API catalog fragments |
| [app/](app/) | Landing page, documentation routes, search export and styles |
| [components/](components/) | MDX components, provider and static search dialog |
| [lib/](lib/) | Fumadocs loader, site URLs, navigation and project version |
| [next.config.mjs](next.config.mjs) | Static export, trailing slashes and base path |
