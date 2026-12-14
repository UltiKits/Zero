import Link from 'next/link';
import { ServerCodeBlock } from 'fumadocs-ui/components/codeblock.rsc';
import { HomeLayout } from 'fumadocs-ui/layouts/home';
import { baseOptions } from '@/lib/layout.shared';
import { projectInfo } from '@/lib/project';
import { localize, siteDescription, type Locale } from '@/lib/shared';
import { source } from '@/lib/source';

const hello = `@Command(name = "hello")
public final class HelloCommand {
    @Subcommand("<name>")
    public void hello(CommandSender sender,
                      @Arg("name") String name) {
        sender.sendMessage("Hello, " + name + "!");
    }
}`;

// Home navigation, section cards and feature links follow the localized documentation tree.
export function Home({ locale }: { locale: Locale }) {
  const zh = locale === 'zh-CN';
  const { version, latestRelease } = projectInfo();
  const url = (href: string) => localize(href, locale);
  const tabs = source.getPageTree(locale).children.flatMap(folder =>
    folder.type === 'folder' && folder.root && folder.index
      ? [{ text: folder.name, url: folder.index.url, description: folder.description }]
      : [],
  );
  const guides = ['commands', 'configuration', 'messages', 'data', 'items', 'menus-and-dialogs',
    'scheduling', 'signals', 'selection', 'errors', 'migration-from-ultitools'];
  return (
    <HomeLayout {...baseOptions(locale)} links={tabs}>
      <main className="mx-auto w-full max-w-6xl px-6 pb-16">
        <section className="grid items-center gap-10 py-14 md:py-20 lg:grid-cols-2 lg:gap-14">
          <div>
            <div className="flex flex-wrap items-center gap-3 text-sm text-fd-muted-foreground">
              <span className="rounded-full border bg-fd-card px-3 py-1 font-mono text-xs">
                {version} · {zh ? '实验性' : 'experimental'}
              </span>
              <span>Java 25 · Paper 26.3 · Folia</span>
              {latestRelease && (
                <Link href={url(`/docs/development/releases/${latestRelease}`)} className="underline underline-offset-4">
                  {zh ? '发布说明' : 'Release notes'}
                </Link>
              )}
            </div>
            <h1 className="mt-6 text-balance text-4xl font-semibold leading-tight tracking-tight md:text-5xl">
              {zh ? '用 UltiKits Zero 开发 Paper 和 Folia 插件' : 'UltiKits Zero for Paper and Folia plugins'}
            </h1>
            <p className="mt-5 max-w-xl text-lg leading-8 text-fd-muted-foreground">{siteDescription[locale]}</p>
            <div className="mt-7 flex flex-wrap gap-3 text-sm font-medium">
              <Link href={url('/docs/getting-started/installation')} className="rounded-lg bg-fd-primary px-5 py-3 text-fd-primary-foreground hover:opacity-90">
                {zh ? '创建第一个插件' : 'Build your first plugin'}
              </Link>
              <Link href={url('/docs/getting-started/progressive-adoption')} className="rounded-lg border bg-fd-card px-5 py-3 hover:bg-fd-accent">
                {zh ? '接入现有插件' : 'Use an existing plugin'}
              </Link>
            </div>
          </div>
          <div className="min-w-0">
            <ServerCodeBlock code={hello} lang="java" codeblock={{ title: 'HelloCommand.java' }} />
            <p className="mt-4 text-sm text-fd-muted-foreground">
              <code>/hello Alex</code> → <strong>Hello, Alex!</strong>{' · '}
              <Link className="underline underline-offset-4" href={url('/docs/getting-started/first-plugin')}>
                {zh ? '从 YAML 读取问候语' : 'Load this greeting from YAML'}
              </Link>
            </p>
          </div>
        </section>
        <section className="border-t pt-10">
          <h2 className="text-xl font-semibold">{zh ? '浏览文档' : 'Explore the documentation'}</h2>
          <div className="mt-5 grid gap-4 md:grid-cols-3">
            {tabs.map(tab => (
              <Link key={tab.url} href={tab.url} className="rounded-xl border bg-fd-card p-5 transition-colors hover:bg-fd-accent">
                <h3 className="font-medium">{tab.text}<span className="float-end" aria-hidden>→</span></h3>
                <p className="mt-2 text-sm leading-6 text-fd-muted-foreground">{tab.description}</p>
              </Link>
            ))}
          </div>
        </section>
        <section className="mt-12">
          <h2 className="text-xl font-semibold">{zh ? '按功能查找指南' : 'Find a guide by feature'}</h2>
          <div className="mt-4 grid gap-x-8 sm:grid-cols-2 lg:grid-cols-3">
            {guides.map(slug => {
              const page = source.getPage(['guides', slug], locale)!;
              return (
                <Link key={slug} href={page.url} className="border-b py-4 text-sm hover:text-fd-primary">
                  <h3 className="font-medium">{page.data.title}</h3>
                  <p className="mt-1 leading-6 text-fd-muted-foreground">{page.data.description}</p>
                </Link>
              );
            })}
          </div>
        </section>
      </main>
    </HomeLayout>
  );
}
