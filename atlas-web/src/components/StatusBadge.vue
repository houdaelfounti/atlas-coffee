<script setup>
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import { STATUS_TONE } from '../format'

const props = defineProps({ status: { type: String, required: true } })
const { t, te } = useI18n()
const tone = computed(() => STATUS_TONE[props.status] || 'muted')
const label = computed(() => (te(`status.${props.status}`) ? t(`status.${props.status}`) : props.status))
</script>

<template>
  <span class="badge" :class="`badge-${tone}`">{{ label }}</span>
</template>
