// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 rampower02
import { BaseSideService } from '@zeppos/zml/base-side'

// Runs inside the Zepp app on the phone and talks to the companion app on that same phone.
const BASE = 'http://127.0.0.1:29871'
const HEADERS = { 'X-Watch-Key': 'bip6' }

async function get(path) {
  const res = await fetch({ url: BASE + path, method: 'GET', headers: HEADERS })
  return typeof res.body === 'string' ? JSON.parse(res.body) : res.body
}

AppSideService(
  BaseSideService({
    onInit() {},
    onRun() {},
    onDestroy() {},
    onRequest(req, reply) {
      const { v = 0, icon = '' } = req.params || {}
      const path = { nav: `/nav?v=${v}&icon=${encodeURIComponent(icon)}`, stop: '/stop', maps: '/maps', voice: '/maps?voice=1' }[req.method]
      if (!path) return
      get(path)
        .then((data) => reply(null, data))
        .catch(() => reply(null, { err: 'companion' }))
    },
  }),
)
