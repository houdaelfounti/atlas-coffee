<script setup>
import { onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { api } from '../api'
import { errorMessage } from '../i18n'
import { dateTime, itemsSummary, money, shortNo } from '../format'
import StatusBadge from '../components/StatusBadge.vue'

const { t } = useI18n()

const loading = ref(true)
const error = ref('')
const orders = ref([])

async function load() {
  loading.value = true
  error.value = ''
  try {
    orders.value = await api.myOrders()
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <section class="narrow">
    <div class="page-head">
      <h1>{{ t('orders.title') }}</h1>
      <button class="btn btn-ghost btn-sm" :disabled="loading" @click="load">{{ t('app.refresh') }}</button>
    </div>

    <div v-if="loading" class="stack">
      <div v-for="n in 3" :key="n" class="card order-row skeleton"></div>
    </div>

    <div v-else-if="error" class="card empty">
      <p>{{ error }}</p>
      <button class="btn btn-primary" @click="load">{{ t('app.tryAgain') }}</button>
    </div>

    <div v-else-if="!orders.length" class="card empty">
      <p>{{ t('orders.empty') }}</p>
      <RouterLink to="/menu" class="btn btn-primary">{{ t('orders.browse') }}</RouterLink>
    </div>

    <div v-else class="stack">
      <RouterLink v-for="o in orders" :key="o.orderNo" :to="`/orders/${o.orderNo}`" class="card order-row">
        <div>
          <div class="order-row-head">
            <strong>{{ shortNo(o.orderNo) }}</strong>
            <StatusBadge :status="o.status" />
          </div>
          <p class="muted small">{{ dateTime(o.createTime) }} · {{ itemsSummary(o.items) }}</p>
        </div>
        <div class="order-row-side">
          <strong>{{ money(o.payAmount) }}</strong>
          <span v-if="o.pickupCode" class="code-chip">{{ t('orders.code', { code: o.pickupCode }) }}</span>
        </div>
      </RouterLink>
    </div>
  </section>
</template>
