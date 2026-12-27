// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 rampower02
import { BasePage } from '@zeppos/zml/base-page'
import { createWidget, widget, align, text_style, prop, getTextLayout, setStatusBarVisible } from '@zos/ui'
import {
  setPageBrightTime,
  resetPageBrightTime,
  pauseDropWristScreenOff,
  resetDropWristScreenOff,
} from '@zos/display'
import { LocalStorage } from '@zos/storage'
import { Vibrator, VIBRATOR_SCENE_NOTIFICATION, VIBRATOR_SCENE_DURATION } from '@zos/sensor'

const POLL_MS = 1500
const RETRY_MS = 3000
const NEAR_METERS = 60
const CONFIRM_MS = 3500
const MIN_BUZZ_GAP_MS = 8000
const CELL = 2 // the arrow arrives as a 60x60 grid and is drawn at 120x120
const ICON = { x: 135, y: 28, w: 120, h: 120 }
const INSTR = { size: 30, w: 330, rows: 3 }
const STOP = { x: 115, y: 386, w: 160, h: 48 }
const STOP_LEFT = { x: 45, y: 386, w: 145, h: 48 } // when the Maps button is next to it
const MAPS_RIGHT = { x: 200, y: 386, w: 145, h: 48 }
const MAPS_IDLE = { x: 28, y: 298, w: 180, h: 54 }
const VOICE = { x: 218, y: 298, w: 144, h: 54 }
const HINT = { x: 30, y: 362, w: 330, h: 64 }
const ERRORS = {
  companion: 'Open Bip 6 Companion',
  no_service: 'Turn on Accessibility in Bip 6 Companion',
  screen_off: 'Unlock your phone first',
  check_phone: 'Check your phone: is it locked?',
  no_maps: 'Google Maps is not installed',
  no_mic: 'Maps is open, but the microphone was not found',
}
const GREEN = 0x7fd18b
const RED = 0xff5a52

const text = (y, h, size, color, extra) =>
  createWidget(widget.TEXT, {
    x: 30, y, w: 330, h, color, text_size: size, text: '',
    align_h: align.CENTER_H, align_v: align.CENTER_V, text_style: text_style.NONE, ...extra,
  })

const button = (place, label, onClick) =>
  createWidget(widget.BUTTON, {
    ...place, radius: 24, text: label, text_size: 26, color: 0xffffff,
    normal_color: 0x2b2b2b, press_color: 0x4a4a4a, click_func: onClick,
  })

// At most three lines; anything longer ends with an ellipsis instead of being cut.
function fit(msg) {
  const r = getTextLayout(msg, { text_size: INSTR.size, text_width: INSTR.w, wrapped: 1, rows_max: INSTR.rows })
  return r && r.text ? r.text : msg
}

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
      this.dist = text(152, 62, 52, 0xffffff)
      this.instr = text(216, 126, INSTR.size, 0xffffff, { align_v: align.TOP, text_style: text_style.WRAP })
      this.eta = text(346, 34, 23, GREEN)
      this.hint = text(HINT.y, HINT.h, 24, GREEN, { align_v: align.TOP, text_style: text_style.WRAP })
      this.sign = [
        createWidget(widget.CIRCLE, { center_x: 306, center_y: 90, radius: 38, color: 0xd8232a }),
        createWidget(widget.CIRCLE, { center_x: 306, center_y: 90, radius: 30, color: 0xffffff }),
        createWidget(widget.TEXT, {
          x: 268, y: 66, w: 76, h: 48, color: 0x000000, text_size: 34, text: '',
          align_h: align.CENTER_H, align_v: align.CENTER_V,
        }),
      ]
      this.storage = new LocalStorage()
      this.voice = this.storage.getItem('voice', false) === true
      this.stopPlace = STOP
      this.stopButton = button(STOP, 'Stop', () => this.stopNavigation())
      this.mapsButton = button(MAPS_IDLE, 'Open Maps', () => this.openMaps())
      this.voiceButton = button(VOICE, '', () => this.setVoice(!this.voice))
      this.setVoice(this.voice)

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
      if (data.access === 'off') return this.message('Turn on Notification access', 'Setup', 'in Bip 6 Companion', RED)
      if (data.access === 'wait') return this.message('Starting notification access...', 'Bip Nav', 'Stuck? Turn it off and on')
      if (data.unread) return this.message('Google Maps format not recognised', 'Problem', 'Use Copy diagnostics', RED)
      if (!data.active) {
        if (data.maps === 'off') this.message('Start a route in Google Maps', 'Bip Nav', 'Must allow notifications from Maps', RED)
        else this.message('Start a route in Google Maps', 'Bip Nav', 'Notifications from Maps allowed', GREEN)
        this.showMaps(data.front ? null : 'idle')
        return
      }

      this.dist.setProperty(prop.TEXT, data.dist || '')
      this.instr.setProperty(prop.TEXT, fit(data.text || ''))
      this.eta.setProperty(prop.TEXT, data.eta || '')
      this.hint.setProperty(prop.TEXT, '')
      this.showSign(data.limit)
      const place = data.front ? STOP : STOP_LEFT
      if (place !== this.stopPlace) {
        this.stopPlace = place
        this.labelStop(this.confirming)
      }
      this.stopButton.setProperty(prop.VISIBLE, !!data.stop)
      this.showMaps(data.front ? null : 'route')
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

    showSign(limit) {
      this.sign[2].setProperty(prop.TEXT, limit ? String(limit) : '')
      this.sign.forEach((w) => w.setProperty(prop.VISIBLE, !!limit))
    },

    // Google Maps is not on the phone's screen: offer to open it. The voice switch
    // only makes sense before a route.
    showMaps(where) {
      if (where) {
        const idle = where === 'idle'
        this.mapsButton.setProperty(prop.MORE, { ...(idle ? MAPS_IDLE : MAPS_RIGHT), text: idle ? 'Open Maps' : 'Maps' })
      }
      this.mapsPlace = where
      this.mapsButton.setProperty(prop.VISIBLE, !!where)
      this.voiceButton.setProperty(prop.VISIBLE, where === 'idle')
    },

    setVoice(on) {
      this.voice = on
      this.storage.setItem('voice', on)
      this.voiceButton.setProperty(prop.MORE, { ...VOICE, text: on ? 'Voice on' : 'Voice off', color: on ? GREEN : 0xffffff })
    },

    openMaps() {
      if (this.opening) return
      this.opening = true
      const idle = this.mapsPlace === 'idle'
      const say = (msg, color) =>
        idle
          ? this.hint.setProperty(prop.MORE, { ...HINT, text: msg, color })
          : this.eta.setProperty(prop.TEXT, msg)
      const failed = (msg) => {
        this.opening = false
        if (!this.alive) return
        // A route may have started, or the screen changed, while waiting.
        if ((this.mapsPlace === 'idle') === idle) say(msg, RED)
        this.buzz(VIBRATOR_SCENE_DURATION)
      }
      say('Opening Maps...', 0xffffff)
      this.request({ method: idle && this.voice ? 'voice' : 'maps' }, { timeout: 12000 })
        .then((r) => {
          if (!r || !r.ok) return failed(ERRORS[r && r.err] || 'Could not open Maps')
          this.opening = false
          this.version = 0 // redraw with the current state
        })
        .catch(() => failed('Phone not reachable'))
    },

    // Two taps, so a brush of the sleeve does not end the route.
    stopNavigation() {
      clearTimeout(this.confirmTimer)
      if (!this.confirming) {
        this.labelStop(true)
        this.confirmTimer = setTimeout(() => this.alive && this.labelStop(false), CONFIRM_MS)
        return
      }
      this.labelStop(false)
      this.eta.setProperty(prop.TEXT, 'Stopping...')
      this.request({ method: 'stop' }, { timeout: 6000 })
        .then((r) => this.alive && !(r && r.ok) && this.eta.setProperty(prop.TEXT, 'Could not stop it'))
        .catch(() => this.alive && this.eta.setProperty(prop.TEXT, 'Phone not reachable'))
    },

    labelStop(confirming) {
      this.confirming = confirming
      this.stopButton.setProperty(prop.MORE, {
        ...this.stopPlace, text: confirming ? 'Sure?' : 'Stop', color: confirming ? RED : 0xffffff,
      })
    },

    // Shown when there is no navigation to display.
    message(msg, title = 'Bip Nav', hint = '', color = GREEN) {
      this.clearIcon()
      this.lastKey = null
      this.lastMeters = null
      clearTimeout(this.confirmTimer)
      this.showSign(0)
      this.showMaps(null)
      this.labelStop(false)
      this.stopButton.setProperty(prop.VISIBLE, false)
      this.dist.setProperty(prop.TEXT, title)
      this.instr.setProperty(prop.TEXT, msg)
      this.eta.setProperty(prop.TEXT, '')
      this.hint.setProperty(prop.MORE, { ...HINT, text: hint, color })
    },

    // Connection lost: do not leave old directions on screen.
    stale(msg, title) {
      this.version = 0
      this.message(msg, title, '', RED)
    },

    onDestroy() {
      this.alive = false
      if (this.timer) clearTimeout(this.timer)
      clearTimeout(this.confirmTimer)
      if (this.vibrator) this.vibrator.stop()
      resetPageBrightTime()
      resetDropWristScreenOff()
    },
  }),
)
