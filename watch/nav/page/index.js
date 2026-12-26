import { BasePage } from '@zeppos/zml/base-page'
import { createWidget, widget, align, text_style, prop, setStatusBarVisible } from '@zos/ui'
import {
  setPageBrightTime,
  resetPageBrightTime,
  pauseDropWristScreenOff,
  resetDropWristScreenOff,
} from '@zos/display'
import { Vibrator, VIBRATOR_SCENE_NOTIFICATION, VIBRATOR_SCENE_DURATION } from '@zos/sensor'

const POLL_MS = 1500
const RETRY_MS = 3000
const NEAR_METERS = 60
const MIN_BUZZ_GAP_MS = 8000
const CELL = 2 // the arrow arrives as a 96x96 grid and is drawn at 192x192
const ICON = { x: 99, y: 26, w: 192, h: 192 }

const text = (y, h, size, color, style = text_style.NONE) =>
  createWidget(widget.TEXT, {
    x: 30, y, w: 330, h, color, text_size: size, text: '',
    align_h: align.CENTER_H, align_v: align.CENTER_V, text_style: style,
  })

const UNITS = { m: 1, km: 1000, mi: 1609, miglia: 1609, ft: 0.3048, piedi: 0.3048, yd: 0.9144, iarde: 0.9144 }

// "200 m" -> 200, "1,2 km" -> 1200. Returns null when there is no distance.
function meters(dist) {
  const m = /^\s*(\d+(?:[.,]\d+)?)\s*(km|mi|miglia|ft|piedi|yd|iarde|m)\.?\s*$/i.exec(dist || '')
  return m ? Number(m[1].replace(',', '.')) * UNITS[m[2].toLowerCase()] : null
}

// The instruction without anything that counts down (distances, durations, times),
// so the updates Maps sends every few metres all give the same key.
function turnKey(text) {
  return (text || '')
    .toLowerCase()
    .replace(/\d+(?:[.,]\d+)?\s*(?:km|mi|miles?|miglia|ft|feet|piedi|yd|yards?|iarde|metri|meters?|metres?|m|min|minuti|minutes?|h|hr|ore|ora|sec|s)(?![a-z\u00e0-\u00ff])/g, '')
    .replace(/\d{1,2}[:.]\d{2}/g, '')
    .replace(/[\s.,;:()\u00b7\u2022\u2013\u2014-]+/g, ' ')
    .trim()
}

Page(
  BasePage({
    state: {},

    build() {
      this.alive = true
      this.version = 0
      this.iconId = ''
      this.lastKey = null
      this.lastMeters = null
      this.lastBuzz = 0
      this.nearDone = false
      this.fails = 0
      this.vibrator = new Vibrator()

      this.canvas = createWidget(widget.CANVAS, ICON)
      this.dist = text(222, 66, 56, 0xffffff)
      this.instr = text(290, 92, 32, 0xffffff, text_style.WRAP)
      this.eta = text(386, 40, 24, 0x7fd18b)

      this.message('Connecting...')

      setStatusBarVisible(false)
      setPageBrightTime({ brightTime: 2147483000 })
      pauseDropWristScreenOff({ duration: 0 })
      this.poll()
    },

    poll() {
      this.request({ method: 'nav', params: { v: this.version, icon: this.iconId } }, { timeout: 6000 })
        .then((data) => {
          if (!this.alive) return
          this.handle(data)
          this.next(POLL_MS)
        })
        .catch(() => {
          if (!this.alive) return
          if (++this.fails >= 2) this.stale('Check Bluetooth and the Zepp app', 'No link')
          this.next(RETRY_MS)
        })
    },

    next(ms) {
      this.timer = setTimeout(() => this.poll(), ms)
    },

    handle(data) {
      if (!data || data.err) {
        if (++this.fails >= 2) this.stale('Open Bip 6 Companion on your phone', 'Setup')
        return
      }
      this.fails = 0
      if (data.same) return
      this.version = data.v
      if (data.access === 'off') return this.message('Turn on Notification access', 'Setup', 'in Bip 6 Companion')
      if (data.access === 'wait') return this.message('Starting notification access...', 'Bip Nav', 'Stuck? Turn it off and on')
      if (data.unread) return this.message('Google Maps format not recognised', 'Problem', 'Use Copy diagnostics')
      if (!data.active) return this.message('Start a route in Google Maps', 'Bip Nav', 'Allow Maps notifications')

      this.dist.setProperty(prop.TEXT, data.dist || '')
      this.instr.setProperty(prop.TEXT, data.text || '')
      this.eta.setProperty(prop.TEXT, data.eta || '')
      const iconChanged = data.iconId !== this.iconId
      if (iconChanged) this.drawIcon(data)
      this.alertUser(data, iconChanged)
    },

    // At most two vibrations per turn: one when it is announced, one when it is close.
    alertUser(data, iconChanged) {
      const key = turnKey(data.text)
      const m = meters(data.dist)
      // Same street name but a new arrow only counts if the distance started over.
      const restarted = m !== null && this.lastMeters !== null && m > this.lastMeters
      const newTurn = key !== this.lastKey || (iconChanged && restarted)
      this.lastKey = key
      this.lastMeters = m
      if (newTurn) this.nearDone = false

      const near = m !== null && m <= NEAR_METERS
      if (newTurn && Date.now() - this.lastBuzz >= MIN_BUZZ_GAP_MS) {
        this.lastBuzz = Date.now()
        this.nearDone = near // announced when already close: one vibration is enough
        this.buzz(VIBRATOR_SCENE_NOTIFICATION)
      } else if (near && !this.nearDone) {
        this.lastBuzz = Date.now()
        this.nearDone = true
        this.buzz(VIBRATOR_SCENE_DURATION)
      }
    },

    buzz(mode) {
      this.vibrator.stop()
      this.vibrator.start({ mode })
    },

    clearIcon() {
      this.canvas.clear({ x: 0, y: 0, w: ICON.w, h: ICON.h })
      this.iconId = ''
    },

    // Rectangles encoded in hex: xx yy ww hh, in cells.
    drawRects(hex, color) {
      for (let i = 0; i + 8 <= hex.length; i += 8) {
        const n = (o) => parseInt(hex.substr(i + o, 2), 16) * CELL
        this.canvas.drawRect({ x1: n(0), y1: n(2), x2: n(0) + n(4), y2: n(2) + n(6), color })
      }
    },

    drawIcon(data) {
      this.clearIcon()
      this.drawRects(data.dim || '', 0x5a5a5a)
      this.drawRects(data.icon || '', 0xffffff)
      this.iconId = data.iconId
    },

    // Shown when there is no navigation to display.
    message(msg, title = 'Bip Nav', hint = '') {
      this.clearIcon()
      this.lastKey = null
      this.lastMeters = null
      this.dist.setProperty(prop.TEXT, title)
      this.instr.setProperty(prop.TEXT, msg)
      this.eta.setProperty(prop.TEXT, hint)
    },

    // Connection lost: do not leave old directions on screen.
    stale(msg, title) {
      this.version = 0
      this.message(msg, title)
    },

    onDestroy() {
      this.alive = false
      if (this.timer) clearTimeout(this.timer)
      if (this.vibrator) this.vibrator.stop()
      resetPageBrightTime()
      resetDropWristScreenOff()
    },
  }),
)
