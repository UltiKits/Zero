import { getMDXComponents } from '@/components/mdx';
import { contentLanguage, isLegacy, source } from '@/lib/source';
import { localize, type Locale } from '@/lib/shared';
import { Callout } from 'fumadocs-ui/components/callout';
import { DocsBody, DocsDescription, DocsPage, DocsTitle } from 'fumadocs-ui/layouts/docs/page';
import type { Metadata } from 'next';
import { notFound } from 'next/navigation';

function getPage(slug: string[] | undefined, locale: Locale) {
  return source.getPage(slug, locale) ?? notFound();
}

export function docParams(locale: Locale) {
  return source.getPages(locale).map(({ slugs }) => ({ slug: slugs }));
}

export function docMetadata(slug: string[] | undefined, locale: Locale): Metadata {
  const page = getPage(slug, locale);
  const path = source.getPage(slug, 'en')!.url;
  const translated = page.slugs[0] !== 'development' && !isLegacy(page);
  return {
    title: page.data.title,
    description: page.data.description,
    alternates: {
      canonical: translated ? page.url : path,
      languages: translated ? { en: path, 'zh-CN': localize(path, 'zh-CN') } : undefined,
    },
    robots: isLegacy(page) ? { index: false } : undefined,
    openGraph: { title: page.data.title, description: page.data.description, url: page.url },
  };
}

export async function Document({ slug, locale }: { slug?: string[]; locale: Locale }) {
  const page = getPage(slug, locale);
  const { body: MDX, toc } = await page.data.load();
  const original = contentLanguage(page);
  const legacy = isLegacy(page);
  const historical = page.slugs[0] === 'development' && original === 'zh-CN';
  const notice = historical
    ? locale === 'en'
      ? 'This record is in Chinese. Architecture decisions include an English summary.'
      : '本页保留中文原文。架构决策记录附有英文摘要。'
    : !legacy && original !== locale
      ? '本页保留英文原文，暂未提供简体中文译文。'
      : null;

  return (
    <DocsPage toc={toc} full={page.data.full} footer={{ enabled: !legacy }}>
      <DocsTitle>{page.data.title}</DocsTitle>
      <DocsDescription>{page.data.description}</DocsDescription>
      {notice && <Callout type="info">{notice}</Callout>}
      <DocsBody lang={legacy ? 'zh-CN' : original}>
        <MDX components={getMDXComponents(page, locale)} />
      </DocsBody>
    </DocsPage>
  );
}
