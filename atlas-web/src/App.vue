<script setup>
import { computed, watchEffect } from 'vue'
import AppHeader from './components/AppHeader.vue'
import ChatWidget from './components/ChatWidget.vue'
import ToastHost from './components/ToastHost.vue'
import { isBarista, session } from './session'
import { startOrderAlerts, stopOrderAlerts } from './orderAlerts'
import { resetForUser, startTicketPolling, stopTicketPolling } from './assistant'
import { resetRewards } from './rewards'

const customer = computed(() => !!(session.token && session.user && !isBarista()))

// Customers hear about a ready order and a staff reply on any page; baristas have their own pages.
watchEffect(() => {
  resetForUser(customer.value ? session.user.id : null)
  resetRewards(customer.value ? session.user.id : null)
  if (customer.value) {
    startOrderAlerts()
    startTicketPolling()
  } else {
    stopOrderAlerts()
    stopTicketPolling()
  }
})
</script>

<template>
  <AppHeader v-if="session.token" />
  <main class="page">
    <RouterView />
  </main>
  <ChatWidget v-if="customer" />
  <ToastHost />
</template>
