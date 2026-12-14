import { computed, reactive, watch } from 'vue'
import { session } from './session'
import { lineKey } from './menuModel'

// The cart lives outside the menu page, so it survives a visit to "My orders", and in sessionStorage,
// so it survives a reload. It belongs to one login: another user starts with an empty cart.
const KEY = 'atlas.cart'

function load() {
  try {
    const saved = JSON.parse(sessionStorage.getItem(KEY))
    return saved && saved.userId === session.user?.id ? saved.lines : []
  } catch {
    return []
  }
}

/** lines: [{ key, drink, selection: { SIZE: 'L', ... }, chosen: [{ group, code, name, priceDelta }], unitPrice, quantity }] */
export const cart = reactive({ lines: load() })

watch(
  () => cart.lines,
  (lines) => sessionStorage.setItem(KEY, JSON.stringify({ userId: session.user?.id, lines })),
  { deep: true },
)

watch(
  () => session.user?.id,
  () => {
    cart.lines = []
  },
)

export const cartCount = computed(() => cart.lines.reduce((n, l) => n + l.quantity, 0))
export const cartSubtotal = computed(() => cart.lines.reduce((sum, l) => sum + l.unitPrice * l.quantity, 0))

/** How many of this item are in the cart, whatever the options (stock and BR-03 count per item). */
export function quantityOf(drinkId) {
  return cart.lines.filter((l) => l.drink.id === drinkId).reduce((n, l) => n + l.quantity, 0)
}

export function addLine({ drink, selection, chosen, unitPrice, quantity }) {
  const key = lineKey(drink.id, selection)
  const line = cart.lines.find((l) => l.key === key)
  if (line) {
    line.quantity += quantity
  } else {
    cart.lines.push({ key, drink, selection: { ...selection }, chosen, unitPrice, quantity })
  }
}

export function removeOne(line) {
  line.quantity--
  if (line.quantity <= 0) cart.lines = cart.lines.filter((l) => l !== line)
}

export function clearCart() {
  cart.lines = []
}
