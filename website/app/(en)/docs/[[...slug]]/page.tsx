import { Document, docMetadata, docParams } from '@/components/document';

type Props = PageProps<'/docs/[[...slug]]'>;

export default async function Page({ params }: Props) {
  return <Document locale="en" slug={(await params).slug} />;
}

export function generateStaticParams() {
  return docParams('en');
}

export async function generateMetadata({ params }: Props) {
  return docMetadata((await params).slug, 'en');
}
