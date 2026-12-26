import { BasePage } from '@zeppos/zml/base-page'
import { createWidget, widget, align, text_style, prop, event, setStatusBarVisible } from '@zos/ui'
import { setPageBrightTime, resetPageBrightTime } from '@zos/display'
import { Vibrator, VIBRATOR_SCENE_SHORT_STRONG, VIBRATOR_SCENE_DURATION, VIBRATOR_SCENE_NOTIFICATION } from '@zos/sensor'

const TIMERS = [0, 3, 10]
const WHITE = 0xffffff
const RED = 0xe53935
const ERRORS = {
  companion: 'Open Bip 6 Companion',
  no_service: 'Turn on Accessibility',
  not_camera: 'Camera is not open',
  screen_off: 'Unlock your phone',
  failed: 'That did not work',
}
const DISC = { center_x: 195, center_y: 162, radius: 70 }

const timerLabel = (s) => (s ? `Timer ${s}s` : 'Timer off')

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
      this.mode = 'photo'
      this.recording = false // best guess: the phone does not report it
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

      this.modeButton = this.button(45, 262, 'Video', () => this.switchMode())
      this.button(200, 262, 'Flip', () => this.command('flip', 'Flipping...', 'Camera flipped'))
      this.timerButton = this.button(45, 340, timerLabel(0), () => this.cycleTimer())
      this.button(200, 340, 'Open', () =>
        this.command('open', 'Opening camera...', 'Ready', () => this.setMode('photo')))
    },

    button(x, y, label, onClick) {
      return createWidget(widget.BUTTON, {
        x, y, w: 145, h: 68, radius: 34, text: label, text_size: 26, color: WHITE,
        normal_color: 0x2b2b2b, press_color: 0x4a4a4a, click_func: onClick,
      })
    },

    relabel(button, x, y, label) {
      button.setProperty(prop.MORE, { x, y, w: 145, h: 68, text: label })
    },

    cycleTimer() {
      if (this.busy) return
      this.timerIndex = (this.timerIndex + 1) % TIMERS.length
      this.relabel(this.timerButton, 45, 340, timerLabel(TIMERS[this.timerIndex]))
    },

    // The button always names the mode it switches to; red means video.
    setMode(mode) {
      this.mode = mode
      this.recording = false
      this.relabel(this.modeButton, 45, 262, mode === 'photo' ? 'Video' : 'Photo')
      this.disc.setProperty(prop.MORE, { ...DISC, color: mode === 'photo' ? WHITE : RED })
    },

    switchMode() {
      const to = this.mode === 'photo' ? 'video' : 'photo'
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
      if (this.mode === 'photo') {
        this.say('Shooting...')
        return this.send('shoot', 'Photo taken')
      }
      const starting = !this.recording
      this.say(starting ? 'Starting...' : 'Stopping...')
      this.send('shoot', starting ? 'Recording' : 'Video saved', () => (this.recording = starting))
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
      this.request({ method }, { timeout: 8000 })
        .then((r) => {
          if (!this.alive) return
          const ok = r && r.ok
          if (ok && onOk) onOk()
          this.done(ok ? null : ERRORS[r && r.err] || ERRORS.failed, okText)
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
      if (this.vibrator) this.vibrator.stop()
      resetPageBrightTime()
    },
  }),
)
