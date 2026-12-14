import { ref } from 'vue'
import { api } from './api'
import { i18n } from './i18n'
import { shortNo } from './format'
import { toast } from './toast'

// Tells the customer when an order turns READY, whichever page is open: a toast, a chime, a browser
// notification (if they allowed it) and a blinking tab title while the tab is in the background.
// It polls the customer's orders: fast while one waits at the bar, slowly otherwise.
const FAST_MS = 4000
const SLOW_MS = 20000
const WAITING = ['PAID', 'PREPARING']

const seen = new Map() // orderNo -> last status seen
let timer = null
let running = false

export function startOrderAlerts() {
  if (running) return
  running = true
  seen.clear()
  window.addEventListener('pointerdown', unlockAudio, true)
  window.addEventListener('keydown', unlockAudio, true)
  tick(true)
}

export function stopOrderAlerts() {
  running = false
  clearTimeout(timer)
  seen.clear()
  stopTitleBlink()
}

/** After paying: look again shortly and switch to fast polling. */
export function checkOrdersSoon() {
  if (!running) return
  clearTimeout(timer)
  timer = setTimeout(tick, 1500)
}

async function tick(first = false) {
  if (!running) return
  let waiting = false
  try {
    const orders = await api.myOrders()
    for (const o of orders) {
      const before = seen.get(o.orderNo)
      // The first look only learns the statuses, so old ready orders don't ring on page load.
      if (first !== true && before !== 'READY' && o.status === 'READY') announce(o)
      seen.set(o.orderNo, o.status)
      if (WAITING.includes(o.status)) waiting = true
    }
  } catch {
    // An expired session is handled globally (back to login); anything else: try again later.
  }
  if (!running) return
  clearTimeout(timer)
  timer = setTimeout(tick, waiting ? FAST_MS : SLOW_MS)
}

function announce(order) {
  const { t } = i18n.global
  const text = t('order.readyAlert', { no: shortNo(order.orderNo), code: order.pickupCode })
  toast(text, 'success', 12000)
  chime()
  if (notificationState.value === 'granted') {
    try {
      const n = new Notification(t('order.readyAlertTitle'), { body: text, tag: order.orderNo })
      n.onclick = () => {
        window.focus()
        n.close()
      }
    } catch {
      // Some browsers only allow notifications from a service worker; the toast is enough then.
    }
  }
  blinkTitle(t('order.readyTab'))
}

// ---------------------------------------------------------------- browser notifications

const supported = typeof window !== 'undefined' && 'Notification' in window

/** 'unsupported' | 'default' (not asked yet) | 'granted' | 'denied' */
export const notificationState = ref(supported ? Notification.permission : 'unsupported')

/** Must run from a click: browsers ignore permission requests that no user action started. */
export async function askNotificationPermission() {
  unlockAudio()
  if (!supported) return notificationState.value
  notificationState.value = await Notification.requestPermission()
  return notificationState.value
}

// ---------------------------------------------------------------- chime (Web Audio, no sound file)

let audio = null

// Browsers only start audio after a user gesture, so the context is created on the first click or key.
function unlockAudio() {
  try {
    audio = audio || new (window.AudioContext || window.webkitAudioContext)()
    if (audio.state === 'suspended') audio.resume()
    if (audio.state === 'running') {
      window.removeEventListener('pointerdown', unlockAudio, true)
      window.removeEventListener('keydown', unlockAudio, true)
    }
  } catch {
    audio = null
  }
}

function chime() {
  if (!audio || audio.state !== 'running') return
  const start = audio.currentTime
  // Two rising notes, like a counter bell.
  for (const [freq, at] of [[880, 0], [1318.5, 0.18]]) {
    const osc = audio.createOscillator()
    const gain = audio.createGain()
    osc.type = 'sine'
    osc.frequency.value = freq
    gain.gain.setValueAtTime(0.0001, start + at)
    gain.gain.exponentialRampToValueAtTime(0.25, start + at + 0.02)
    gain.gain.exponentialRampToValueAtTime(0.0001, start + at + 0.6)
    osc.connect(gain).connect(audio.destination)
    osc.start(start + at)
    osc.stop(start + at + 0.65)
  }
}

// ---------------------------------------------------------------- blinking tab title

let blinkTimer = null
let originalTitle = ''

function blinkTitle(text) {
  if (!document.hidden || blinkTimer) return
  originalTitle = document.title
  let on = false
  blinkTimer = setInterval(() => {
    on = !on
    document.title = on ? text : originalTitle
  }, 1000)
  document.addEventListener('visibilitychange', onVisible)
}

function onVisible() {
  if (!document.hidden) stopTitleBlink()
}

function stopTitleBlink() {
  document.removeEventListener('visibilitychange', onVisible)
  if (!blinkTimer) return
  clearInterval(blinkTimer)
  blinkTimer = null
  document.title = originalTitle
}
