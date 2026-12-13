<script setup>
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import { loc } from '../i18n'
import { season } from '../events'

// The running event on the menu and the Rewards page: where we are in it, today's door, double beans.
const props = defineProps({ compact: { type: Boolean, default: false } })
const { t, te } = useI18n()

const e = computed(() => season.event)
const doorToday = computed(() => e.value && e.value.day <= e.value.doors)
const countdown = computed(() => {
  if (!e.value) return ''
  const key = `event.countdown.${e.value.theme}`
  return te(key) ? t(key, { n: e.value.daysLeft }, e.value.daysLeft) : t('event.countdown.default', { n: e.value.daysLeft }, e.value.daysLeft)
})
</script>

<template>
  <section v-if="e" class="event-banner" :class="[`event-${e.theme}`, { compact: props.compact }]" :aria-label="loc(e.name)">
    <div class="event-banner-text">
      <p class="event-kicker">
        <span aria-hidden="true">★</span> {{ t('event.dayOf', { day: e.day, days: e.days }) }} · {{ countdown }}
      </p>
      <h2>{{ loc(e.name) }}</h2>
      <p v-if="!props.compact" class="event-tagline">{{ loc(e.tagline) }}</p>
      <p v-if="e.doubleBeansToday" class="event-double">{{ t('event.doubleToday') }}</p>
    </div>
    <RouterLink v-if="doorToday" to="/event" class="btn event-cta">{{ t('event.openToday', { day: e.day }) }}</RouterLink>
    <RouterLink v-else to="/event" class="btn event-cta">{{ t('event.seeCalendar') }}</RouterLink>
  </section>
</template>
