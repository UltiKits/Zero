import assert from 'node:assert/strict';
import { existsSync, readFileSync, readdirSync } from 'node:fs';
import { parse } from 'parse5';
import { staticClient } from 'fumadocs-core/search/client/orama-static';
import { siteI18n } from '../lib/locales.mjs';

const prefix = (process.env.NEXT_PUBLIC_BASE_PATH ?? '').replace(/\/$/, '');
const origin = 'https://docs.test';
const pages = new Map();
const errors = new Set();
const targets = [];
const normalized = path => path.replace(/\/$/, '') || '/';

function inspect(node, page) {
  if (node.attrs) {
    const { id, href, lang, src } = Object.fromEntries(node.attrs.map(attr => [attr.name, attr.value]));
    if (id) page.ids.add(id);
    if (node.tagName === 'html' && page.locale !== lang) errors.add(`${page.path}: unexpected lang="${lang}"`);
    if (node.tagName === 'a' && href) targets.push([page, href]);
    if (node.tagName === 'script' && src && (!src.startsWith(prefix + '/_next/') || !existsSync('out' + src.slice(prefix.length)))) {
      errors.add(`Missing script ${src}`);
    }
  }
  for (const child of node.childNodes ?? []) inspect(child, page);
}

for (const name of readdirSync('out', { recursive: true })) {
  if (!/(^|\/)index\.html$/.test(name) || name.startsWith('_') || name === '404/index.html') continue;
  const path = normalized('/' + name.slice(0, -'index.html'.length));
  const page = { path, locale: path.startsWith('/zh-CN') ? 'zh-CN' : 'en', ids: new Set() };
  const html = readFileSync('out/' + name, 'utf8');
  inspect(parse(html), page);
  pages.set(path, page);
}
for (const [page, href] of targets) {
  const url = new URL(href, origin + prefix + page.path + '/');
  if (url.origin !== origin) continue;
  if (prefix && url.pathname !== prefix && !url.pathname.startsWith(prefix + '/')) {
    errors.add(`${page.path}: missing project prefix on ${href}`);
    continue;
  }
  const path = normalized(url.pathname.slice(prefix.length));
  const target = pages.get(path);
  if (!target) errors.add(`${page.path}: missing target ${href}`);
  else if (page.locale !== target.locale && page.path !== '/docs/getting-started/zh') {
    errors.add(`${page.path}: cross-language link ${href}`);
  } else if (url.hash && !target.ids.has(decodeURIComponent(url.hash.slice(1)))) {
    errors.add(`${page.path}: missing anchor ${path}${decodeURIComponent(url.hash)}`);
  }
}
for (const path of pages.keys()) {
  const paired = path.startsWith('/zh-CN') ? path.slice(6) || '/' : '/zh-CN' + (path === '/' ? '' : path);
  if (!pages.has(paired)) errors.add(`Missing language counterpart for ${path}`);
}
if (errors.size) throw Error([...errors].join('\n'));
const html = route => readFileSync('out/' + route + '/index.html', 'utf8');
assert.match(html('docs/getting-started/zh'), /zh-CN\/docs\/getting-started/);
assert.match(html('zh-CN/docs/development/contributing'), /本页保留英文原文/);
assert.match(html('docs/development/adrs/0019-progressive-adoption'), /This record is in Chinese/);
assert.match(html('zh-CN/docs/getting-started/first-plugin'), /构建与验证/);
assert.match(html('zh-CN/docs/api-reference/commands'), /类型目录/);
assert.match(html('docs/api-reference/commands'), /CommandInstaller\.java/);

// Query the same serialized database as the browser, without running a server.
const searchFile = readFileSync('out/api/search');
const fetch = globalThis.fetch;
try {
  globalThis.fetch = async () => new Response(searchFile);
  for (const locale of siteI18n.languages) {
    const client = staticClient({ locale });
    const base = locale === 'en' ? '/docs/' : '/zh-CN/docs/';
    for (const [term, slug] of [['ZeroBuilder', 'api-reference/entry'], [locale === 'en' ? 'Commands' : '命令', 'guides/commands']]) {
      const hits = await client.search(term);
      assert(hits.some(hit => hit.url.startsWith(base + slug)), `No ${locale} result for ${term}`);
      for (const hit of hits) {
        const [path, hash] = hit.url.split('#');
        assert(path.startsWith(base) || path === base.slice(0, -1), `Wrong locale: ${hit.url}`);
        assert(pages.has(path) && (!hash || pages.get(path).ids.has(hash)), `Invalid search result: ${hit.url}`);
      }
    }
  }
} finally {
  globalThis.fetch = fetch;
}
console.log(`[docs] Checked ${pages.size} HTML pages, ${targets.length} links and both search locales at ${prefix || '/'}`);
