const { isIP } = require('node:net')

function clientIp(request, trustedIngress) {
  const peer = request.socket.remoteAddress
  const address = request.headers['x-real-ip']
  return trustedIngress && peer === trustedIngress && typeof address === 'string' && isIP(address)
    ? address : peer
}
module.exports = { clientIp }

// Before Next processes or rewrites the request, replace any client-supplied value.
require('node:diagnostics_channel').channel('http.server.request.start').subscribe(({ request }) => {
  request.headers['x-football-client-ip'] = clientIp(request, process.env.TRUSTED_INGRESS_IP)
})
