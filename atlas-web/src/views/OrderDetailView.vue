<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { api, refreshUser } from '../api'
import { session, isBarista } from '../session'
import { ACTIVE_STATUSES, countdown, dateTime, money, shortNo } from '../format'
import { toast, toastError } from '../toast'
import StatusBadge from '../components/StatusBadge.vue'

const props = defineProps({ orderNo: { type: String, required: true } })

const STEPS = [
  { status: 'CREATED', label: 'Placed' },
  { status: 'PAID', label: 'Paid' },
  { status: 'PREPARING', label: 'Preparing' },
  { status: 'READY', label: 'Ready' },
  { status: 'PICKED_UP', label: 'Picked up' },
]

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
    if (!quiet) error.value = e.message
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
const stepIndex = computed(() => STEPS.findIndex((s) => s.status === order.value?.status))
const payLeft = computed(() => (order.value?.status === 'CREATED' ? countdown(order.value.payDeadline, now.value) : null))
const showCode = computed(() => ['PAID', 'PREPARING', 'READY'].includes(order.value?.status))
const lowBalance = computed(
  () => order.value && session.user && Number(session.user.walletBalance) < Number(order.value.payAmount),
)

async function pay() {
  busy.value = 'pay'
  try {
    order.value = await api.pay(props.orderNo)
    toast(`Paid. Your pickup code is ${order.value.pickupCode}.`, 'success')
    refreshUser().catch(() => {})
  } catch (e) {
    toastError(e)
    load({ quiet: true })
  } finally {
    busy.value = ''
  }
}

async function cancel() {
  const coupon = order.value.couponId ? ' and your coupon' : ''
  if (!window.confirm(`Cancel this order? The drinks${coupon} are returned.`)) return
  busy.value = 'cancel'
  try {
    order.value = await api.cancel(props.orderNo)
    toast('Order cancelled.', 'info')
  } catch (e) {
    toastError(e)
    load({ quiet: true })
  } finally {
    busy.value = ''
  }
}
</script>

<template>
  <section class="narrow">
    <RouterLink :to="isBarista() ? '/barista' : '/orders'" class="back">← {{ isBarista() ? 'Queue' : 'My orders' }}</RouterLink>

    <div v-if="loading" class="card detail skeleton tall"></div>

    <div v-else-if="error" class="card empty">
      <p>{{ error }}</p>
      <button class="btn btn-primary" @click="load()">Try again</button>
    </div>

    <article v-else-if="order" class="card detail">
      <header class="detail-head">
        <div>
          <h1>Order {{ shortNo(order.orderNo) }}</h1>
          <p class="muted small">No. {{ order.orderNo }} · {{ dateTime(order.createTime) }}</p>
        </div>
        <StatusBadge :status="order.status" />
      </header>

      <ol v-if="order.status !== 'CANCELLED'" class="steps">
        <li v-for="(s, i) in STEPS" :key="s.status" :class="{ done: i <= stepIndex, current: i === stepIndex }">
          <span class="step-dot"></span>{{ s.label }}
        </li>
      </ol>
      <p v-else class="notice">
        This order was cancelled. Its drinks went back to the store{{ order.couponId ? ' and the coupon to your wallet' : '' }}.
      </p>

      <div v-if="showCode" class="pickup">
        <span class="muted">Pickup code</span>
        <strong class="pickup-code">{{ order.pickupCode }}</strong>
        <span class="muted small">
          {{ order.status === 'READY' ? 'Your drinks are ready. Show this code at the counter.' : 'Show this code when your drinks are ready.' }}
        </span>
      </div>

      <ul class="lines">
        <li v-for="item in order.items" :key="`${item.drinkId}-${item.size}`">
          <span>{{ item.drinkName }} <span class="muted">{{ item.size }} × {{ item.quantity }}</span></span>
          <span>{{ money(item.subTotal) }}</span>
        </li>
      </ul>

      <dl class="totals">
        <div><dt>Subtotal</dt><dd>{{ money(order.totalAmount) }}</dd></div>
        <div v-if="Number(order.discountAmount)"><dt>Coupon</dt><dd>−{{ money(order.discountAmount) }}</dd></div>
        <div class="total"><dt>{{ order.payTime ? 'Paid' : order.status === 'CANCELLED' ? 'Total' : 'To pay' }}</dt><dd>{{ money(order.payAmount) }}</dd></div>
      </dl>

      <div v-if="order.status === 'CREATED' && isOwner" class="pay-box">
        <p v-if="payLeft" class="muted">
          Pay within <strong class="countdown">{{ payLeft }}</strong> or the order is cancelled automatically.
        </p>
        <p v-else class="muted">Payment time is over. The order is being cancelled.</p>
        <p v-if="lowBalance" class="notice notice-warn">
          Your wallet has {{ money(session.user.walletBalance) }}, less than {{ money(order.payAmount) }}.
        </p>
        <div class="actions">
          <button class="btn btn-primary" :disabled="!!busy" @click="pay">
            {{ busy === 'pay' ? 'Paying…' : `Pay ${money(order.payAmount)} from wallet` }}
          </button>
          <button class="btn btn-ghost" :disabled="!!busy" @click="cancel">
            {{ busy === 'cancel' ? 'Cancelling…' : 'Cancel order' }}
          </button>
        </div>
      </div>
    </article>
  </section>
</template>
