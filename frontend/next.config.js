/** @type {import('next').NextConfig} */
const nextConfig = {
  ...(process.env.BACKEND_ORIGIN && { output: 'standalone' }),
  async headers() {
    return [{
      source: '/:path*',
      headers: [{ key: 'Content-Security-Policy', value: "frame-ancestors 'none'" }],
    }, {
      source: '/auth/:path*',
      headers: [
        { key: 'Referrer-Policy', value: 'no-referrer' },
        { key: 'Content-Security-Policy', value: "default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'" },
      ],
    }]
  },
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
