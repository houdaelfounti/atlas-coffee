import { loc, localeTag } from './i18n'

export function money(value) {
  const n = Number(value ?? 0)
  return `¥${n.toFixed(2)}`
}

/** Whole amounts without decimals ("¥50", "¥2,000"), others like money(): for prices people pick, not pay. */
export function yuan(value) {
  const n = Number(value ?? 0)
  return Number.isInteger(n) ? `¥${n.toLocaleString('en-US')}` : money(n)
}

/** Surcharge of an option, e.g. "+¥4"; empty when it is free. */
export function surcharge(value) {
  const n = Number(value ?? 0)
  if (!n) return ''
  return `+¥${Number.isInteger(n) ? n : n.toFixed(2)}`
}

/** The order service sends LocalDateTime without a zone ("2026-12-07T00:12:17"): read as local time. */
export function toDate(value) {
  return value ? new Date(value) : null
}

export function time(value) {
  const d = toDate(value)
  return d ? d.toLocaleTimeString(localeTag(), { hour: '2-digit', minute: '2-digit' }) : ''
}

export function dateTime(value) {
  const d = toDate(value)
  return d ? d.toLocaleString(localeTag(), { month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit' }) : ''
}

/** mm:ss until `deadline`, or null once it has passed. */
export function countdown(deadline, now) {
  const d = toDate(deadline)
  if (!d) return null
  const seconds = Math.floor((d.getTime() - now) / 1000)
  if (seconds <= 0) return null
  const m = Math.floor(seconds / 60)
  const s = String(seconds % 60).padStart(2, '0')
  return `${m}:${s}`
}

/** "08:00–22:00" from the store status, the same in both languages. */
export function storeHours(store) {
  if (!store) return ''
  const hh = (h) => `${String(h).padStart(2, '0')}:00`
  return `${hh(store.openHour)}–${hh(store.closeHour)}`
}

/** Last digits of the long order number, as a barista would call it out. */
export function shortNo(orderNo) {
  return orderNo ? `#${String(orderNo).slice(-6)}` : ''
}

/** Badge colour per order status; the label is translated (status.* messages). */
export const STATUS_TONE = {
  CREATED: 'warn',
  PAID: 'info',
  PREPARING: 'info',
  READY: 'success',
  PICKED_UP: 'muted',
  CANCELLED: 'muted',
  REFUNDED: 'muted',
}

export const ACTIVE_STATUSES = ['CREATED', 'PAID', 'PREPARING', 'READY']

/**
 * "Large / Iced / Oat milk", like the label on the cup. Works for order lines ({ code, name }) and option
 * values. "Nothing added" choices (codes NO_..., e.g. No flavour, No topping) are left off the label.
 */
export function optionsSummary(options = []) {
  return options
    .filter((o) => !String(o.code || '').startsWith('NO_'))
    .map((o) => loc(o.name))
    .filter(Boolean)
    .join(' / ')
}

/** One line per order for lists: "Latte ×2, Americano ×1". */
export function itemsSummary(items = []) {
  return items.map((i) => `${loc(i.drinkName)} ×${i.quantity}`).join(', ')
}

/** A calendar day sent as "2026-12-24" (no time zone), e.g. "Dec 24" or "12月24日". */
export function calendarDay(isoDate, locale) {
  if (!isoDate) return ''
  const [y, m, d] = String(isoDate).split('-').map(Number)
  return new Date(y, m - 1, d).toLocaleDateString(locale, { month: 'short', day: 'numeric' })
}

/** "3 hours ago" / "3小时前" in the current language; "just now" under a minute. */
export function ago(value, now = Date.now()) {
  const d = toDate(value)
  if (!d) return ''
  const seconds = Math.round((d.getTime() - now) / 1000)
  const rtf = new Intl.RelativeTimeFormat(localeTag(), { numeric: 'auto' })
  const steps = [
    ['day', 86400],
    ['hour', 3600],
    ['minute', 60],
  ]
  for (const [unit, size] of steps) {
    if (Math.abs(seconds) >= size) return rtf.format(Math.round(seconds / size), unit)
  }
  return rtf.format(0, 'second')
}
