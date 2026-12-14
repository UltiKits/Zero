import type { Locale } from '@/lib/shared';
import { localize } from '@/lib/shared';
import { source } from '@/lib/source';
import { Step, Steps } from 'fumadocs-ui/components/steps';
import { Tab, Tabs } from 'fumadocs-ui/components/tabs';
import defaults, { createRelativeLink } from 'fumadocs-ui/mdx';
import type { MDXComponents } from 'mdx/types';

export function getMDXComponents(page: typeof source.$inferPage, locale: Locale) {
  // Relative links use Fumadocs' virtual paths, even on a fallback page.
  const resolve = (href?: string) => href && localize(source.resolveHref(href, page), locale);
  return {
    ...defaults,
    Step, Steps, Tab, Tabs,
    a: createRelativeLink(source, page, ({ href, ...props }) => (
      <defaults.a {...props} href={href && localize(href, locale)} />
    )),
    Card: ({ href, ...props }: React.ComponentProps<typeof defaults.Card>) => (
      <defaults.Card {...props} href={resolve(href)} />
    ),
  } satisfies MDXComponents;
}

declare global {
  type MDXProvidedComponents = ReturnType<typeof getMDXComponents>;
}
