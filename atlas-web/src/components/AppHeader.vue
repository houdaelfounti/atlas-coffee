<script setup>
import { onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { session, clearSession, isBarista } from '../session'
import { api, refreshUser } from '../api'
import { money } from '../format'
import LanguageSwitch from './LanguageSwitch.vue'

const router = useRouter()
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

// The balance in the stored session may be old (another tab paid, or the data was reset).
onMounted(() => {
  refreshUser().catch(() => {})
  if (isBarista()) {
    countRequests()
    timer = setInterval(countRequests, 15000)
  }
})
onUnmounted(() => clearInterval(timer))

function logout() {
  clearSession()
  router.push('/login')
}
</script>

<template>
  <header class="topbar">
    <div class="topbar-inner">
      <RouterLink :to="isBarista() ? '/barista' : '/menu'" class="brand">
        <span class="brand-mark" aria-hidden="true">☕</span>
        <span>{{ t('app.name') }}</span>
      </RouterLink>

      <nav class="nav">
        <template v-if="isBarista()">
          <RouterLink to="/barista">{{ t('nav.queue') }}</RouterLink>
          <RouterLink to="/support">
            {{ t('nav.support') }}<span v-if="openRequests" class="nav-badge">{{ openRequests }}</span>
          </RouterLink>
        </template>
        <template v-else>
          <RouterLink to="/menu">{{ t('nav.menu') }}</RouterLink>
          <RouterLink to="/orders">{{ t('nav.orders') }}</RouterLink>
        </template>
      </nav>

      <div class="account">
        <LanguageSwitch />
        <span v-if="!isBarista() && session.user" class="wallet" :title="t('nav.wallet')">
          {{ money(session.user.walletBalance) }}
        </span>
        <span class="who">
          {{ session.user?.username }}
          <small v-if="isBarista()" class="role">{{ t('nav.barista') }}</small>
        </span>
        <button class="btn btn-ghost btn-sm" @click="logout">{{ t('nav.logout') }}</button>
      </div>
    </div>
  </header>
</template>
