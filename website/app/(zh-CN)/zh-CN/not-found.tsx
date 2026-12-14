import Link from 'next/link';

export default function ChineseNotFound() {
  return (
    <main className="flex flex-1 flex-col items-center justify-center px-6 py-24 text-center">
      <p className="font-mono text-sm text-fd-muted-foreground">404</p>
      <h1 className="mt-3 text-2xl font-semibold">未找到页面</h1>
      <p className="mt-2 max-w-md text-fd-muted-foreground">页面可能已移动或改名。</p>
      <Link href="/zh-CN/docs" className="mt-6 underline underline-offset-4">
        文档
      </Link>
    </main>
  );
}
