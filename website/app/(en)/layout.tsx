import type { ReactNode } from 'react';
import { Provider } from '@/components/provider';
import { siteMetadata } from '@/lib/metadata';
import '../global.css';

export const metadata = siteMetadata('en');

export default function EnglishLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="en" suppressHydrationWarning>
      <body className="flex min-h-screen flex-col bg-fd-background text-fd-foreground antialiased">
        <Provider locale="en">{children}</Provider>
      </body>
    </html>
  );
}
