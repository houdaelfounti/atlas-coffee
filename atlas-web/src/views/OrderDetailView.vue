<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { api, refreshUser } from '../api'
import { errorMessage, loc } from '../i18n'
import { session, isBarista } from '../session'
import { ACTIVE_STATUSES, countdown, dateTime, money, optionsSummary, shortNo, time } from '../format'
import { toast, toastError } from '../toast'
import { askNotificationPermission, checkOrdersSoon, notificationState } from '../orderAlerts'
import StatusBadge from '../components/StatusBadge.vue'

const props = defineProps({ orderNo: { type: String, required: true } })
const { t } = useI18n()

const STEPS = ['CREATED', 'PAID', 'PREPARING', 'READY', 'PICKED_UP']
// When each step happened, shown under it on the tracker.
const STEP_TIME = { CREATED: 'createTime', PAID: 'payTime', PREPARING: 'prepareTime', READY: 'readyTime', PICKED_UP: 'pickupTime' }

const order = ref(null)
const loading = ref(true)
const error = ref('')
const busy = ref('')
const now = ref(Date.now())

let pollTimer = null
let clockTimer = null

async function load({ quiet = false } = {}) {
  if (!quiet) loading.value = true
  try {
    order.value = await api.order(props.orderNo)
    error.value = ''
  } catch (e) {
    if (!quiet) error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}

// While the order is moving, poll so the customer sees the barista's progress without reloading.
function startPolling() {
  stopPolling()
  pollTimer = setInterval(() => {
    if (order.value && ACTIVE_STATUSES.includes(order.value.status)) load({ quiet: true })
  }, 4000)
}

function stopPolling() {
  if (pollTimer) clearInterval(pollTimer)
  pollTimer = null
}

onMounted(() => {
  load()
  startPolling()
  clockTimer = setInterval(() => (now.value = Date.now()), 1000)
})

onUnmounted(() => {
  stopPolling()
  clearInterval(clockTimer)
})

watch(() => props.orderNo, () => load())

const isOwner = computed(() => order.value && session.user && order.value.userId === session.user.id)
const stepIndex = computed(() => STEPS.indexOf(order.value?.status))
const payLeft = computed(() => (order.value?.status === 'CREATED' ? countdown(order.value.payDeadline, now.value) : null))
const closed = computed(() => ['CANCELLED', 'REFUNDED'].includes(order.value?.status))
// The code is sent only to its owner; staff must be shown it at the counter.
const showCode = computed(() => isOwner.value && !!order.value?.pickupCode)
const waiting = computed(() => isOwner.value && ['PAID', 'PREPARING'].includes(order.value?.status))
const closedNotice = computed(() => {
  const o = order.value
  if (o?.status === 'REFUNDED') return t(o.couponId ? 'order.refundedCoupon' : 'order.refunded', { amount: money(o.payAmount) })
  return t(o?.couponId ? 'order.cancelledCoupon' : 'order.cancelled')
})
/** The coupon an offer earns at pickup (Bring a Friend): promised, issued, or members only. */
const giftNote = computed(() => {
  const gift = order.value?.gift
  if (!gift || closed.value) return ''
  const coupon = loc(gift.couponName)
  if (gift.state === 'GIVEN') return t('offers.giftGiven', { coupon })
  if (gift.state === 'SKIPPED') return t('offers.giftSkipped', { name: loc(gift.offerName) })
  return order.value.status === 'PICKED_UP' ? t('offers.giftPending', { coupon }) : t('offers.giftAtPickup', { coupon })
})

const totalLabel = computed(() => {
  const o = order.value
  if (o.status === 'REFUNDED') return t('order.refundedAmount')
  if (o.payTime) return t('order.paid')
  return o.status === 'CANCELLED' ? t('cart.total') : t('order.toPay')
})
const lowBalance = computed(
  () => order.value && session.user && Number(session.user.walletBalance) < Number(order.value.payAmount),
)

async function pay() {
  busy.value = 'pay'
  try {
    order.value = await api.pay(props.orderNo)
    toast(t('order.paidToast', { code: order.value.pickupCode }), 'success')
    refreshUser().catch(() => {})
    checkOrdersSoon()
  } catch (e) {
    toastError(e)
    load({ quiet: true })
  } finally {
    busy.value = ''
  }
}

async function cancel() {
  if (!window.confirm(t(order.value.couponId ? 'order.confirmCancelCoupon' : 'order.confirmCancel'))) return
  busy.value = 'cancel'
  try {
    order.value = await api.cancel(props.orderNo)
    toast(t('order.cancelledToast'), 'info')
  } catch (e) {
    toastError(e)
    load({ quiet: true })
  } finally {
    busy.value = ''
  }
}

// Paid but not started yet: the customer can still cancel and gets everything back.
async function refund() {
  const amount = money(order.value.payAmount)
  if (!window.confirm(t(order.value.couponId ? 'order.confirmRefundCoupon' : 'order.confirmRefund', { amount }))) return
  busy.value = 'refund'
  try {
    order.value = await api.refund(props.orderNo)
    toast(t('order.refundedToast', { amount }), 'info')
    refreshUser().catch(() => {})
  } catch (e) {
    // Typically 1011: the barista started it a moment ago.
    toastError(e)
    load({ quiet: true })
  } finally {
    busy.value = ''
  }
}
</script>

<template>
  <section class="narrow">
    <RouterLink :to="isBarista() ? '/barista' : '/orders'" class="back">← {{ isBarista() ? t('order.backToQueue') : t('order.backToOrders') }}</RouterLink>

    <div v-if="loading" class="card detail skeleton tall"></div>

    <div v-else-if="error" class="card empty">
      <p>{{ error }}</p>
      <button class="btn btn-primary" @click="load()">{{ t('app.tryAgain') }}</button>
    </div>

    <article v-else-if="order" class="card detail">
      <header class="detail-head">
        <div>
          <h1>{{ t('order.title', { no: shortNo(order.orderNo) }) }}</h1>
          <p class="muted small">{{ t('order.number', { no: order.orderNo }) }} · {{ dateTime(order.createTime) }}</p>
        </div>
        <StatusBadge :status="order.status" />
      </header>

      <ol v-if="!closed" class="steps">
        <li v-for="(s, i) in STEPS" :key="s" :class="{ done: i <= stepIndex, current: i === stepIndex }">
          <span class="step-dot"></span>{{ t(`order.steps.${s}`) }}
          <small v-if="order[STEP_TIME[s]]" class="step-time">{{ time(order[STEP_TIME[s]]) }}</small>
        </li>
      </ol>
      <p v-else class="notice">{{ closedNotice }}</p>

      <div v-if="waiting && order.progress" class="progress-box" aria-live="polite">
        <strong>{{ order.status === 'PREPARING' ? t('order.beingMade') : t('order.ahead', order.progress.ordersAhead) }}</strong>
        <span>{{ t('order.eta', { min: order.progress.waitMinutes }) }}</span>
        <button v-if="notificationState === 'default'" type="button" class="link-btn" @click="askNotificationPermission">
          🔔 {{ t('order.notifyMe') }}
        </button>
        <span v-else-if="notificationState === 'granted'" class="muted small">{{ t('order.notifyOn') }}</span>
      </div>

      <div v-if="showCode" class="pickup">
        <span class="muted">{{ t('order.pickupCode') }}</span>
        <strong class="pickup-code">{{ order.pickupCode }}</strong>
        <span class="muted small">{{ order.status === 'READY' ? t('order.readyHint') : t('order.waitHint') }}</span>
      </div>

      <ul class="lines">
        <li v-for="(item, i) in order.items" :key="i">
          <div>
            <span>{{ loc(item.drinkName) }} <span class="muted">× {{ item.quantity }}</span></span>
            <div v-if="item.options.length" class="muted small">{{ optionsSummary(item.options) }}</div>
          </div>
          <span>{{ money(item.subTotal) }}</span>
        </li>
      </ul>

      <dl class="totals">
        <div><dt>{{ t('cart.subtotal') }}</dt><dd>{{ money(order.totalAmount) }}</dd></div>
        <div v-for="o in order.offers || []" :key="o.code" class="offer-line">
          <dt>{{ loc(o.name) }}<span v-if="o.times > 1"> × {{ o.times }}</span></dt>
          <dd>−{{ money(o.discount) }}</dd>
        </div>
        <div v-if="Number(order.discountAmount)"><dt>{{ t('cart.discount') }}</dt><dd>−{{ money(order.discountAmount) }}</dd></div>
        <div class="total">
          <dt>{{ totalLabel }}</dt>
          <dd>{{ money(order.payAmount) }}</dd>
        </div>
      </dl>

      <p v-if="isOwner && order.beanBoost > 100 && ['PAID', 'PREPARING', 'READY'].includes(order.status)" class="earn-note earn-double">
        {{ t('order.doubleBeans') }}
      </p>
      <p v-if="isOwner && giftNote" class="earn-note gift-note small">
        <RouterLink v-if="order.gift.state === 'GIVEN'" to="/menu">{{ giftNote }}</RouterLink>
        <template v-else>{{ giftNote }}</template>
      </p>
      <p v-if="order.status === 'PICKED_UP' && isOwner && order.beansEarned > 0" class="earn-note">
        <RouterLink to="/rewards">{{ t('order.beansEarned', { beans: order.beansEarned }) }}</RouterLink>
      </p>

      <div v-if="order.status === 'CREATED' && isOwner" class="pay-box">
        <p v-if="payLeft && order.flash" class="flash-note"><span aria-hidden="true">⚡</span> {{ t('flash.orderNote') }}</p>
        <i18n-t v-if="payLeft" keypath="order.payWithin" tag="p" class="muted" scope="global">
          <template #time><strong class="countdown">{{ payLeft }}</strong></template>
        </i18n-t>
        <p v-else class="muted">{{ t('order.payOver') }}</p>
        <p v-if="lowBalance" class="notice notice-warn low-balance">
          <span>{{ t('order.lowBalance', { balance: money(session.user.walletBalance), amount: money(order.payAmount) }) }}</span>
          <RouterLink :to="{ path: '/wallet', query: { back: `/orders/${order.orderNo}`, need: order.payAmount } }">
            {{ t('order.topUp') }} ›
          </RouterLink>
        </p>
        <div class="actions">
          <button class="btn btn-primary" :disabled="!!busy" @click="pay">
            {{ busy === 'pay' ? t('order.paying') : t('order.pay', { amount: money(order.payAmount) }) }}
          </button>
          <button class="btn btn-ghost" :disabled="!!busy" @click="cancel">
            {{ busy === 'cancel' ? t('order.cancelling') : t('order.cancel') }}
          </button>
        </div>
      </div>

      <div v-if="order.status === 'PAID' && isOwner" class="pay-box">
        <p class="muted">{{ t('order.refundUntil') }}</p>
        <div class="actions">
          <button class="btn btn-ghost" :disabled="!!busy" @click="refund">
            {{ busy === 'refund' ? t('order.refunding') : t('order.refund', { amount: money(order.payAmount) }) }}
          </button>
        </div>
      </div>
      <p v-else-if="order.status === 'PREPARING' && isOwner" class="muted small refund-note">{{ t('order.tooLate') }}</p>
    </article>
  </section>
</template>
