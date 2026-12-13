<script setup>
import { computed, onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { api } from '../api'
import { errorMessage, loc, localeTag } from '../i18n'
import { calendarDay } from '../format'
import { toast, toastError } from '../toast'
import { loadRewards, rewards } from '../rewards'
import { loadEvent } from '../events'

// The advent calendar (service-promo): one door a day, for Atlas Rewards members, on its own day only.
// The server decides everything (which door is today, the gift, once per customer); this page shows it.
const { t, te } = useI18n()

const loading = ref(true)
const loadError = ref('')
const calendar = ref(null)
const opening = ref(0)
const justOpened = ref(0)

const event = computed(() => calendar.value?.event)
const doors = computed(() => calendar.value?.doors || [])
const member = computed(() => !!rewards.status?.member)
const countdown = computed(() => {
  const e = event.value
  if (!e) return ''
  const key = `event.countdown.${e.theme}`
  return te(key) ? t(key, { n: e.daysLeft }, e.daysLeft) : t('event.countdown.default', { n: e.daysLeft }, e.daysLeft)
})
const doubleDays = computed(() => (event.value?.doubleBeansDays || []).map((d) => calendarDay(d, localeTag())).join(', '))

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const [cal] = await Promise.all([api.advent(), loadRewards()])
    calendar.value = cal
    loadEvent()
  } catch (e) {
    loadError.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}

onMounted(load)

async function open(door) {
  opening.value = door.day
  try {
    const opened = await api.openDoor(door.day)
    calendar.value.doors = doors.value.map((d) => (d.day === opened.day ? opened : d))
    calendar.value.opened = doors.value.filter((d) => d.state === 'OPENED').length
    justOpened.value = opened.day
    toast(t('event.opened', { day: opened.day, gift: giftText(opened.gift) }), 'success')
    loadRewards()
  } catch (e) {
    toastError(e)
    // The day may have changed, or the door was opened in another tab: show the server's view.
    if ([1017, 1018].includes(e.code)) load()
  } finally {
    opening.value = 0
  }
}

function giftText(gift) {
  if (!gift) return ''
  const parts = []
  if (gift.beans > 0) parts.push(t('event.giftBeans', { beans: gift.beans }))
  if (gift.couponCode) {
    parts.push(gift.couponName ? t('event.giftCoupon', { name: loc(gift.couponName) }) : gift.couponCode)
  }
  return parts.join(' + ')
}

function doorLabel(door) {
  const day = calendarDay(door.date, localeTag())
  switch (door.state) {
    case 'OPENED':
      return t('event.doorOpenedLabel', { day: door.day, gift: giftText(door.gift) })
    case 'TODAY':
      return t('event.doorTodayLabel', { day: door.day })
    case 'MISSED':
      return t('event.doorMissedLabel', { day: door.day, date: day })
    default:
      return t('event.doorLockedLabel', { day: door.day, date: day })
  }
}
</script>

<template>
  <section class="event-page">
    <div v-if="loading" class="doors">
      <div v-for="n in 12" :key="n" class="door skeleton"></div>
    </div>

    <div v-else-if="loadError" class="card empty">
      <p>{{ loadError }}</p>
      <button class="btn btn-primary" @click="load">{{ t('app.tryAgain') }}</button>
    </div>

    <div v-else-if="!event" class="card empty">
      <p>{{ t('event.none') }}</p>
      <RouterLink to="/menu" class="btn btn-primary">{{ t('event.backToMenu') }}</RouterLink>
    </div>

    <template v-else>
      <header class="event-hero" :class="`event-${event.theme}`">
        <p class="event-kicker"><span aria-hidden="true">★</span> {{ t('event.dayOf', { day: event.day, days: event.days }) }} · {{ countdown }}</p>
        <h1>{{ loc(event.name) }}</h1>
        <p class="event-tagline">{{ loc(event.tagline) }}</p>
        <p v-if="event.doubleBeansToday" class="event-double">{{ t('event.doubleToday') }}</p>
        <p v-else-if="doubleDays" class="event-note">{{ t('event.doubleOn', { days: doubleDays }) }}</p>
        <p class="event-progress">{{ t('event.openedCount', { n: calendar.opened, total: doors.length }) }}</p>
      </header>

      <p v-if="!member" class="notice notice-info join-notice">
        {{ t('event.membersOnly') }}
        <RouterLink to="/rewards" class="btn btn-primary btn-sm">{{ t('event.joinToOpen') }}</RouterLink>
      </p>

      <ol class="doors" :aria-label="t('event.calendar')">
        <li
          v-for="door in doors"
          :key="door.day"
          class="door"
          :class="[`door-${door.state.toLowerCase()}`, { 'just-opened': justOpened === door.day }]"
          :aria-label="doorLabel(door)"
        >
          <span class="door-number" aria-hidden="true">{{ door.day }}</span>
          <span class="door-date" aria-hidden="true">{{ calendarDay(door.date, localeTag()) }}</span>

          <template v-if="door.state === 'OPENED'">
            <span class="door-gift">
              <strong v-if="door.gift.beans > 0">{{ t('event.giftBeans', { beans: door.gift.beans }) }}</strong>
              <span v-if="door.gift.couponCode" class="door-coupon">
                {{ door.gift.couponName ? loc(door.gift.couponName) : door.gift.couponCode }}
                <small v-if="door.gift.validDays" class="muted">· {{ t('event.validDays', { n: door.gift.validDays }, door.gift.validDays) }}</small>
              </span>
            </span>
          </template>
          <button
            v-else-if="door.state === 'TODAY'"
            type="button"
            class="btn btn-sm door-open"
            :disabled="!member || opening === door.day"
            @click="open(door)"
          >
            {{ opening === door.day ? t('event.opening') : t('event.open') }}
          </button>
          <span v-else-if="door.state === 'MISSED'" class="door-state">{{ t('event.missed') }}</span>
          <span v-else class="door-state">{{ t('event.locked') }}</span>
        </li>
      </ol>

      <h2 class="event-heading">{{ t('event.rulesTitle') }}</h2>
      <ul class="card how-list">
        <li>{{ t('event.rule1') }}</li>
        <li>{{ t('event.rule2') }}</li>
        <li>{{ t('event.rule3') }}</li>
        <li v-if="doubleDays">{{ t('event.rule4', { days: doubleDays }) }}</li>
      </ul>
    </template>
  </section>
</template>
