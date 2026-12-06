export function money(value) {
  const n = Number(value ?? 0)
  return `¥${n.toFixed(2)}`
}

/** The order service sends LocalDateTime without a zone ("2026-12-07T00:12:17"): read as local time. */
export function toDate(value) {
  return value ? new Date(value) : null
}

export function time(value) {
  const d = toDate(value)
  return d ? d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : ''
}

export function dateTime(value) {
  const d = toDate(value)
  return d ? d.toLocaleString([], { month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit' }) : ''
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

/** Last digits of the long order number, as a barista would call it out. */
export function shortNo(orderNo) {
  return orderNo ? `#${String(orderNo).slice(-6)}` : ''
}

export const STATUS = {
  CREATED: { label: 'Awaiting payment', tone: 'warn' },
  PAID: { label: 'Paid', tone: 'info' },
  PREPARING: { label: 'Preparing', tone: 'info' },
  READY: { label: 'Ready for pickup', tone: 'success' },
  PICKED_UP: { label: 'Picked up', tone: 'muted' },
  CANCELLED: { label: 'Cancelled', tone: 'muted' },
}

export const ACTIVE_STATUSES = ['CREATED', 'PAID', 'PREPARING', 'READY']

export function itemsSummary(items = []) {
  return items.map((i) => `${i.drinkName} ${i.size} ×${i.quantity}`).join(', ')
}
