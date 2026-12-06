<script setup>
import { onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { session, clearSession, isBarista } from '../session'
import { refreshUser } from '../api'
import { money } from '../format'

const router = useRouter()

// The balance in the stored session may be old (another tab paid, or the data was reset).
onMounted(() => {
  refreshUser().catch(() => {})
})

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
        <span>Atlas Coffee</span>
      </RouterLink>

      <nav class="nav">
        <template v-if="isBarista()">
          <RouterLink to="/barista">Queue</RouterLink>
        </template>
        <template v-else>
          <RouterLink to="/menu">Menu</RouterLink>
          <RouterLink to="/orders">My orders</RouterLink>
        </template>
      </nav>

      <div class="account">
        <span v-if="!isBarista() && session.user" class="wallet" title="Wallet balance">
          {{ money(session.user.walletBalance) }}
        </span>
        <span class="who">
          {{ session.user?.username }}
          <small v-if="isBarista()" class="role">barista</small>
        </span>
        <button class="btn btn-ghost btn-sm" @click="logout">Log out</button>
      </div>
    </div>
  </header>
</template>
