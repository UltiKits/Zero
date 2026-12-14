import type { ReactNode } from 'react';
import { Provider } from '@/components/provider';
import { siteMetadata } from '@/lib/metadata';
import '../../global.css';

export const metadata = siteMetadata('zh-CN');

export default function ChineseLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="zh-CN" suppressHydrationWarning>
      <body className="flex min-h-screen flex-col bg-fd-background text-fd-foreground antialiased">
        <Provider locale="zh-CN">{children}</Provider>
      </body>
    </html>
  );
}
