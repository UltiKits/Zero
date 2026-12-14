#!/usr/bin/env node
// Only replace derived files. Fumadocs merges these with content/docs by virtual path.
import { existsSync, mkdirSync, readFileSync, readdirSync, renameSync, rmSync, statSync, writeFileSync } from 'node:fs';
import { posix as path } from 'node:path';
import { fileURLToPath } from 'node:url';
import { frontmatter } from 'fumadocs-core/content/md/frontmatter';
import { getSlugs, loader } from 'fumadocs-core/source';
import { flattenTree } from 'fumadocs-core/page-tree';
import Slugger from 'github-slugger';
import { remark } from 'remark';
import remarkGfm from 'remark-gfm';
import { visit } from 'unist-util-visit';
import { toString } from 'mdast-util-to-string';
import { apiCatalogs, sharedPages } from '../docs.config.mjs';
import { siteI18n } from '../lib/locales.mjs';

const root = fileURLToPath(new URL('../../', import.meta.url));
const content = 'website/content';
const github = 'https://github.com/UltiKits/Zero';
const read = (file) => readFileSync(path.join(root, file), 'utf8').replace(/^\uFEFF/, '').replaceAll('\r\n', '\n');
const list = (dir, recursive = false) => readdirSync(path.join(root, dir), { recursive }).sort();
const markdown = remark().use(remarkGfm);
const files = [];
const output = new Map();
const bySource = new Map();
const articles = new Map();

function register(file, data, body, source) {
  const type = body === undefined ? 'meta' : 'page';
  files.push({ type, path: file, data });
  if (type === 'meta') return;
  if (!data.title || !data.description || !body.trim()) throw Error(`Incomplete article: ${file}`);
  if (articles.has(file)) throw Error(`Duplicate page: ${file}`);
  articles.set(file, { data, body });
  const pages = bySource.get(source) ?? [];
  pages.push({ file, body });
  bySource.set(source, pages);
}

function generate(file, data, body, source) {
  register(file, data, body, source);
  const header = Object.entries(data).map(([key, value]) => `${key}: ${JSON.stringify(value)}`).join('\n');
  output.set('generated/' + file, body === undefined
    ? JSON.stringify(data, null, 2) + '\n'
    : `---\n${header}\n---\n<!-- Generated from ${source} -->\n\n${body}\n`);
}

function authoredPages() {
  for (const file of list(content + '/docs', true)) {
    const source = `${content}/docs/${file}`;
    if (file.endsWith('meta.json')) register(file, JSON.parse(read(source)));
    if (!/\.mdx?$/.test(file)) continue;
    const { data, content: body } = frontmatter(read(source));
    register(file, data, body, source);
  }
}

function collection(dir, folder, pattern, title, zhTitle) {
  const entries = list(dir).filter((name) => pattern.test(name))
    .sort((a, b) => a.localeCompare(b, 'en', { numeric: true }));
  const releases = folder === 'releases';
  if (releases) entries.reverse();
  if (!entries.length) throw Error(`Empty collection: ${dir}`);
  for (const locale of siteI18n.languages) {
    generate(`${locale}/development/${folder}/meta.json`, {
      title: locale === 'en' ? title : zhTitle,
      defaultOpen: false, pagesIndex: 'index', pages: entries.map((name) => name.slice(0, -3)),
    });
  }
  return entries.map((file) => ({
    source: `${dir}/${file}`, path: `development/${folder}/${file}`,
    title: releases ? file.slice(0, -3) : undefined,
  }));
}

function splitSection(body, heading) {
  // Extract only real H2 sections. Code fences can also contain Markdown headings.
  const headings = markdown.parse(body).children.filter((n) => n.type === 'heading' && n.depth === 2);
  const i = headings.findIndex((n) => toString(n).replace(/^\d+\.\s*/, '') === heading);
  if (i < 0) throw Error(`Missing quick-start section: ${heading}`);
  return body.slice(headings[i].position.end.offset, headings[i+1]?.position.start.offset)
    .trim().replace(/^### /gm, '## ');
}

function sharedDocuments() {
  const pages = [
    ...sharedPages,
    ...collection('docs/adr', 'adrs', /^\d{4}-.+\.md$/, 'Architecture decisions', '架构决策'),
    ...collection('docs/releases', 'releases', /^\d+\.\d+\.\d+\.md$/, 'Releases', '发布记录'),
  ];
  const snippets = (file) => markdown.parse(read(file)).children.filter(n => n.type === 'code').map(n => n.value);
  if (JSON.stringify(snippets('docs/quickstart.md')) !== JSON.stringify(snippets('docs/quickstart.zh-CN.md'))) {
    throw Error('Quick-start examples differ between en and zh-CN');
  }
  for (const entry of pages) {
    const { source, split, note } = entry;
    const raw = read(source);
    const h1 = /^# (.+)$/m.exec(raw);
    if (!h1) throw Error(`Missing H1: ${source}`);
    let body = split ? splitSection(raw, split) : raw.replace(h1[0], '').trim();
    const title = entry.title ?? h1[1];
    const description = entry.description ?? toString(markdown.parse(body).children[0])
      .replace(/^English summary:\s*/, '').replace(/\s+/g, ' ').trim();
    if (note) body = `> **Note.** ${note}\n\n${body}`;
    generate(`${entry.locale ?? 'en'}/${entry.path}`, { title, description }, body, source);
  }
}

// Map a link into a split source to the section that owns its heading.
function resolveSharedPage(pages, hash) {
  if (pages.length === 1 || !hash) return [pages[0], hash];
  if (hash === '1-add-the-library' || hash === '2-create-the-plugin') {
    return [pages.find(p => p.file.endsWith(hash.startsWith('1-') ? '/installation.md' : '/first-plugin.md')), ''];
  }
  for (const page of pages) {
    const slugger = new Slugger();
    for (const n of markdown.parse(page.body).children) {
      if (n.type !== 'heading') continue;
      const text = toString(n);
      const id = text.match(/\[#(.+)\]$/)?.[1] ?? slugger.slug(text);
      if (id === hash) return [page, hash];
    }
  }
  throw Error(`Unknown quick-start heading #${hash}`);
}

function repositoryLink(source, url, image) {
  if (/^(?:[a-z]+:|\/)/i.test(url)) return url;
  const [, pathname, query = '', hash = ''] = /^([^?#]*)(\?[^#]*)?(?:#(.*))?$/.exec(url);
  const target = pathname ? path.normalize(path.join(path.dirname(source), decodeURIComponent(pathname))).replace(/\/$/, '') : source;
  if (target.startsWith('../') || !existsSync(path.join(root, target))) throw Error(`${source}: missing ${url}`);
  const directory = statSync(path.join(root, target)).isDirectory();
  const pages = bySource.get(target) ?? (directory && bySource.get(target + '/README.md'));
  if (pages) {
    const [page, anchor] = resolveSharedPage(pages, hash);
    if (!pathname && pages.length === 1) return url;
    const slug = getSlugs(page.file.split('/').slice(1).join('/')).join('/');
    return '/docs' + (slug ? '/' + slug : '') + query + (anchor ? '#' + anchor : '');
  }
  const base = image ? 'https://raw.githubusercontent.com/UltiKits/Zero/main'
    : github + (directory ? '/tree/main' : '/blob/main');
  return `${base}/${target}${query}${hash ? '#' + hash : ''}`;
}

function rewriteSharedLinks() {
  for (const [source, pages] of bySource) {
    if (source.startsWith(content + '/docs/')) continue;
    for (const { file, body } of pages) {
      const changes = [];
      visit(markdown.parse(body), ['link', 'image', 'definition'], (node) => {
        const href = repositoryLink(source, node.url, node.type === 'image');
        if (href === node.url) return;
        const { start, end } = node.position;
        const at = body.slice(start.offset, end.offset).lastIndexOf(node.url);
        if (at === -1) throw Error(`Cannot rewrite ${node.url} in ${source}`);
        changes.push({ at: start.offset + at, url: node.url, href });
      });
      let text = body;
      for (const { at, url, href } of changes.reverse()) {
        text = text.slice(0, at) + href + text.slice(at + url.length);
      }
      const key = 'generated/' + file;
      output.set(key, output.get(key).replace(body, () => text));
    }
  }
}

function catalogs() {
  const { types } = JSON.parse(read('compatibility/api-index.json'));
  const covered = new Set();
  const groups = new Map();
  for (const [slug, spec] of Object.entries(apiCatalogs)) {
    const slice = types.filter(t => t.slice === spec.slice);
    const group = spec.types ? spec.types.map(name => {
      const match = slice.find(t => t.simpleName === name);
      if (!match) throw Error(`Unknown ${spec.slice} type: ${name}`);
      return match;
    }) : slice;
    for (const type of group) {
      if (covered.has(type.name)) throw Error(`Duplicate catalog entry: ${type.name}`);
      covered.add(type.name);
    }
    groups.set(slug, group.sort((a,b) => a.simpleName.localeCompare(b.simpleName)));
  }
  const missing = types.filter(t => !covered.has(t.name));
  if (missing.length) throw Error('Uncatalogued public types: ' + missing.map(t => t.name).join(', '));

  const kinds = { interface: '接口', class: '类', annotation: '注解', record: '记录类', enum: '枚举' };
  const status = { experimental: '实验性', provisional: '暂定', stable: '稳定' };
  const modules = ['api', 'kernel', 'bootstrap', 'data', 'bukkit', 'paper'];
  for (const locale of siteI18n.languages) {
    const zh = locale === 'zh-CN';
    const summary = [zh ? '## 参考目录' : '## Reference map', '',
      zh ? '| 分类 | 公开类型 |' : '| Area | Public types |', '| --- | --- |'];
    const dir = `generated-assets/api-catalog/${locale}`;
    for (const [slug, group] of groups) {
      const article = articles.get(`${locale}/api-reference/${slug}.mdx`);
      if (!article?.body.includes(`<include cwd>content/${dir}/${slug}.md</include>`)) {
        throw Error(`Missing type catalog include: ${locale}/${slug}`);
      }
      summary.push(`| [${article.data.title}](./${slug}.mdx) | ${group.length} |`);
      const rows = group.map(t => {
        const java = `src/main/java/${t.package.replaceAll('.', '/')}/${t.simpleName}.java`;
        const module = modules.find(m => existsSync(path.join(root, m, java)));
        if (!module) throw Error(`Missing Java source: ${t.name}`);
        return `| [\`${t.simpleName}\`](${github}/blob/main/${module}/${java}) | ${zh ? kinds[t.kind] ?? t.kind : t.kind} | ${t.since ?? '—'} | ${zh ? status[t.status] ?? t.status : t.status} |`;
      });
      output.set(`${dir}/${slug}.md`, [
        zh ? '## 类型目录' : '## Type catalog', '',
        zh ? '点击类型名称查看对应的 Java 源码。' : 'Select a type to open its Java declaration.', '',
        zh ? '| 类型 | 种类 | 引入版本 | 状态 |' : '| Type | Kind | Since | Status |',
        '| --- | --- | --- | --- |', ...rows, '',
      ].join('\n'));
    }
    summary.push(`| **${zh ? '合计' : 'Total'}** | **${covered.size}** |`, '');
    output.set(`${dir}/summary.md`, summary.join('\n'));
  }
}

function verifyNavigation() {
  const site = loader({ source: { files }, baseUrl: '/docs', i18n: siteI18n });
  for (const locale of siteI18n.languages) {
    const tree = site.getPageTree(locale);
    const urls = flattenTree(tree.children).map(item => item.url);
    if (tree.children.filter(n => n.root).length !== 3) throw Error(`Expected three tabs for ${locale}`);
    for (const page of site.getPages(locale)) {
      if (page.slugs.join('/') === 'getting-started/zh') continue;
      if (urls.filter(url => url === page.url).length !== 1) throw Error(`Missing or repeated navigation: ${page.url}`);
      if (page.slugs[0] !== 'development' && !page.path.startsWith(locale + '/')) {
        throw Error(`Missing translation: ${page.url}`);
      }
    }
  }
  console.log('[docs] ' + site.getLanguages().map(({language, pages}) =>
    `${language}: ${pages.length} routes (${pages.filter(p => p.path.startsWith(language+'/')).length} originals)`).join(', '));
}

authoredPages();
sharedDocuments();
rewriteSharedLinks();
catalogs();
verifyNavigation();

const staging = path.join(root, content, '.generated-build');
rmSync(staging, { recursive: true, force: true });
for (const [name, text] of output) {
  const target = path.join(staging, name);
  mkdirSync(path.dirname(target), { recursive: true });
  writeFileSync(target, text);
}
for (const dir of ['generated', 'generated-assets']) {
  const dest = path.join(root, content, dir);
  rmSync(dest, { recursive: true, force: true });
  renameSync(path.join(staging, dir), dest);
}
rmSync(staging, { recursive: true });
