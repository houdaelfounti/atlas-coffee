<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { session, clearSession, isBarista } from '../session'
import { api, refreshUser } from '../api'
import { money } from '../format'
import { season } from '../events'
import LanguageSwitch from './LanguageSwitch.vue'

const router = useRouter()
const route = useRoute()
const { t } = useI18n()

// Staff: how many support requests wait for an answer (badge on the Support link).
const openRequests = ref(0)
let timer = null

async function countRequests() {
  try {
    openRequests.value = (await api.inboxCount()).open
  } catch {
    // The assistant service may be down; the badge just stays as it was.
  }
}

// On wide screens the account details sit in the bar. On narrower screens (CSS, <= 1080 px) they fold
// into a menu behind the avatar button, so the bar stays one row of fixed height at every width.
const menuOpen = ref(false)
const accountEl = ref(null)
const toggleEl = ref(null)
const initial = computed(() => (session.user?.username || '?').charAt(0).toUpperCase())

// While an event runs, customers get a link to its calendar: star and name on wide screens, only the
// star from 940 px down (CSS), so the bar stays one row at every width.
const eventLabel = computed(() => {
  const theme = season.event?.theme
  return theme ? t(`event.nav.${theme}`, t('event.nav.default')) : ''
})
const showEvent = computed(() => !!season.event && !isBarista())

function closeMenu(returnFocus = false) {
  if (!menuOpen.value) return
  menuOpen.value = false
  if (returnFocus) toggleEl.value?.focus()
}

function onPointerDown(e) {
  if (menuOpen.value && accountEl.value && !accountEl.value.contains(e.target)) closeMenu()
}

function onKeyDown(e) {
  if (e.key === 'Escape') closeMenu(true)
}

watch(() => route.fullPath, () => closeMenu())

// The balance in the stored session may be old (another tab paid, or the data was reset).
onMounted(() => {
  refreshUser().catch(() => {})
  if (isBarista()) {
    countRequests()
    timer = setInterval(countRequests, 15000)
  }
  document.addEventListener('pointerdown', onPointerDown)
  document.addEventListener('keydown', onKeyDown)
})
onUnmounted(() => {
  clearInterval(timer)
  document.removeEventListener('pointerdown', onPointerDown)
  document.removeEventListener('keydown', onKeyDown)
})

function logout() {
  menuOpen.value = false
  clearSession()
  router.push('/login')
}
</script>

<template>
  <header class="topbar">
    <div class="topbar-inner">
      <RouterLink :to="isBarista() ? '/barista' : '/menu'" class="brand" :aria-label="t('app.name')">
        <span class="brand-mark" aria-hidden="true">☕</span>
        <span class="brand-name">{{ t('app.name') }}</span>
      </RouterLink>

      <nav class="nav">
        <template v-if="isBarista()">
          <RouterLink to="/barista">{{ t('nav.queue') }}</RouterLink>
          <RouterLink to="/support">
            {{ t('nav.support') }}<span v-if="openRequests" class="nav-badge">{{ openRequests }}</span>
          </RouterLink>
          <RouterLink to="/spaces">{{ t('nav.spaces') }}</RouterLink>
        </template>
        <template v-else>
          <RouterLink to="/menu">{{ t('nav.menu') }}</RouterLink>
          <RouterLink to="/orders">
            <span class="label-long">{{ t('nav.orders') }}</span><span class="label-short">{{ t('nav.ordersShort') }}</span>
          </RouterLink>
          <RouterLink to="/rewards" class="nav-rewards">{{ t('nav.rewards') }}</RouterLink>
          <RouterLink to="/spaces">{{ t('nav.spaces') }}</RouterLink>
          <RouterLink v-if="showEvent" to="/event" class="nav-event" :title="eventLabel" :aria-label="eventLabel">
            <span class="nav-event-mark" aria-hidden="true">★</span><span class="nav-event-label">{{ eventLabel }}</span>
          </RouterLink>
        </template>
      </nav>

      <div ref="accountEl" class="account">
        <RouterLink v-if="!isBarista() && session.user" to="/wallet" class="wallet wallet-link" :title="t('nav.topUp')">
          {{ money(session.user.walletBalance) }}
        </RouterLink>
        <button
          ref="toggleEl"
          type="button"
          class="account-toggle"
          :aria-label="t('nav.account')"
          aria-haspopup="true"
          :aria-expanded="menuOpen"
          aria-controls="account-menu"
          @click="menuOpen = !menuOpen"
        >
          <span class="avatar" aria-hidden="true">{{ initial }}</span>
        </button>
        <div id="account-menu" class="account-menu" :class="{ open: menuOpen }">
          <span class="who">
            <span class="who-name">{{ session.user?.username }}</span>
            <small v-if="isBarista()" class="role">{{ t('nav.barista') }}</small>
            <small v-else class="role role-customer">{{ t('nav.customer') }}</small>
          </span>
          <RouterLink v-if="!isBarista() && session.user" to="/wallet" class="account-wallet" @click="menuOpen = false">
            <span class="account-label">{{ t('nav.wallet') }}</span>
            <span class="wallet">{{ money(session.user.walletBalance) }}</span>
          </RouterLink>
          <RouterLink v-if="!isBarista()" to="/rewards" class="account-rewards" @click="menuOpen = false">
            <span class="account-label">{{ t('nav.rewards') }}</span><span aria-hidden="true">›</span>
          </RouterLink>
          <div class="account-lang">
            <span class="account-label">{{ t('app.language') }}</span>
            <LanguageSwitch />
          </div>
          <button class="btn btn-ghost btn-sm logout" @click="logout">{{ t('nav.logout') }}</button>
        </div>
      </div>
    </div>
  </header>
</template>
