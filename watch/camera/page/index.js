// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 rampower02
import { BasePage } from '@zeppos/zml/base-page'
import { createWidget, widget, align, text_style, prop, event, setStatusBarVisible } from '@zos/ui'
import { setPageBrightTime, resetPageBrightTime } from '@zos/display'
import { Vibrator, VIBRATOR_SCENE_SHORT_STRONG, VIBRATOR_SCENE_DURATION, VIBRATOR_SCENE_NOTIFICATION } from '@zos/sensor'

const TIMERS = [0, 3, 10]
const STATE_MS = 2500
const WHITE = 0xffffff
const RED = 0xe53935
const GREEN = 0x5fdc83
const PHOTO = { x: 45, y: 262, w: 145, h: 66 }
const VIDEO = { x: 200, y: 262, w: 145, h: 66 }
const TIMER = { x: 147, y: 340, w: 96, h: 66 }
const ERRORS = {
  companion: 'Setup: open Bip 6 Companion',
  no_service: 'Setup: turn on Accessibility',
  not_camera: 'Camera is not open',
  check_phone: 'Check your phone',
  screen_off: 'Unlock your phone',
  failed: 'That did not work',
}
const DISC = { center_x: 195, center_y: 162, radius: 70 }

const timerLabel = (s) => (s ? `${s} s` : 'Timer')

Page(
  BasePage({
    state: {},

    build() {
      setStatusBarVisible(false)
      setPageBrightTime({ brightTime: 300000 })
      this.alive = true
      this.busy = false
      this.timerIndex = 0
      this.left = 0
      this.mode = null // unknown until chosen here or recognised on the phone
      this.recording = false // corrected by the phone when it can tell
      this.problem = null
      this.warned = false
      this.vibrator = new Vibrator()

      this.status = createWidget(widget.TEXT, {
        x: 50, y: 16, w: 290, h: 56, color: WHITE, text_size: 26, text: 'Ready',
        align_h: align.CENTER_H, align_v: align.CENTER_V, text_style: text_style.WRAP,
      })
      createWidget(widget.CIRCLE, { center_x: 195, center_y: 162, radius: 86, color: WHITE })
      createWidget(widget.CIRCLE, { center_x: 195, center_y: 162, radius: 79, color: 0x000000 })
      this.disc = createWidget(widget.CIRCLE, { ...DISC, color: WHITE })
      this.count = createWidget(widget.TEXT, {
        x: 125, y: 117, w: 140, h: 90, color: 0x000000, text_size: 70, text: '',
        align_h: align.CENTER_H, align_v: align.CENTER_V,
      })
      // Transparent area over the disc, so a tap works anywhere on it.
      createWidget(widget.FILL_RECT, { x: 109, y: 76, w: 172, h: 172, radius: 86, color: 0, alpha: 0 })
        .addEventListener(event.CLICK_UP, () => this.press())

      this.photoButton = this.button(PHOTO, 'Photo', () => this.switchMode('photo'))
      this.videoButton = this.button(VIDEO, 'Video', () => this.switchMode('video'))
      this.button({ x: 45, y: 340, w: 96, h: 66 }, 'Flip', () => this.command('flip', 'Flipping...', 'Camera flipped'))
      this.timerButton = this.button(TIMER, timerLabel(0), () => this.cycleTimer())
      this.button({ x: 249, y: 340, w: 96, h: 66 }, 'Open', () =>
        this.command('open', 'Opening camera...', 'Ready'))
      this.watchState()
    },

    button(place, label, onClick) {
      return createWidget(widget.BUTTON, {
        ...place, radius: 33, text: label, text_size: 26, color: WHITE,
        normal_color: 0x2b2b2b, press_color: 0x4a4a4a, click_func: onClick,
      })
    },

    relabel(button, place, label, color = WHITE) {
      button.setProperty(prop.MORE, { ...place, text: label, color })
    },

    cycleTimer() {
      if (this.busy) return
      this.timerIndex = (this.timerIndex + 1) % TIMERS.length
      this.relabel(this.timerButton, TIMER, timerLabel(TIMERS[this.timerIndex]))
    },

    // Follows the phone: mode changed there, camera closed, or setup missing.
    watchState() {
      this.stateTimer = setTimeout(() => {
        if (!this.alive) return
        if (this.busy) return this.watchState()
        this.request({ method: 'state' }, { timeout: 5000 })
          .then((r) => this.alive && !this.busy && this.follow(r))
          .catch(() => this.alive && !this.busy && this.showProblem('Phone not reachable'))
          .then(() => this.alive && this.watchState())
      }, STATE_MS)
    },

    follow(r) {
      this.adopt(r)
      // Closed: it may come back in any mode.
      if (r && r.err === 'not_camera') this.setMode(null)
      this.showProblem(r && r.ok ? null : ERRORS[r && r.err] || ERRORS.failed)
    },

    // Only writes when something changes, so results like "Photo taken" stay visible.
    showProblem(problem) {
      if (problem === this.problem) return
      this.problem = problem
      this.say(problem || 'Ready')
    },

    // Mode and recording as seen on the phone; missing when it cannot tell.
    adopt(r) {
      if (!r) return
      if (r.mode && r.mode !== this.mode) this.setMode(r.mode)
      if (typeof r.recording === 'boolean') this.recording = r.recording
    },

    // The current mode is green; both buttons always work, whatever the watch believes.
    setMode(mode) {
      if (mode === this.mode) return
      this.mode = mode
      this.recording = false
      this.relabel(this.photoButton, PHOTO, 'Photo', mode === 'photo' ? GREEN : WHITE)
      this.relabel(this.videoButton, VIDEO, 'Video', mode === 'video' ? GREEN : WHITE)
      this.disc.setProperty(prop.MORE, { ...DISC, color: mode === 'video' ? RED : WHITE })
    },

    switchMode(to) {
      this.command(to, 'Switching...', to === 'video' ? 'Video mode' : 'Photo mode', () => this.setMode(to))
    },

    say(msg) {
      this.status.setProperty(prop.TEXT, msg)
    },

    buzz(mode) {
      this.vibrator.stop()
      this.vibrator.start({ mode })
    },

    // One tap starts; a second tap during the countdown cancels.
    press() {
      if (this.left > 0) {
        clearTimeout(this.tickTimer)
        this.left = 0
        this.busy = false
        this.count.setProperty(prop.TEXT, '')
        this.say('Cancelled')
        return
      }
      if (this.busy) return
      this.busy = true
      this.warned = false
      const seconds = this.recording ? 0 : TIMERS[this.timerIndex] // never delay a stop
      if (!seconds) return this.shoot()
      this.left = seconds
      this.say('Tap to cancel')
      this.tick()
    },

    tick() {
      if (!this.alive) return
      if (this.left <= 0) {
        this.count.setProperty(prop.TEXT, '')
        return this.shoot()
      }
      this.count.setProperty(prop.TEXT, String(this.left))
      this.buzz(VIBRATOR_SCENE_SHORT_STRONG)
      this.tickTimer = setTimeout(() => {
        this.left -= 1
        this.tick()
      }, 1000)
    },

    shoot() {
      this.say(this.mode !== 'video' ? 'Shooting...' : this.recording ? 'Stopping...' : 'Starting...')
      // The reply describes the camera just before the tap, so the message is right
      // even if the mode was changed on the phone.
      this.send('shoot', () => {
        if (!this.mode) return 'Shutter pressed'
        if (this.mode === 'photo') return 'Photo taken'
        this.recording = !this.recording
        return this.recording ? 'Recording' : 'Video saved'
      })
    },

    command(method, doing, okText, onOk) {
      if (this.busy) return
      // Leaving video could cut a recording short, so ask for a second tap.
      if (this.recording && !this.warned) {
        this.warned = true
        return this.say('Recording! Tap again to go on')
      }
      this.warned = false
      this.busy = true
      this.say(doing)
      this.send(method, okText, onOk)
    },

    send(method, okText, onOk) {
      this.request({ method }, { timeout: 12000 })
        .then((r) => {
          if (!this.alive) return
          const ok = r && r.ok
          this.adopt(r)
          if (ok && onOk) onOk()
          const done = ok && typeof okText === 'function' ? okText() : okText
          this.problem = null
          this.done(ok ? null : ERRORS[r && r.err] || ERRORS.failed, done)
        })
        .catch(() => this.done('Phone not reachable'))
    },

    done(error, okText) {
      if (!this.alive) return
      this.busy = false
      this.say(error || okText)
      this.buzz(error ? VIBRATOR_SCENE_DURATION : VIBRATOR_SCENE_NOTIFICATION)
    },

    onDestroy() {
      this.alive = false
      if (this.tickTimer) clearTimeout(this.tickTimer)
      if (this.stateTimer) clearTimeout(this.stateTimer)
      if (this.vibrator) this.vibrator.stop()
      resetPageBrightTime()
    },
  }),
)
