import { BaseSideService } from '@zeppos/zml/base-side'

// Runs inside the Zepp app on the phone and talks to the companion app on that same phone.
const BASE = 'http://127.0.0.1:29871'
const HEADERS = { 'X-Bip-Key': 'bip6' }

async function readNav({ v = 0, icon = '' }) {
  const res = await fetch({
    url: `${BASE}/nav?v=${v}&icon=${encodeURIComponent(icon)}`,
    method: 'GET',
    headers: HEADERS,
  })
  return typeof res.body === 'string' ? JSON.parse(res.body) : res.body
}

AppSideService(
  BaseSideService({
    onInit() {},
    onRun() {},
    onDestroy() {},
    onRequest(req, reply) {
      if (req.method !== 'nav') return
      readNav(req.params || {})
        .then((data) => reply(null, data))
        .catch(() => reply(null, { err: 'companion' }))
    },
  }),
)
