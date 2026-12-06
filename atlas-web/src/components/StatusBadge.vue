<script setup>
import { computed } from 'vue'
import { STATUS } from '../format'

const props = defineProps({ status: { type: String, required: true } })
const meta = computed(() => STATUS[props.status] || { label: props.status, tone: 'muted' })
</script>

<template>
  <span class="badge" :class="`badge-${meta.tone}`">{{ meta.label }}</span>
</template>
