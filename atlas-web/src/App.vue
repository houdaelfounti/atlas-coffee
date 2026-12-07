<script setup>
import { watchEffect } from 'vue'
import AppHeader from './components/AppHeader.vue'
import ToastHost from './components/ToastHost.vue'
import { isBarista, session } from './session'
import { startOrderAlerts, stopOrderAlerts } from './orderAlerts'

// Customers hear about a ready order on any page; baristas have their own board.
watchEffect(() => {
  if (session.token && session.user && !isBarista()) startOrderAlerts()
  else stopOrderAlerts()
})
</script>

<template>
  <AppHeader v-if="session.token" />
  <main class="page">
    <RouterView />
  </main>
  <ToastHost />
</template>
