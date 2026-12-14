<script setup>
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { api } from '../api'
import { errorMessage, loc, locOther } from '../i18n'
import { optionsSummary, shortNo, time } from '../format'
import { toast, toastError } from '../toast'

const COLUMNS = ['PAID', 'PREPARING', 'READY']
const { t } = useI18n()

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
    error.value = errorMessage(e)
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
        toast(t('barista.askCode'), 'warn')
        return
      }
      await api.pickup(order.orderNo, code)
      delete codes[order.orderNo]
      toast(t('barista.handedOver', { no: shortNo(order.orderNo) }), 'success')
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
      <h1>{{ t('barista.title') }}</h1>
      <span class="muted small">{{ t('barista.updates') }}</span>
    </div>

    <div v-if="loading" class="board">
      <div v-for="c in COLUMNS" :key="c" class="column skeleton tall"></div>
    </div>

    <div v-else-if="error && !orders.length" class="card empty">
      <p>{{ error }}</p>
      <button class="btn btn-primary" @click="load()">{{ t('app.tryAgain') }}</button>
    </div>

    <div v-else class="board">
      <section v-for="c in COLUMNS" :key="c" class="column">
        <h2>{{ t(`barista.columns.${c}`) }} <span class="count">{{ byStatus[c].length }}</span></h2>

        <p v-if="!byStatus[c].length" class="muted small">{{ t('barista.empty') }}</p>

        <article v-for="o in byStatus[c]" :key="o.orderNo" class="card ticket">
          <div class="ticket-head">
            <strong>{{ shortNo(o.orderNo) }}</strong>
            <span class="muted small">{{ t('barista.paidAt', { time: time(o.payTime) }) }}</span>
          </div>
          <ul class="ticket-items">
            <li v-for="(item, i) in o.items" :key="i">
              <span class="ticket-qty">{{ item.quantity }} ×</span>
              <div>
                <strong>{{ loc(item.drinkName) }}</strong>
                <span v-if="locOther(item.drinkName)" class="ticket-alt">{{ locOther(item.drinkName) }}</span>
                <div v-if="item.options.length" class="ticket-options">{{ optionsSummary(item.options) }}</div>
              </div>
            </li>
          </ul>

          <form v-if="c === 'READY'" class="handover" @submit.prevent="advance(o)">
            <input
              v-model="codes[o.orderNo]"
              inputmode="numeric"
              maxlength="4"
              :placeholder="t('barista.codePlaceholder')"
              :aria-label="t('barista.codeLabel')"
            />
            <button class="btn btn-primary btn-sm" :disabled="busy[o.orderNo]">
              {{ busy[o.orderNo] ? '…' : t(`barista.actions.${c}`) }}
            </button>
          </form>
          <button v-else class="btn btn-primary btn-sm btn-block" :disabled="busy[o.orderNo]" @click="advance(o)">
            {{ busy[o.orderNo] ? '…' : t(`barista.actions.${c}`) }}
          </button>
        </article>
      </section>
    </div>
  </section>
</template>
