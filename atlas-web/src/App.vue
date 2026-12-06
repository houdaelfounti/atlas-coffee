<script setup>
import AppHeader from './components/AppHeader.vue'
import ToastHost from './components/ToastHost.vue'
import { session } from './session'
</script>

<template>
  <AppHeader v-if="session.token" />
  <main class="page">
    <RouterView />
  </main>
  <ToastHost />
</template>
