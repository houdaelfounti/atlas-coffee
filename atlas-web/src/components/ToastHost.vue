<script setup>
import { toasts, dismiss } from '../toast'
</script>

<template>
  <div class="toasts" aria-live="polite">
    <div v-for="t in toasts" :key="t.id" class="toast" :class="`toast-${t.type}`" @click="dismiss(t.id)">
      {{ t.message }}
    </div>
  </div>
</template>
