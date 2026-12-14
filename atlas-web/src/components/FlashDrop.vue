<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { api } from '../api'
import { loc, localeTag } from '../i18n'
import { money, optionsSummary, shortNo, toDate } from '../format'
import { toast, toastError } from '../toast'
import { artTemp, chosenOptions, defaultSelection, indexGroups, unitPrice } from '../menuModel'
import DrinkArt from './DrinkArt.vue'

// The flash drop card on the menu (限时秒杀): a countdown before it opens, a cups-left bar and the grab
// button while it is live, the result after. service-flash decides who gets a cup (in Redis); a win is
// turned into an order right away and the customer lands on the order page to pay.
const props = defineProps({
  drinks: { type: Array, required: true },
  optionGroups: { type: Array, required: true },
})

const router = useRouter()
const { t } = useI18n()

const drops = ref([])
const offset = ref(0) // server clock minus this device's clock, so every phone counts down to the same moment
const now = ref(Date.now())
const busy = ref('')
let ticker = null
let poller = null
let stopped = false

const byId = computed(() => new Map(props.drinks.map((d) => [d.id, d])))
const groups = computed(() => indexGroups(props.optionGroups))
const serverNow = computed(() => now.value + offset.value)

const cards = computed(() =>
  drops.value
    .map((d) => {
      const drink = byId.value.get(d.drinkId)
      if (!drink) return null
      const selection = { ...defaultSelection(drink), ...d.options }
      return { ...d, drink, selection, state: stateOf(d) }
    })
    .filter(Boolean),
)

/** The server's status, moved on locally at the exact second the drop opens or closes. */
function stateOf(d) {
  const at = serverNow.value
  if (d.status === 'UPCOMING' && at >= d.startsAt) return 'LIVE'
  if ((d.status === 'LIVE' || d.status === 'SOLD_OUT') && at >= d.endsAt) return 'ENDED'
  return d.status
}

async function refresh() {
  if (stopped) return
  try {
    const list = await api.flashDrops()
    if (list.length) offset.value = list[0].serverTime - Date.now()
    drops.value = list
  } catch {
    // service-flash (or Redis) is down: no card. The menu works without it.
    drops.value = []
  }
  schedule()
}

/** Every 2 s while a drop is live, otherwise every 30 s, and right when one opens or closes. */
function schedule() {
  clearTimeout(poller)
  if (stopped) return
  const at = Date.now() + offset.value
  let delay = drops.value.some((d) => d.status === 'LIVE') ? 2000 : 30000
  for (const d of drops.value) {
    if (d.status === 'UPCOMING') delay = Math.min(delay, Math.max(d.startsAt - at + 300, 500))
    if (d.status === 'LIVE' || d.status === 'SOLD_OUT') delay = Math.min(delay, Math.max(d.endsAt - at + 300, 500))
  }
  poller = setTimeout(refresh, delay)
}

onMounted(() => {
  refresh()
  ticker = setInterval(() => (now.value = Date.now()), 250)
})
onBeforeUnmount(() => {
  stopped = true
  clearInterval(ticker)
  clearTimeout(poller)
})

function replace(drop) {
  drops.value = drops.value.map((d) => (d.key === drop.key ? drop : d))
}

async function grab(card) {
  if (busy.value) return
  busy.value = card.key
  try {
    const result = await api.grabFlash(card.key)
    replace(result.drop)
    const mine = result.drop.mine
    if (mine?.state === 'USED') {
      router.push(`/orders/${mine.orderNo}`)
      return
    }
    toast(t('flash.won'), 'success')
    await placeOrder(result.drop)
  } catch (e) {
    if (e?.code === 1023) toast(t('flash.tooLate'), 'warn', 6000)
    else toastError(e)
    refresh()
  } finally {
    busy.value = ''
  }
}

/** A won (held) cup becomes an order at the drop price; the customer pays on the order page. */
async function placeOrder(drop) {
  try {
    const result = await api.placeFlash(drop.instance)
    const { payDeadline, createTime } = result.order
    const minutes = Math.max(Math.round((toDate(payDeadline) - toDate(createTime)) / 60000), 1)
    toast(t('flash.placed', { minutes }), 'success', 7000)
    router.push(`/orders/${result.order.orderNo}`)
  } catch (e) {
    toastError(e)
    refresh()
  }
}

async function finish(card) {
  if (busy.value) return
  busy.value = card.key
  try {
    await placeOrder(card)
  } finally {
    busy.value = ''
  }
}

async function giveBack(card) {
  if (busy.value) return
  busy.value = card.key
  try {
    replace(await api.giveBackFlash(card.key))
    toast(t('flash.gaveBack'), 'success')
  } catch (e) {
    toastError(e)
  } finally {
    busy.value = ''
  }
}

function clock(ms) {
  const total = Math.max(Math.ceil(ms / 1000), 0)
  const h = Math.floor(total / 3600)
  const m = String(Math.floor((total % 3600) / 60)).padStart(2, '0')
  const s = String(total % 60).padStart(2, '0')
  return h > 0 ? `${h}:${m}:${s}` : `${m}:${s}`
}

function hhmm(ms) {
  return new Date(ms).toLocaleTimeString(localeTag(), { hour: '2-digit', minute: '2-digit', hour12: false })
}

function nextLabel(card) {
  const sameDay = new Date(card.nextStartsAt).toDateString() === new Date(serverNow.value).toDateString()
  return t(sameDay ? 'flash.today' : 'flash.tomorrow', { time: hhmm(card.nextStartsAt) })
}

function optionsLine(card) {
  return optionsSummary(chosenOptions(card.drink, card.selection, groups.value))
}

function percentLeft(card) {
  return card.cups ? Math.round((100 * card.cupsLeft) / card.cups) : 0
}
</script>

<template>
  <section v-if="cards.length" class="flash-drops" :aria-label="t('flash.label')">
    <article
      v-for="c in cards"
      :key="c.key"
      class="card flash-drop"
      :class="`flash-state-${c.state.toLowerCase().replace('_', '-')}`"
    >
      <div class="flash-art" aria-hidden="true">
        <DrinkArt :art="c.drink.image" :temp="artTemp(c.drink, c.selection)" :options="c.selection" :size="88" />
      </div>

      <div class="flash-body">
        <p class="flash-kicker">
          <span class="flash-bolt" aria-hidden="true">⚡</span>{{ t('flash.label') }}
          <span v-if="c.state === 'LIVE'" class="flash-live-badge">{{ t('flash.liveNow') }}</span>
        </p>
        <h2>{{ loc(c.name) }}</h2>
        <p class="flash-tagline">{{ loc(c.tagline) }}</p>
        <p class="flash-price">
          <strong>{{ money(c.price) }}</strong>
          <s class="muted">{{ money(unitPrice(c.drink, c.selection, groups)) }}</s>
          <span class="muted small">{{ optionsLine(c) }}</span>
        </p>

        <!-- The customer's own cup comes first, whatever the drop's state. -->
        <template v-if="c.mine?.state === 'USED'">
          <p class="flash-status">{{ t('flash.inOrder', { no: shortNo(c.mine.orderNo) }) }}</p>
          <RouterLink class="btn btn-primary" :to="`/orders/${c.mine.orderNo}`">{{ t('flash.viewOrder') }}</RouterLink>
        </template>
        <template v-else-if="c.mine?.state === 'HELD' && c.mine.holdUntil > serverNow">
          <p class="flash-status">{{ t('flash.held', { time: clock(c.mine.holdUntil - serverNow) }) }}</p>
          <div class="flash-actions">
            <button type="button" class="btn btn-primary" :disabled="!!busy" @click="finish(c)">{{ t('flash.finish') }}</button>
            <button type="button" class="btn btn-ghost" :disabled="!!busy" @click="giveBack(c)">{{ t('flash.giveBack') }}</button>
          </div>
        </template>

        <template v-else-if="c.state === 'UPCOMING'">
          <p class="flash-status">
            {{ t('flash.startsIn') }} <strong class="countdown flash-clock">{{ clock(c.startsAt - serverNow) }}</strong>
            <span class="muted small"> · {{ t('flash.cupsAt', { cups: c.cups, time: hhmm(c.startsAt) }) }}</span>
          </p>
          <button type="button" class="btn btn-primary" disabled>{{ t('flash.getReady') }}</button>
        </template>

        <template v-else-if="c.state === 'LIVE'">
          <div class="flash-meter" role="meter" :aria-valuenow="c.cupsLeft" aria-valuemin="0" :aria-valuemax="c.cups"
               :aria-label="t('flash.cupsLeft', { left: c.cupsLeft, cups: c.cups })">
            <span :style="{ width: `${percentLeft(c)}%` }"></span>
          </div>
          <p class="flash-status small">
            {{ t('flash.cupsLeft', { left: c.cupsLeft, cups: c.cups }) }} · {{ t('flash.onePerCustomer') }} ·
            {{ t('flash.endsIn', { time: clock(c.endsAt - serverNow) }) }}
          </p>
          <button type="button" class="btn btn-primary flash-grab" :disabled="!!busy" @click="grab(c)">
            {{ busy === c.key ? t('flash.grabbing') : t('flash.grab', { price: money(c.price) }) }}
          </button>
        </template>

        <template v-else-if="c.state === 'SOLD_OUT'">
          <p class="flash-status">
            <strong>{{ c.soldOutSeconds != null ? t('flash.soldOutIn', { cups: c.cups, seconds: c.soldOutSeconds }) : t('flash.soldOut', { cups: c.cups }) }}</strong>
          </p>
          <p class="muted small">{{ t('flash.next', { when: nextLabel(c) }) }}</p>
        </template>

        <template v-else>
          <p class="flash-status">{{ t('flash.ended') }}</p>
          <p class="muted small">{{ t('flash.next', { when: nextLabel(c) }) }}</p>
        </template>
      </div>
    </article>
  </section>
</template>
