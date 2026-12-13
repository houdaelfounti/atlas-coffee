<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { api } from '../api'
import { errorMessage, loc, locOther } from '../i18n'
import { money, optionsSummary, storeHours, toDate } from '../format'
import { toast, toastError } from '../toast'
import { addLine, cart, cartCount, cartSubtotal, clearCart, quantityOf, removeOne } from '../cart'
import { artTemp, chosenOptions, defaultSelection, hasSurcharges, indexGroups, unitPrice } from '../menuModel'
import DrinkArt from '../components/DrinkArt.vue'
import OptionSheet from '../components/OptionSheet.vue'
import { beansFor, loadRewards, rewards } from '../rewards'
import { boostToday, loadEvent } from '../events'
import EventBanner from '../components/EventBanner.vue'

// BR-03, also enforced by the order service: per item (all options together) and per order.
const MAX_PER_ITEM = 10
const MAX_PER_ORDER = 20
const PAY_MINUTES = 10

const router = useRouter()
const route = useRoute()
const { t } = useI18n()

const loading = ref(true)
const loadError = ref('')
const menu = ref({ categories: [], optionGroups: [], drinks: [] })
const store = ref(null)
const coupons = ref([])
const couponId = ref(null)
const placing = ref(false)
const sheetDrink = ref(null)
const sheetInitial = ref(null)
const activeCategory = ref('')
const cartPanel = ref(null)

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    // Three services behind one gateway, in parallel. The store status and coupons are optional.
    // Rewards only feed the "you will earn" line, so they load on the side.
    loadRewards()
    loadEvent()
    const [menuData, storeStatus, myCoupons] = await Promise.all([
      api.drinks(),
      api.store().catch(() => null),
      api.myCoupons().catch(() => []),
    ])
    menu.value = menuData
    store.value = storeStatus
    coupons.value = myCoupons
  } catch (e) {
    loadError.value = errorMessage(e)
  } finally {
    loading.value = false
  }
  await nextTick()
  observeSections()
  openFromQuery()
}

onMounted(load)

/**
 * /menu?drink=3&opts=SIZE:L,MILK:OAT (from an assistant card): open that item's options, pre-selected.
 * The query is removed again so a reload does not reopen it.
 */
function openFromQuery() {
  const id = Number(route.query.drink)
  if (!id || loading.value) return
  const initial = {}
  for (const pair of String(route.query.opts || '').split(',')) {
    const [group, code] = pair.split(':')
    if (group && code) initial[group] = code
  }
  router.replace({ query: {} })
  const drink = menu.value.drinks.find((d) => d.id === id)
  if (!drink || !available(drink)) {
    if (drink) toast(t('chat.notAvailable', { name: loc(drink.name) }), 'warn')
    return
  }
  sheetInitial.value = initial
  choose(drink)
}

watch(() => route.query.drink, openFromQuery)

const groups = computed(() => indexGroups(menu.value.optionGroups))

const sections = computed(() =>
  menu.value.categories
    .map((c) => ({ ...c, drinks: menu.value.drinks.filter((d) => d.category === c.code) }))
    .filter((s) => s.drinks.length),
)

// ---------------------------------------------------------------- category rail (scroll spy)

// The active category is the last one whose heading has scrolled under the top bar; at the very bottom
// of the page it is the last one (short final sections never reach the top).
let followUntil = 0
let frame = 0

function updateActive() {
  frame = 0
  if (Date.now() < followUntil) return
  const sectionsOnPage = [...document.querySelectorAll('[data-category]')]
  if (!sectionsOnPage.length) return
  const atBottom = window.innerHeight + window.scrollY >= document.documentElement.scrollHeight - 4
  let current = sectionsOnPage[0]
  for (const el of sectionsOnPage) {
    if (el.getBoundingClientRect().top <= 140) current = el
  }
  if (atBottom) current = sectionsOnPage[sectionsOnPage.length - 1]
  activeCategory.value = current.dataset.category
}

function onScroll() {
  if (!frame) frame = requestAnimationFrame(updateActive)
}

function observeSections() {
  window.removeEventListener('scroll', onScroll)
  window.addEventListener('scroll', onScroll, { passive: true })
  updateActive()
}

onBeforeUnmount(() => {
  window.removeEventListener('scroll', onScroll)
  cancelAnimationFrame(frame)
})

function goTo(code) {
  activeCategory.value = code
  // Keep the clicked category highlighted while the smooth scroll runs.
  followUntil = Date.now() + 800
  document.getElementById(`category-${code}`)?.scrollIntoView({ behavior: 'smooth', block: 'start' })
}

// ---------------------------------------------------------------- items

function available(drink) {
  return drink.onSale && drink.stock > 0
}

function stockNote(drink) {
  if (!drink.onSale) return t('menu.offSale')
  if (drink.stock <= 0) return t('menu.soldOut')
  if (drink.stock <= 5) return t('menu.fewLeft', { n: drink.stock })
  return ''
}

function priceLabel(drink) {
  return hasSurcharges(drink, groups.value) ? t('menu.from', { price: money(drink.price) }) : money(drink.price)
}

/** Why `quantity` more of this item cannot be added, or '' if it can. The server checks again. */
function addProblem(drink, quantity) {
  const inCart = quantityOf(drink.id)
  if (inCart + quantity > drink.stock) return t('cart.onlyLeft', { n: drink.stock, name: loc(drink.name) })
  if (inCart + quantity > MAX_PER_ITEM) return t('cart.limitItem', { n: MAX_PER_ITEM })
  if (cartCount.value + quantity > MAX_PER_ORDER) return t('cart.limitOrder', { n: MAX_PER_ORDER })
  return ''
}

function add(drink, { selection, chosen, unitPrice: price, quantity }) {
  const problem = addProblem(drink, quantity)
  if (problem) {
    toast(problem, 'warn')
    return false
  }
  addLine({ drink, selection, chosen, unitPrice: price, quantity })
  return true
}

/** Items with options open the sheet; bakery goes straight into the cart. */
function choose(drink) {
  if (drink.options.length) {
    sheetDrink.value = drink
    return
  }
  const selection = defaultSelection(drink)
  add(drink, {
    selection,
    chosen: chosenOptions(drink, selection, groups.value),
    unitPrice: unitPrice(drink, selection, groups.value),
    quantity: 1,
  })
}

function addFromSheet(payload) {
  if (add(sheetDrink.value, payload)) closeSheet()
}

function closeSheet() {
  sheetDrink.value = null
  sheetInitial.value = null
}

function more(line) {
  add(line.drink, { ...line, quantity: 1 })
}

// ---------------------------------------------------------------- coupon and totals

// A coupon is offered only when the server would accept it (BR-05); the server checks again anyway.
function couponProblem(c) {
  if (c.status !== 'UNUSED') return t('cart.couponUsed')
  if (toDate(c.expireTime) < new Date()) return t('cart.couponExpired')
  if (cartSubtotal.value < Number(c.minSpend)) return t('cart.couponNeeds', { amount: money(c.minSpend) })
  return ''
}

function couponLabel(c) {
  const text = t('cart.couponOption', { code: c.code, discount: money(c.discountAmount), min: money(c.minSpend) })
  const problem = couponProblem(c)
  return problem ? `${text} (${problem})` : text
}

const selectedCoupon = computed(() => coupons.value.find((c) => c.id === couponId.value) || null)

watch(cartSubtotal, () => {
  if (selectedCoupon.value && couponProblem(selectedCoupon.value)) couponId.value = null
})

const discount = computed(() =>
  selectedCoupon.value ? Math.min(Number(selectedCoupon.value.discountAmount), cartSubtotal.value) : 0,
)
const estimatedTotal = computed(() => Math.max(cartSubtotal.value - discount.value, 0))
const storeClosed = computed(() => store.value && !store.value.openNow)
// Atlas Rewards preview (BR-13): what this order would earn at pickup; the server credits the real amount.
const earnPreview = computed(() => {
  const status = rewards.status
  if (!status) return 0
  return beansFor(estimatedTotal.value, status.member ? status.earnPercent : 100, boostToday())
})
const doubleBeans = computed(() => boostToday() > 100)

async function placeOrder() {
  placing.value = true
  try {
    const items = cart.lines.map((l) => ({ drinkId: l.drink.id, quantity: l.quantity, options: l.selection }))
    const result = await api.placeOrder(items, couponId.value)
    clearCart()
    couponId.value = null
    toast(t('cart.placed', { minutes: PAY_MINUTES }), 'success')
    router.push(`/orders/${result.order.orderNo}`)
  } catch (e) {
    toastError(e)
    // Stock, options or the store status may have changed: show the current menu.
    if ([1002, 1003, 1004, 1010].includes(e.code)) load()
  } finally {
    placing.value = false
  }
}

function showCart() {
  cartPanel.value?.scrollIntoView({ behavior: 'smooth', block: 'start' })
}
</script>

<template>
  <div class="menu-page">
    <nav v-if="sections.length" class="category-rail" :aria-label="t('menu.categories')">
      <button
        v-for="s in sections"
        :key="s.code"
        type="button"
        :class="{ active: activeCategory === s.code }"
        :aria-current="activeCategory === s.code ? 'true' : undefined"
        @click="goTo(s.code)"
      >
        {{ loc(s.name) }}
      </button>
    </nav>

    <section class="menu-main">
      <div class="page-head">
        <h1>{{ t('menu.title') }}</h1>
        <p v-if="store" class="store-status" :class="store.openNow ? 'open' : 'closed'">
          <span class="dot"></span>
          {{ store.openNow ? t('store.open') : t('store.closed') }} · {{ storeHours(store) }}
        </p>
      </div>

      <EventBanner />

      <p v-if="storeClosed" class="notice notice-warn">{{ t('store.closedNotice', { hours: storeHours(store) }) }}</p>

      <div v-if="loading" class="product-grid">
        <div v-for="n in 6" :key="n" class="card product skeleton"></div>
      </div>

      <div v-else-if="loadError" class="card empty">
        <p>{{ loadError }}</p>
        <button class="btn btn-primary" @click="load">{{ t('app.tryAgain') }}</button>
      </div>

      <template v-else>
        <section
          v-for="s in sections"
          :id="`category-${s.code}`"
          :key="s.code"
          :data-category="s.code"
          class="category"
        >
          <h2>{{ loc(s.name) }}</h2>
          <div class="product-grid">
            <article
              v-for="(d, i) in s.drinks"
              :key="d.id"
              class="card product"
              :class="{ unavailable: !available(d) }"
              :style="{ '--i': Math.min(i, 8) }"
            >
              <DrinkArt :art="d.image" :temp="artTemp(d)" :options="defaultSelection(d)" :size="76" />
              <div class="product-body">
                <div class="product-title">
                  <h3>{{ loc(d.name) }}</h3>
                  <span v-if="d.season" class="tag tag-seasonal">{{ t('event.seasonal') }}</span>
                  <span v-for="tag in d.tags" :key="tag" class="tag" :class="`tag-${tag.toLowerCase()}`">
                    {{ t(`menu.tags.${tag}`) }}
                  </span>
                </div>
                <p v-if="locOther(d.name)" class="alt-name">{{ locOther(d.name) }}</p>
                <p class="product-desc">{{ loc(d.description) }}</p>
                <div class="product-foot">
                  <span class="price">{{ priceLabel(d) }}</span>
                  <span v-if="stockNote(d)" class="stock-note" :class="{ warn: available(d) }">{{ stockNote(d) }}</span>
                  <button
                    type="button"
                    class="btn btn-primary btn-sm product-add"
                    :disabled="!available(d) || placing"
                    @click="choose(d)"
                  >
                    {{ d.options.length ? t('menu.choose') : t('menu.add') }}
                    <span v-if="quantityOf(d.id)" :key="quantityOf(d.id)" class="in-cart bump">{{ quantityOf(d.id) }}</span>
                  </button>
                </div>
              </div>
            </article>
          </div>
        </section>
      </template>
    </section>

    <aside ref="cartPanel" class="cart card">
      <div class="cart-head">
        <h2>{{ t('cart.title') }}</h2>
        <button v-if="cart.lines.length" type="button" class="link-btn" @click="clearCart">{{ t('cart.clear') }}</button>
      </div>

      <p v-if="!cart.lines.length" class="muted">{{ t('cart.empty') }}</p>

      <ul v-else class="cart-lines">
        <li v-for="line in cart.lines" :key="line.key">
          <div class="cart-line-text">
            <strong>{{ loc(line.drink.name) }}</strong>
            <div v-if="line.chosen.length" class="muted small">{{ optionsSummary(line.chosen) }}</div>
            <div class="muted small">{{ t('cart.each', { price: money(line.unitPrice) }) }}</div>
          </div>
          <div class="stepper">
            <button type="button" aria-label="−1" @click="removeOne(line)">−</button>
            <span>{{ line.quantity }}</span>
            <button type="button" aria-label="+1" @click="more(line)">+</button>
          </div>
        </li>
      </ul>

      <label v-if="coupons.length" class="coupon">
        {{ t('cart.coupon') }}
        <select v-model="couponId" :disabled="!cart.lines.length">
          <option :value="null">{{ t('cart.noCoupon') }}</option>
          <option v-for="c in coupons" :key="c.id" :value="c.id" :disabled="!!couponProblem(c)">{{ couponLabel(c) }}</option>
        </select>
      </label>

      <dl class="totals">
        <div><dt>{{ t('cart.subtotal') }}</dt><dd>{{ money(cartSubtotal) }}</dd></div>
        <div v-if="discount"><dt>{{ t('cart.discount') }}</dt><dd>−{{ money(discount) }}</dd></div>
        <div class="total"><dt>{{ t('cart.total') }}</dt><dd>{{ money(estimatedTotal) }}</dd></div>
      </dl>
      <p class="muted small">{{ t('cart.note') }}</p>
      <p v-if="cart.lines.length && earnPreview" class="earn-note small">
        <template v-if="rewards.status.member">{{ t(doubleBeans ? 'cart.earnBeansDouble' : 'cart.earnBeans', { beans: earnPreview }) }}</template>
        <RouterLink v-else to="/rewards">{{ t('cart.joinToEarn', { beans: earnPreview }) }}</RouterLink>
      </p>

      <button class="btn btn-primary btn-block" :disabled="!cart.lines.length || placing || storeClosed" @click="placeOrder">
        {{ placing ? t('cart.placing') : storeClosed ? t('cart.storeClosed') : t('cart.place', { total: money(estimatedTotal) }) }}
      </button>
    </aside>

    <Transition name="cart-bar">
    <div v-if="cartCount" class="cart-bar">
      <span :key="cartCount" class="bump">{{ t('cart.items', cartCount) }} · <strong>{{ money(estimatedTotal) }}</strong></span>
      <button type="button" class="btn btn-primary btn-sm" @click="showCart">{{ t('cart.checkout') }}</button>
    </div>
    </Transition>

    <OptionSheet
      v-if="sheetDrink"
      :drink="sheetDrink"
      :groups="groups"
      :max-quantity="MAX_PER_ITEM"
      :initial="sheetInitial"
      @add="addFromSheet"
      @close="closeSheet"
    />
  </div>
</template>
