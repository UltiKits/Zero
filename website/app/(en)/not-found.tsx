import Link from 'next/link';

export default function EnglishNotFound() {
  return (
    <main className="flex flex-1 flex-col items-center justify-center px-6 py-24 text-center">
      <p className="font-mono text-sm text-fd-muted-foreground">404</p>
      <h1 className="mt-3 text-2xl font-semibold">This page does not exist</h1>
      <p className="mt-2 max-w-md text-fd-muted-foreground">
        The page may have moved when the documentation was reorganised.
      </p>
      <Link href="/docs" className="mt-6 underline underline-offset-4">
        Documentation
      </Link>
    </main>
  );
}
