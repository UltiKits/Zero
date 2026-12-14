import { defineDocs } from 'fumadocs-mdx/macro';
import { loader } from 'fumadocs-core/source';
import { docsRoute } from './shared';
import { siteI18n } from './locales.mjs';

const authoredDocs = defineDocs({ dir: 'content/docs' });
const generatedDocs = defineDocs({ dir: 'content/generated' });

export const source = loader(
  {
    authored: authoredDocs.toFumadocsSource(),
    generated: generatedDocs.toFumadocsSource(),
  },
  {
    baseUrl: docsRoute,
    i18n: siteI18n,
  },
);

export function isLegacy(page: typeof source.$inferPage) {
  return page.slugs.join('/') === 'getting-started/zh';
}

// A fallback page has the requested locale but retains the path of its original file.
export function contentLanguage(page: typeof source.$inferPage) {
  const [section, folder, record] = page.slugs;
  if (section === 'development' && (folder === 'design-record' || (folder === 'adrs' && record))) {
    return 'zh-CN';
  }
  return page.path.startsWith('zh-CN/') ? 'zh-CN' : 'en';
}
