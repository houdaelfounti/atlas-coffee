<script setup>
import { computed, watchEffect } from 'vue'
import AppHeader from './components/AppHeader.vue'
import ChatWidget from './components/ChatWidget.vue'
import ToastHost from './components/ToastHost.vue'
import { isBarista, session } from './session'
import { startOrderAlerts, stopOrderAlerts } from './orderAlerts'
import { resetForUser, startTicketPolling, stopTicketPolling } from './assistant'
import { resetRewards } from './rewards'
import { season, startEvents, stopEvents } from './events'
import SeasonalDecor from './components/SeasonalDecor.vue'
import BeanField from './components/BeanField.vue'

const customer = computed(() => !!(session.token && session.user && !isBarista()))

// The seasonal theme is for everyone who is logged in (staff see the festive look too).
watchEffect(() => (session.token ? startEvents() : stopEvents()))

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
  <BeanField />
  <AppHeader v-if="session.token" />
  <main class="page">
    <!-- A short fade-and-rise between pages; keyed by path, so ?drink= links on the menu do not re-render it. -->
    <RouterView v-slot="{ Component, route: current }">
      <Transition name="page" mode="out-in">
        <component :is="Component" :key="current.path" />
      </Transition>
    </RouterView>
  </main>
  <ChatWidget v-if="customer" />
  <ToastHost />
  <SeasonalDecor v-if="season.event?.theme === 'christmas'" />
</template>
