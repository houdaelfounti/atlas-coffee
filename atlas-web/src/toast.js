import { reactive } from 'vue'

export const toasts = reactive([])
let nextId = 1

export function toast(message, type = 'info', ms = 4500) {
  const id = nextId++
  toasts.push({ id, message, type })
  setTimeout(() => dismiss(id), ms)
}

export function dismiss(id) {
  const i = toasts.findIndex((t) => t.id === id)
  if (i >= 0) toasts.splice(i, 1)
}

/**
 * Shows an ApiError. 401 from the gateway is handled globally (back to login), so it is skipped here.
 * 429 (Sentinel flow rule: "the store is busy") is a warning, not a failure.
 */
export function toastError(error) {
  if (error?.status === 401) return
  const type = error?.code === 429 ? 'warn' : 'error'
  toast(error?.message || 'Something went wrong', type, 6000)
}
