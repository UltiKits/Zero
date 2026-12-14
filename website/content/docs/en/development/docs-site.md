---
title: "Documentation site"
description: "How this site is generated, built and deployed."
---

The [documentation site](https://ultikits.github.io/Zero/) publishes the current branch with Next.js and Fumadocs. For installation and local commands, see the [website README](https://github.com/UltiKits/Zero/blob/main/website/README.md).

## Find the source

| Content | Where to edit |
| --- | --- |
| Articles and translations | `website/content/docs/{en,zh-CN}/`. Use the same filename, extension and relative path for each language. |
| Sidebar, tabs and order | The nearest `meta.json` in both trees. The three roots are `(documentation)`, `api-reference` and `development`. Parentheses keep the group name out of public URLs. |
| Shared sources | Edit the root document, example README or file in `docs/`. The [source map](https://github.com/UltiKits/Zero/blob/main/website/docs.config.mjs) assigns its destination. |
| Quick start | `docs/quickstart.md` and `docs/quickstart.zh-CN.md`. Their two H2 sections become [installation](/docs/getting-started/installation) and [the first plugin](/docs/getting-started/first-plugin). Keep all fenced examples identical. |
| Decisions and releases | Add `docs/adr/NNNN-title.md` or `docs/releases/X.Y.Z.md`. Update the [decision index](./adrs/index.md) or [release table](./releases/index.md). |
| Public types | Follow the [index workflow](./contributing.md#public-api-changes). Assign each type to one entry in `apiCatalogs`. The MDX pages include localized tables generated from the index. |

## Add or move a page

1. Add a Markdown or MDX file with a short `title` and `description` in frontmatter. The layout supplies the H1. Start the body with the task or decision and use H2 headings for its sections.
2. Register the page in the nearest `meta.json`. Add the matching Simplified Chinese page for all user-facing material. Project records fall back to their original language with a notice.
3. Use relative file links such as `./commands.md` or `../api-reference/index.mdx` from the appropriate folder. For links across groups, use a site route such as `/docs/guides/commands`. The renderer applies the current locale. For a translated heading targeted by a shared link, keep the original anchor with `## 标题 [#original-id]`.
4. Run `pnpm sync`, `pnpm types:check` and `pnpm build` sequentially in `website/`. Sync replaces only `content/generated/` and `content/generated-assets/`. The build checks the exported HTML links, anchors and static search.

The [quick-start exporter](https://github.com/UltiKits/Zero/blob/main/scripts/quickstart.py) reads the five fenced snippets marked
with `<!-- hello-zero: … -->`. Keep each marker with its file. The sample CI job builds the
resulting project and checks the contents of the shaded JAR.

## Preview a project path

The default build serves at `/`. To check the same URLs as project Pages on a POSIX machine,
run the following in `website/`. A temporary directory mounts the export at `/Zero/`.

```bash
NEXT_PUBLIC_BASE_PATH=/Zero NEXT_PUBLIC_SITE_URL=https://ultikits.github.io/Zero pnpm build
preview_dir="$(mktemp -d)"
ln -s "$PWD/out" "$preview_dir/Zero"
python3 -m http.server 8000 --bind 127.0.0.1 --directory "$preview_dir"
```

Visit [the project root](http://127.0.0.1:8000/Zero/). Switch languages on a nested guide and verify the same page opens under `/Zero/zh-CN/docs/`. Search for `ZeroBuilder` and `命令`. Check that the request to
`/Zero/api/search` returns JSON. Stop the preview with Ctrl+C. Rebuild without the environment
variables before using the root-level `pnpm preview` again.

## Deploy with GitHub Pages

The [Docs workflow](https://github.com/UltiKits/Zero/blob/main/.github/workflows/docs.yml) builds matching changes on pull requests
and pushes to `main`. A pull request gets a `docs-preview` artifact. Manual dispatch runs the build
checks. Only a push to `main` uploads the Pages artifact and runs the deploy job.

Select **Settings → Pages → Build and deployment → GitHub Actions** for the repository.
The workflow uses the `github-pages` environment. For a custom domain, adjust both
`NEXT_PUBLIC_SITE_URL` and `NEXT_PUBLIC_BASE_PATH` and the asset-path check in the workflow.

## Diagnose a failed build

| Symptom | Action |
| --- | --- |
| Missing split heading | Compare the H2 text with the source map's `split` value. |
| Missing navigation | Check the file path, its translation and its parent’s `meta.json`. |
| Missing link or anchor | Check the repository path, section slug and heading in the target. |
| Missing or repeated API type | Check the API index and assign each public type to one catalog. |
| Assets return 404 | Check the export's base path and where the server mounts `out/`. |
| Search fails | Verify that the static file `out/api/search` exists and its fetch path includes the deployment prefix. |
