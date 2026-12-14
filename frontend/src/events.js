import { reactive, watchEffect } from 'vue'
import { api } from './api'

// Today's seasonal event from service-promo (theme, banner, advent calendar link, double beans), shared by
// the header, the menu and the event page. No event, or service-promo down: everything seasonal hides.
export const season = reactive({ event: null })

const REFRESH_MS = 5 * 60 * 1000
let timer = null

export async function loadEvent() {
  try {
    season.event = await api.currentEvent()
  } catch {
    season.event = null
  }
  return season.event
}

export function startEvents() {
  if (timer) return
  loadEvent()
  timer = setInterval(loadEvent, REFRESH_MS)
}

export function stopEvents() {
  clearInterval(timer)
  timer = null
  season.event = null
}

/** Today's bean boost for the cart preview: 200 on a double-beans day, else 100. */
export function boostToday() {
  return season.event?.doubleBeansToday ? season.event.boostPercent : 100
}

// The theme is one attribute on <html>; styles.css keys the festive look on it ([data-event="christmas"]).
watchEffect(() => {
  const theme = season.event?.theme
  if (theme) document.documentElement.dataset.event = theme
  else delete document.documentElement.dataset.event
})
