import { Document, docMetadata, docParams } from '@/components/document';

type Props = PageProps<'/zh-CN/docs/[[...slug]]'>;

export default async function Page({ params }: Props) {
  return <Document locale="zh-CN" slug={(await params).slug} />;
}

export function generateStaticParams() {
  return docParams('zh-CN');
}

export async function generateMetadata({ params }: Props) {
  return docMetadata((await params).slug, 'zh-CN');
}
