/** @type {import('next').NextConfig} */
const nextConfig = {
  ...(process.env.BACKEND_ORIGIN && { output: 'standalone' }),
  async rewrites() {
    return [
      {
        source: '/api/v1/:path*',
        destination: `${process.env.BACKEND_ORIGIN || 'http://127.0.0.1:8080'}/api/v1/:path*`,
      },
    ]
  },
}

export default nextConfig
