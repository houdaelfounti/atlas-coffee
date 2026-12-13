import { reactive } from 'vue'
import { api } from './api'
import { loc } from './i18n'

// The offers from service-promo, for the menu's offer cards and the cart's hints. The server applies them
// (POST /order/quote, POST /order/place); this list is only for display. If service-promo is down the list
// is empty and the menu simply shows no offers.
export const offers = reactive({ list: [], loadedAt: 0 })

export async function loadOffers({ force = false } = {}) {
  if (!force && Date.now() - offers.loadedAt < 60_000) return offers.list
  try {
    offers.list = await api.offers()
  } catch {
    offers.list = []
  }
  offers.loadedAt = Date.now()
  return offers.list
}

export function offerByCode(code) {
  return offers.list.find((o) => o.code === code) || null
}

/** "¥6 off" / "立减¥6", or '' when the offer is not in the list. */
export function benefitOf(code) {
  const o = offerByCode(code)
  return o ? loc(o.benefit) : ''
}

export function offerName(code) {
  const o = offerByCode(code)
  return o ? loc(o.name) : ''
}
