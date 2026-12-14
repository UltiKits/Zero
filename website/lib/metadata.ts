import type { Metadata } from 'next';
import { appName, localize, siteDescription, siteUrl, type Locale } from './shared';

export function siteMetadata(locale: Locale): Metadata {
  return {
    metadataBase: new URL(siteUrl),
    title: { default: appName, template: `%s | ${appName}` },
    description: siteDescription[locale],
    applicationName: appName,
    alternates: {
      canonical: localize('/', locale),
      languages: { en: '/', 'zh-CN': '/zh-CN/' },
    },
    openGraph: {
      title: appName, siteName: appName, type: 'website',
      description: siteDescription[locale], url: localize('/', locale),
    },
  };
}
