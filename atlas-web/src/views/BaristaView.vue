<script setup>
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import { api } from '../api'
import { itemsSummary, shortNo, time } from '../format'
import { toast, toastError } from '../toast'

const COLUMNS = [
  { status: 'PAID', title: 'To prepare', action: 'Start preparing' },
  { status: 'PREPARING', title: 'Preparing', action: 'Mark ready' },
  { status: 'READY', title: 'Waiting for pickup', action: 'Hand over' },
]

const orders = ref([])
const loading = ref(true)
const error = ref('')
const busy = reactive({}) // orderNo -> true while a call runs
const codes = reactive({}) // orderNo -> code typed by the barista
let timer = null

async function load({ quiet = false } = {}) {
  if (!quiet) loading.value = true
  try {
    orders.value = await api.queue()
    error.value = ''
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  load()
  // New paid orders appear without a reload.
  timer = setInterval(() => load({ quiet: true }), 3000)
})

onUnmounted(() => clearInterval(timer))

const byStatus = computed(() => {
  const groups = { PAID: [], PREPARING: [], READY: [] }
  for (const o of orders.value) groups[o.status]?.push(o)
  return groups
})

async function advance(order) {
  busy[order.orderNo] = true
  try {
    if (order.status === 'PAID') {
      await api.prepare(order.orderNo)
    } else if (order.status === 'PREPARING') {
      await api.ready(order.orderNo)
    } else if (order.status === 'READY') {
      const code = (codes[order.orderNo] || '').trim()
      if (!/^\d{4}$/.test(code)) {
        toast('Ask the customer for their 4-digit pickup code', 'warn')
        return
      }
      await api.pickup(order.orderNo, code)
      delete codes[order.orderNo]
      toast(`Order ${shortNo(order.orderNo)} handed over.`, 'success')
    }
    await load({ quiet: true })
  } catch (e) {
    toastError(e)
    await load({ quiet: true })
  } finally {
    delete busy[order.orderNo]
  }
}
</script>

<template>
  <section>
    <div class="page-head">
      <h1>Barista queue</h1>
      <span class="muted small">Updates every 3 seconds</span>
    </div>

    <div v-if="loading" class="board">
      <div v-for="c in COLUMNS" :key="c.status" class="column skeleton tall"></div>
    </div>

    <div v-else-if="error && !orders.length" class="card empty">
      <p>{{ error }}</p>
      <button class="btn btn-primary" @click="load()">Try again</button>
    </div>

    <div v-else class="board">
      <section v-for="c in COLUMNS" :key="c.status" class="column">
        <h2>{{ c.title }} <span class="count">{{ byStatus[c.status].length }}</span></h2>

        <p v-if="!byStatus[c.status].length" class="muted small">Nothing here.</p>

        <article v-for="o in byStatus[c.status]" :key="o.orderNo" class="card ticket">
          <div class="ticket-head">
            <strong>{{ shortNo(o.orderNo) }}</strong>
            <span class="muted small">paid {{ time(o.payTime) }}</span>
          </div>
          <ul class="ticket-items">
            <li v-for="item in o.items" :key="`${item.drinkId}-${item.size}`">
              {{ item.quantity }} × {{ item.drinkName }} <span class="muted">{{ item.size }}</span>
            </li>
          </ul>
          <span class="sr-only">{{ itemsSummary(o.items) }}</span>

          <form v-if="c.status === 'READY'" class="handover" @submit.prevent="advance(o)">
            <input
              v-model="codes[o.orderNo]"
              inputmode="numeric"
              maxlength="4"
              placeholder="Pickup code"
              aria-label="Pickup code from the customer"
            />
            <button class="btn btn-primary btn-sm" :disabled="busy[o.orderNo]">
              {{ busy[o.orderNo] ? '…' : c.action }}
            </button>
          </form>
          <button v-else class="btn btn-primary btn-sm btn-block" :disabled="busy[o.orderNo]" @click="advance(o)">
            {{ busy[o.orderNo] ? '…' : c.action }}
          </button>
        </article>
      </section>
    </div>
  </section>
</template>
