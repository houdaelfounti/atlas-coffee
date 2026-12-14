import { reactive } from 'vue'
import { api } from './api'

// The menu for pages other than the menu itself (the coffee spaces): drink pictures, today's prices and
// default options for drink cards and suggestions. The server caches the menu in Redis; here it is kept
// for two minutes. If service-menu is down the spaces still work, with simpler cards.
export const menuCache = reactive({ drinks: [], optionGroups: [], byId: new Map(), loadedAt: 0 })

export async function loadMenu() {
  if (Date.now() - menuCache.loadedAt < 120_000 && menuCache.drinks.length) return menuCache
  try {
    const data = await api.drinks()
    menuCache.drinks = data.drinks
    menuCache.optionGroups = data.optionGroups
    menuCache.byId = new Map(data.drinks.map((d) => [d.id, d]))
    menuCache.loadedAt = Date.now()
  } catch {
    // keep what we had
  }
  return menuCache
}

/** The options of a card or an order line that differ from the drink's defaults today. */
export function changedOptions(drink, options = []) {
  if (!drink) return options.filter((o) => !String(o.code || '').startsWith('NO_'))
  const defaults = Object.fromEntries(drink.options.map((o) => [o.group, o.defaultValue]))
  return options.filter((o) => defaults[o.group] !== undefined && defaults[o.group] !== o.code)
}

/** /menu?drink=3&opts=SIZE:L,MILK:OAT: the menu opens that drink with those options chosen. */
export function orderLink(drinkId, options = []) {
  const opts = options.map((o) => `${o.group}:${o.code}`).join(',')
  return { path: '/menu', query: opts ? { drink: String(drinkId), opts } : { drink: String(drinkId) } }
}
