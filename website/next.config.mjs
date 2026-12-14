import { createMDX } from 'fumadocs-mdx/next';

const basePath = (process.env.NEXT_PUBLIC_BASE_PATH ?? '').replace(/\/$/, '');

/** @type {import('next').NextConfig} */
const config = {
  output: 'export',
  experimental: { globalNotFound: true },
  trailingSlash: true,
  reactStrictMode: true,
  basePath: basePath || undefined,
  images: {
    unoptimized: true,
  },
};

const withMDX = createMDX();

export default withMDX(config);
