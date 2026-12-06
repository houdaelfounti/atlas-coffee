<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../api'
import { money, toDate } from '../format'
import { toast, toastError } from '../toast'

// BR-03, also enforced by the order service
const MAX_PER_LINE = 10
const MAX_PER_ORDER = 20
const SIZE_ORDER = { S: 0, M: 1, L: 2 }
const CATEGORY_ICON = { Classic: '☕', Cold: '🧊', Tea: '🍵' }

const router = useRouter()

const loading = ref(true)
const loadError = ref('')
const drinks = ref([])
const store = ref(null)
const coupons = ref([])

const selectedSize = reactive({}) // drink name -> chosen row id
const cart = ref([]) // [{ drink (menu row), quantity }]
const couponId = ref(null)
const placing = ref(false)

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    // Three services behind one gateway, in parallel. The store status and coupons are optional.
    const [menu, storeStatus, myCoupons] = await Promise.all([
      api.drinks(),
      api.store().catch(() => null),
      api.myCoupons().catch(() => []),
    ])
    drinks.value = menu
    store.value = storeStatus
    coupons.value = myCoupons
  } catch (e) {
    loadError.value = e.message
  } finally {
    loading.value = false
  }
}

onMounted(load)

function available(row) {
  return row.onSale && row.stock > 0
}

// Each size is its own menu row; show one card per drink with its sizes, grouped by category.
const categories = computed(() => {
  const byCategory = new Map()
  for (const row of drinks.value) {
    if (!byCategory.has(row.category)) byCategory.set(row.category, new Map())
    const byName = byCategory.get(row.category)
    if (!byName.has(row.name)) byName.set(row.name, { name: row.name, description: row.description, sizes: [] })
    byName.get(row.name).sizes.push(row)
  }
  return [...byCategory.entries()].map(([category, byName]) => ({
    category,
    icon: CATEGORY_ICON[category] || '☕',
    drinks: [...byName.values()].map((d) => ({
      ...d,
      sizes: d.sizes.sort((a, b) => (SIZE_ORDER[a.size] ?? 9) - (SIZE_ORDER[b.size] ?? 9)),
    })),
  }))
})

function chosenRow(drink) {
  const id = selectedSize[drink.name]
  return drink.sizes.find((r) => r.id === id) || drink.sizes.find(available) || drink.sizes[0]
}

function rowLabel(row) {
  if (!row.onSale) return 'Not on sale today'
  if (row.stock <= 0) return 'Sold out'
  if (row.stock <= 5) return `Only ${row.stock} left`
  return ''
}

const cartCups = computed(() => cart.value.reduce((n, l) => n + l.quantity, 0))
const subtotal = computed(() => cart.value.reduce((sum, l) => sum + Number(l.drink.price) * l.quantity, 0))

function add(row) {
  const line = cart.value.find((l) => l.drink.id === row.id)
  if (cartCups.value >= MAX_PER_ORDER) {
    toast(`At most ${MAX_PER_ORDER} cups per order`, 'warn')
    return
  }
  if (line) {
    if (line.quantity >= MAX_PER_LINE) {
      toast(`At most ${MAX_PER_LINE} cups of the same drink`, 'warn')
      return
    }
    line.quantity++
  } else {
    cart.value.push({ drink: row, quantity: 1 })
  }
}

function change(line, delta) {
  if (delta > 0) {
    add(line.drink)
    return
  }
  line.quantity--
  if (line.quantity <= 0) cart.value = cart.value.filter((l) => l !== line)
}

// A coupon is offered only when the server would accept it (BR-05); the server checks again anyway.
function couponProblem(c) {
  if (c.status !== 'UNUSED') return 'already used'
  if (toDate(c.expireTime) < new Date()) return 'expired'
  if (subtotal.value < Number(c.minSpend)) return `needs ${money(c.minSpend)}`
  return ''
}

const selectedCoupon = computed(() => coupons.value.find((c) => c.id === couponId.value) || null)

watch(subtotal, () => {
  if (selectedCoupon.value && couponProblem(selectedCoupon.value)) couponId.value = null
})

const discount = computed(() => (selectedCoupon.value ? Math.min(Number(selectedCoupon.value.discountAmount), subtotal.value) : 0))
const estimatedTotal = computed(() => Math.max(subtotal.value - discount.value, 0))
const storeClosed = computed(() => store.value && !store.value.openNow)

async function placeOrder() {
  placing.value = true
  try {
    const items = cart.value.map((l) => ({ drinkId: l.drink.id, size: l.drink.size, quantity: l.quantity }))
    const result = await api.placeOrder(items, couponId.value)
    cart.value = []
    couponId.value = null
    toast('Order placed. Pay within 10 minutes to confirm it.', 'success')
    router.push(`/orders/${result.order.orderNo}`)
  } catch (e) {
    toastError(e)
    // Stock or the store status may have changed: show the current menu.
    if ([1002, 1003, 1004].includes(e.code)) load()
  } finally {
    placing.value = false
  }
}
</script>

<template>
  <div class="menu-page">
    <section class="menu-main">
      <div class="page-head">
        <h1>Menu</h1>
        <p v-if="store" class="store-status" :class="store.openNow ? 'open' : 'closed'">
          <span class="dot"></span>
          {{ store.openNow ? 'Open now' : 'Closed' }} · {{ store.hours }}
        </p>
      </div>

      <p v-if="storeClosed" class="notice notice-warn">
        The store is closed. Orders are accepted from {{ store.hours }} (Shanghai time).
      </p>

      <div v-if="loading" class="drink-grid">
        <div v-for="n in 6" :key="n" class="card drink-card skeleton"></div>
      </div>

      <div v-else-if="loadError" class="card empty">
        <p>{{ loadError }}</p>
        <button class="btn btn-primary" @click="load">Try again</button>
      </div>

      <template v-else>
        <section v-for="group in categories" :key="group.category" class="category">
          <h2>{{ group.category }}</h2>
          <div class="drink-grid">
            <article
              v-for="drink in group.drinks"
              :key="drink.name"
              class="card drink-card"
              :class="{ unavailable: !available(chosenRow(drink)) }"
            >
              <div class="drink-icon" aria-hidden="true">{{ group.icon }}</div>
              <div class="drink-body">
                <h3>{{ drink.name }}</h3>
                <p class="muted small">{{ drink.description }}</p>
                <div class="sizes">
                  <button
                    v-for="row in drink.sizes"
                    :key="row.id"
                    type="button"
                    class="size"
                    :class="{ active: chosenRow(drink).id === row.id }"
                    :disabled="!available(row)"
                    @click="selectedSize[drink.name] = row.id"
                  >
                    {{ row.size }} · {{ money(row.price) }}
                  </button>
                </div>
                <div class="drink-foot">
                  <span class="stock-note" :class="{ warn: rowLabel(chosenRow(drink)) }">{{ rowLabel(chosenRow(drink)) }}</span>
                  <button class="btn btn-primary btn-sm" :disabled="!available(chosenRow(drink))" @click="add(chosenRow(drink))">
                    Add
                  </button>
                </div>
              </div>
            </article>
          </div>
        </section>
      </template>
    </section>

    <aside class="cart card">
      <h2>Your order</h2>

      <p v-if="!cart.length" class="muted">Nothing yet. Add a drink from the menu.</p>

      <ul v-else class="cart-lines">
        <li v-for="line in cart" :key="line.drink.id">
          <div>
            <strong>{{ line.drink.name }}</strong> <span class="muted">{{ line.drink.size }}</span>
            <div class="muted small">{{ money(line.drink.price) }} each</div>
          </div>
          <div class="stepper">
            <button type="button" aria-label="One less" @click="change(line, -1)">−</button>
            <span>{{ line.quantity }}</span>
            <button type="button" aria-label="One more" @click="change(line, 1)">+</button>
          </div>
        </li>
      </ul>

      <label v-if="coupons.length" class="coupon">
        Coupon
        <select v-model="couponId" :disabled="!cart.length">
          <option :value="null">No coupon</option>
          <option v-for="c in coupons" :key="c.id" :value="c.id" :disabled="!!couponProblem(c)">
            {{ c.code }} · {{ money(c.discountAmount) }} off from {{ money(c.minSpend) }}{{ couponProblem(c) ? ` (${couponProblem(c)})` : '' }}
          </option>
        </select>
      </label>

      <dl class="totals">
        <div><dt>Subtotal</dt><dd>{{ money(subtotal) }}</dd></div>
        <div v-if="discount"><dt>Coupon</dt><dd>−{{ money(discount) }}</dd></div>
        <div class="total"><dt>Total</dt><dd>{{ money(estimatedTotal) }}</dd></div>
      </dl>
      <p class="muted small">Prices and stock are confirmed by the store when you place the order.</p>

      <button class="btn btn-primary btn-block" :disabled="!cart.length || placing || storeClosed" @click="placeOrder">
        {{ placing ? 'Placing order…' : storeClosed ? 'Store closed' : `Place order · ${money(estimatedTotal)}` }}
      </button>
    </aside>
  </div>
</template>
