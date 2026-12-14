import { siteI18n } from './locales.mjs';

export type Locale = typeof siteI18n.languages[number];

export const appName = 'UltiKits Zero';

export const siteDescription = {
  en: 'Add a typed command to an existing JavaPlugin or let Zero manage discovery, configuration and shutdown. Package it with your plugin and deploy a single JAR.',
  'zh-CN': '先为现有 JavaPlugin 添加一条类型安全的命令，或让 Zero 管理组件发现、配置和关闭流程。将它与插件一起打包，部署一个 JAR 即可。',
};

export const docsRoute = '/docs';

export function localize(href: string, locale: Locale): string {
  if (locale === siteI18n.defaultLanguage || !/^\/(?:docs(?:[/?#]|$)|$)/.test(href)) return href;
  return href === '/' ? '/' + locale : '/' + locale + href;
}

export const gitConfig = {
  user: 'UltiKits',
  repo: 'Zero',
  branch: 'main',
} as const;

export const siteUrl = (process.env.NEXT_PUBLIC_SITE_URL ?? 'http://localhost:3000').replace(/\/$/, '');

export function githubUrl(path = ''): string {
  const clean = path.replace(/^\/+/, '');
  return `https://github.com/${gitConfig.user}/${gitConfig.repo}${clean ? `/${clean}` : ''}`;
}

export function githubBlobUrl(path: string, line?: number): string {
  const clean = path.replace(/^\/+/, '');
  return `${githubUrl(`blob/${gitConfig.branch}/${clean}`)}${line ? `#L${line}` : ''}`;
}
