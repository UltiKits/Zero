import type { BaseLayoutProps } from 'fumadocs-ui/layouts/shared';
import { appName, githubUrl, localize, type Locale } from './shared';

export function baseOptions(locale: Locale): BaseLayoutProps {
  return {
    nav: { title: appName, url: localize('/', locale) },
    githubUrl: githubUrl(),
  };
}
