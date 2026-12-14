'use client';

import SearchDialog from '@/components/search';
import { uiI18n } from '@/lib/i18n';
import type { Locale } from '@/lib/shared';
import { RootProvider } from 'fumadocs-ui/provider/next';
import type { ReactNode } from 'react';

export function Provider({ children, locale }: { children: ReactNode; locale: Locale }) {
  return (
    <RootProvider search={{ SearchDialog }} i18n={uiI18n.provider(locale)}>
      {children}
    </RootProvider>
  );
}
