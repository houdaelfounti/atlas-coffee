<script setup>
import { onMounted, ref } from 'vue'
import { api } from '../api'
import { dateTime, itemsSummary, money, shortNo } from '../format'
import StatusBadge from '../components/StatusBadge.vue'

const loading = ref(true)
const error = ref('')
const orders = ref([])

async function load() {
  loading.value = true
  error.value = ''
  try {
    orders.value = await api.myOrders()
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <section class="narrow">
    <div class="page-head">
      <h1>My orders</h1>
      <button class="btn btn-ghost btn-sm" :disabled="loading" @click="load">Refresh</button>
    </div>

    <div v-if="loading" class="stack">
      <div v-for="n in 3" :key="n" class="card order-row skeleton"></div>
    </div>

    <div v-else-if="error" class="card empty">
      <p>{{ error }}</p>
      <button class="btn btn-primary" @click="load">Try again</button>
    </div>

    <div v-else-if="!orders.length" class="card empty">
      <p>No orders yet.</p>
      <RouterLink to="/menu" class="btn btn-primary">Browse the menu</RouterLink>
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
          <span v-if="o.pickupCode" class="code-chip">Code {{ o.pickupCode }}</span>
        </div>
      </RouterLink>
    </div>
  </section>
</template>
