// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 rampower02
// Tests the two watch pages with simulated Zepp APIs and draws them at 390x450.
// Checks logic and layout, not a real watch.   Usage: npm test [image-folder]
const fs = require('fs')
const path = require('path')
const assert = require('assert')
const esbuild = require('esbuild')

const stubs = {
  '@zos/ui': `
    export const widget = { TEXT:'TEXT', CANVAS:'CANVAS', CIRCLE:'CIRCLE', FILL_RECT:'FILL_RECT', BUTTON:'BUTTON' }
    export const align = { CENTER_H:0, CENTER_V:0, TOP:1 }
    export const text_style = { NONE:0, WRAP:1 }
    export const prop = { TEXT:'text', MORE:'more', VISIBLE:'visible' }
    export const event = { CLICK_UP:'up' }
    // about 21 characters per line, like the real width at this size
    export const getTextLayout = (t, o) => { const max = 21 * o.rows_max; return { text: t.length > max ? t.slice(0, max - 3) + '...' : t } }
    export const setStatusBarVisible = () => {}
    export const createWidget = (type, o) => {
      const w = { type, o: { ...o }, rects: [], on: {},
        setProperty(p, v) { if (p === 'visible') w.hidden = !v; else p === 'more' ? Object.assign(w.o, v) : (w.o[p] = v) },
        addEventListener(e, f) { w.on[e] = f }, clear() { w.rects = [] }, drawRect(r) { w.rects.push(r) } }
      globalThis.H.widgets.push(w); return w }`,
  '@zos/display': `const f = () => 0; export { f as setPageBrightTime, f as resetPageBrightTime, f as pauseDropWristScreenOff, f as resetDropWristScreenOff }`,
  '@zos/sensor': `
    export const VIBRATOR_SCENE_NOTIFICATION='notify', VIBRATOR_SCENE_DURATION='long', VIBRATOR_SCENE_SHORT_STRONG='tick'
    export class Vibrator { start(o) { globalThis.H.buzz.push(o.mode) } stop() {} }`,
  '@zos/storage': `export class LocalStorage {
    getItem(k, d) { return k in globalThis.STORE ? globalThis.STORE[k] : d } setItem(k, v) { globalThis.STORE[k] = v } }`,
  '@zeppos/zml/base-page': `export const BasePage = (o) => o`,
}

globalThis.STORE = {}

function load(app) {
  const out = esbuild.buildSync({
    entryPoints: [path.join(__dirname, '..', app, 'page/index.js')], bundle: true, write: false, format: 'iife',
    alias: Object.fromEntries(Object.entries(stubs).map(([k, v]) => {
      const f = path.join(require('os').tmpdir(), 'stub-' + k.replace(/\W/g, '_') + '.js')
      fs.writeFileSync(f, v)
      return [k, f]
    })),
  }).outputFiles[0].text
  const H = (globalThis.H = { widgets: [], buzz: [], timers: [], calls: [], reply: {} })
  let page
  new Function('Page', 'setTimeout', 'clearTimeout', out)(
    (p) => (page = p),
    (fn, ms) => H.timers.push({ fn, ms }),
    (id) => { if (H.timers[id - 1]) H.timers[id - 1].fn = null },
  )
  page.request = (r) => { H.calls.push(r); return H.reply instanceof Error ? Promise.reject(H.reply) : Promise.resolve(H.reply) }
  return { page, H }
}
const settle = () => new Promise((r) => setImmediate(r))
const texts = (H) => H.widgets.filter((w) => w.type === 'TEXT').map((w) => w.o.text)
const run = async (H, match) => {
  const i = H.timers.findLastIndex((t) => t.fn && match(t.ms))
  const [t] = [H.timers[i]]
  const fn = t.fn
  t.fn = null
  fn(); await settle()
}
const tick = (H) => run(H, (ms) => ms !== 2500 && ms !== 3500)
const poll = (H) => run(H, (ms) => ms === 2500) // camera state check

async function testNav(shots) {
  const { page, H } = load('nav')
  const icon = process.env.ICON ? JSON.parse(fs.readFileSync(process.env.ICON)) : { icon: '00001010', dim: '', iconId: 'a' }
  const button = (i) => H.widgets.filter((w) => w.type === 'BUTTON')[i]
  const stop = () => button(0), maps = () => button(1), voice = () => button(2)
  const hint = () => H.widgets.filter((w) => w.type === 'TEXT')[3].o
  const shot = (name) => shots.push([name, snap(H)])
  H.reply = { v: 1, access: 'on', maps: 'on', active: false }
  page.build(); await settle()
  assert.match(texts(H)[1], /Start a route/)
  assert.equal(hint().text, 'Notifications from Maps allowed'); assert.equal(hint().color, 0x7fd18b)
  assert.ok(stop().hidden)
  assert.ok(!maps().hidden && !voice().hidden); assert.equal(voice().o.text, 'Voice off')
  shot('nav-idle')
  maps().o.click_func(); await settle(); assert.equal(H.calls.at(-1).method, 'maps')
  voice().o.click_func(); assert.equal(voice().o.text, 'Voice on')
  assert.equal(globalThis.STORE.voice, true) // remembered for next time
  H.reply = { err: 'no_mic' }; maps().o.click_func(); maps().o.click_func(); await settle()
  assert.equal(H.calls.filter((c) => c.method === 'voice').length, 1) // double tap, one request
  assert.match(hint().text, /microphone was not found/)
  H.reply = { v: 7, access: 'on', maps: 'on', active: false, front: true }; await tick(H)
  assert.ok(maps().hidden && voice().hidden) // Maps already on screen
  H.buzz.length = 0
  H.reply = { v: 8, access: 'on', maps: 'off', active: false }; await tick(H)
  assert.equal(hint().text, 'Must allow notifications from Maps'); assert.equal(hint().color, 0xff5a52)
  shot('nav-blocked')
  for (const [r, title] of [[{ access: 'off' }, 'Setup'], [{ access: 'on', unread: true }, 'Problem']]) {
    H.reply = { v: 9, active: false, ...r }; await tick(H)
    assert.equal(texts(H)[0], title)
  }
  const long = 'Turn right onto Via Giuseppe Garibaldi towards the city centre and the railway station'
  H.reply = { v: 2, access: 'on', active: true, stop: true, front: true, limit: 50, dist: '200 m', text: long, eta: '12 min · 3,4 km · 10:30', ...icon }
  await tick(H)
  assert.equal(texts(H)[0], '200 m'); assert.match(texts(H)[1], /^Turn right.*\.\.\.$/); assert.equal(texts(H)[3], '')
  assert.equal(texts(H)[4], '50')
  assert.deepEqual(H.buzz, ['notify'])
  assert.ok(H.widgets[0].rects.length > 0)
  assert.ok(maps().hidden)
  shot('nav')
  H.reply = { v: 2, same: 1 }; await tick(H)
  assert.deepEqual(H.calls.at(-1).params, { v: 2, icon: icon.iconId })
  const near = (v, dist) => ({ v, access: 'on', active: true, stop: true, dist, text: long, eta: '11 min · 3,3 km · 10:30', iconId: icon.iconId })
  H.reply = near(3, '50 m'); await tick(H)
  assert.ok(H.widgets.filter((w) => w.type === 'CIRCLE').every((w) => w.hidden)) // limit gone: no old sign
  H.reply = near(4, '30 m'); await tick(H)
  assert.deepEqual(H.buzz, ['notify', 'long']) // the near alert comes only once
  assert.ok(H.widgets[0].rects.length > 0) // same arrow, not erased
  // Route running with Maps in the background: button next to Stop, never with voice.
  assert.ok(!maps().hidden && voice().hidden); assert.ok(maps().o.x >= stop().o.x + stop().o.w)
  shot('nav-background')
  const reply = H.reply; H.reply = { ok: true }
  maps().o.click_func(); await settle(); assert.equal(H.calls.at(-1).method, 'maps')
  H.reply = reply; await tick(H)
  // Stop: the first tap only asks, and the question expires.
  const calls = () => H.calls.filter((c) => c.method === 'stop').length
  stop().o.click_func(); assert.equal(stop().o.text, 'Sure?')
  await run(H, (ms) => ms === 3500); assert.equal(stop().o.text, 'Stop'); assert.equal(calls(), 0)
  H.reply = { err: 'no_stop' }
  stop().o.click_func(); stop().o.click_func(); await settle()
  assert.equal(calls(), 1); assert.equal(texts(H)[2], 'Could not stop it')
  H.reply = new Error('x'); await tick(H)
  assert.equal(texts(H)[0], '30 m')
  await tick(H)
  assert.match(texts(H)[1], /Bluetooth/); assert.ok(stop().hidden)
  assert.equal(H.widgets[0].rects.length, 0)
  H.reply = { ...near(4, '20 m'), icon: icon.icon, dim: icon.dim }; await tick(H)
  assert.equal(H.calls.at(-1).params.v, 0) // asks for everything again after reconnecting
  assert.equal(texts(H)[0], '20 m')
  H.reply = { err: 'companion' }; await tick(H); await tick(H)
  assert.match(texts(H)[1], /Companion/)
  page.onDestroy()
}

const snap = (H) => H.widgets.map((w) => ({ ...w, o: { ...w.o }, rects: [...w.rects] }))

// A whole drive: many small updates, few vibrations.
async function testVibration() {
  const { page, H } = load('nav')
  let now = 1e12, v = 1
  const realNow = Date.now
  Date.now = () => now
  const go = async (dist, text, iconId) => {
    now += 1500
    H.reply = { v: ++v, access: 'on', active: true, dist, text, eta: `${v} min`, iconId, icon: '00001010', dim: '' }
    await tick(H)
  }
  H.reply = { v: 1, access: 'on', active: false }
  page.build(); await settle()
  for (let d = 500; d >= 10; d -= 10) await go(`${d} m`, 'Via Roma', 'right')
  assert.deepEqual(H.buzz, ['notify', 'long'])
  // Distance and time inside the text, arrow flickering: still the same turn.
  H.buzz.length = 0
  for (let d = 900; d >= 100; d -= 10) await go('', `Tra ${d} m svolta a sinistra (${Math.ceil(d / 80)} min)`, d % 20 ? 'a' : 'b')
  assert.deepEqual(H.buzz, ['notify'])
  // Same street, new arrow, distance starts over: a new turn.
  H.buzz.length = 0
  await go('1,2 km', 'Via Milano', 'left')
  for (let k = 0; k < 9; k++) await go('100 m', 'Via Milano', 'left')
  await go('300 m', 'Via Milano', 'right')
  assert.deepEqual(H.buzz, ['notify', 'notify'])
  // Text flipping back and forth is limited by the minimum gap.
  H.buzz.length = 0
  for (let k = 0; k < 16; k++) await go('300 m', k % 2 ? 'Rerouting' : 'Via Torino', 'left')
  assert.ok(H.buzz.length <= 4, String(H.buzz.length))
  page.onDestroy(); Date.now = realNow
}

async function testCamera(shots) {
  const { page, H } = load('camera')
  page.build()
  shots.push(['camera', snap(H)])
  const disc = H.widgets.find((w) => w.type === 'FILL_RECT').on.up
  const [photo, video, flip, timer, open] = H.widgets.filter((w) => w.type === 'BUTTON')
  const click = async (b) => { b.o.click_func(); await settle() }
  const last = () => H.calls.at(-1).method
  const green = () => [photo, video].filter((b) => b.o.color === 0x5fdc83).map((b) => b.o.text).join()
  H.reply = { ok: true }
  disc(); disc(); await settle()
  assert.deepEqual(H.calls.map((c) => c.method), ['shoot']) // double tap, one photo
  assert.equal(texts(H)[0], 'Shutter pressed') // mode not known yet
  await click(photo); assert.equal(last(), 'photo'); assert.equal(green(), 'Photo')
  disc(); await settle(); assert.equal(texts(H)[0], 'Photo taken')
  await click(flip); assert.equal(last(), 'flip')
  H.reply = { err: 'not_camera' }; await click(video)
  assert.equal(texts(H)[0], 'Camera is not open'); assert.equal(green(), 'Photo')
  H.reply = { ok: true }; await click(video)
  assert.equal(last(), 'video'); assert.equal(green(), 'Video')
  await click(timer); assert.equal(timer.o.text, '3 s')
  const n = H.calls.length
  disc(); await tick(H); await tick(H)
  assert.equal(H.calls.length, n)
  shots.push(['camera-video-timer', snap(H)])
  await tick(H)
  assert.equal(H.calls.length, n + 1); assert.equal(texts(H)[0], 'Recording')
  shots.push(['camera-recording', snap(H)])
  await click(flip); assert.equal(H.calls.length, n + 1) // warns first while recording
  disc(); await settle() // stops at once, without the timer
  assert.equal(H.calls.length, n + 2); assert.equal(texts(H)[0], 'Video saved')
  await click(photo); assert.equal(last(), 'photo'); assert.equal(green(), 'Photo')
  await click(photo); assert.equal(last(), 'photo') // pressing the current mode again is still sent
  disc(); disc(); await settle()
  assert.equal(texts(H)[0], 'Cancelled')
  // Camera closed, then reopened in its last mode: the watch follows.
  H.reply = { err: 'not_camera' }; await poll(H)
  assert.equal(last(), 'state'); assert.equal(green(), '')
  H.reply = { ok: true, mode: 'video', recording: false }; await poll(H)
  assert.equal(green(), 'Video')
  H.reply = { ok: true }; await poll(H)
  assert.equal(green(), 'Video') // phone cannot tell: keep the last known mode
  H.reply = { ok: true, mode: 'photo' }; await click(open)
  assert.equal(green(), 'Photo')
  H.reply = { err: 'no_service' }; await poll(H)
  assert.equal(texts(H)[0], 'Setup: turn on Accessibility')
  H.reply = { ok: true }; await poll(H)
  assert.equal(texts(H)[0], 'Ready')
  page.onDestroy()
}

async function render(shots, dir) {
  const { chromium } = require('playwright')
  const css = (c) => '#' + c.toString(16).padStart(6, '0')
  const browser = await chromium.launch()
  const tab = await browser.newPage({ viewport: { width: 390, height: 450 }, deviceScaleFactor: 2 })
  for (const [name, widgets] of shots) {
    const html = widgets.filter((w) => !w.hidden).map(({ type, o, rects }) => {
      const box = `position:absolute;left:${o.x}px;top:${o.y}px;width:${o.w}px;height:${o.h}px;`
      if (type === 'CIRCLE') return `<div style="position:absolute;left:${o.center_x - o.radius}px;top:${o.center_y - o.radius}px;width:${2 * o.radius}px;height:${2 * o.radius}px;border-radius:50%;background:${css(o.color)}"></div>`
      if (type === 'CANVAS') return `<svg style="${box}" shape-rendering="crispEdges">${rects.map((r) => `<rect x="${r.x1}" y="${r.y1}" width="${r.x2 - r.x1}" height="${r.y2 - r.y1}" fill="${css(r.color)}"/>`).join('')}</svg>`
      if (type === 'FILL_RECT') return ''
      const bg = type === 'BUTTON' ? `background:${css(o.normal_color)};border-radius:${o.radius}px;` : ''
      return `<div style="${box}${bg}color:${css(o.color)};font-size:${o.text_size}px;overflow:hidden;display:flex;align-items:${o.align_v ? 'start' : 'center'};justify-content:center;text-align:center;line-height:1.2">${o.text}</div>`
    }).join('')
    await tab.setContent(`<body style="margin:0;background:#444"><div style="position:relative;width:390px;height:450px;background:#000;border-radius:86px;overflow:hidden;font-family:sans-serif">${html}</div>`)
    await tab.screenshot({ path: path.join(dir, name + '.png') })
  }
  await browser.close()
}

;(async () => {
  const shots = []
  await testNav(shots)
  await testVibration()
  await testCamera(shots)
  console.log('OK watch pages')
  if (process.argv[2]) await render(shots, process.argv[2])
})().catch((e) => { console.error(e); process.exit(1) })
