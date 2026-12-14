import Link from 'next/link';
import './global.css';

// GitHub Pages serves one static 404.html for both language trees.
export default function NotFound() {
  return (
    <html lang="en">
      <body className="grid min-h-screen place-items-center bg-fd-background text-fd-foreground">
        <main className="p-6 text-center">
          <p className="font-mono text-sm text-fd-muted-foreground">404</p>
          <h1 className="my-6 text-2xl font-semibold">Page not found · <span lang="zh-CN">未找到页面</span></h1>
          <Link href="/docs" className="underline underline-offset-4">Documentation</Link>
          {' · '}
          <Link href="/zh-CN/docs" lang="zh-CN" className="underline underline-offset-4">简体中文文档</Link>
        </main>
      </body>
    </html>
  );
}
