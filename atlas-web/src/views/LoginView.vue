<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api } from '../api'
import { saveSession, homeFor } from '../session'

const route = useRoute()
const router = useRouter()

const username = ref('')
const password = ref('')
const loading = ref(false)
const error = ref('')

// Seed accounts (db/init), all with password 123456. Shown to make the demo quick.
const demoAccounts = [
  { username: 'alice', note: 'customer, ¥200, coupons' },
  { username: 'bob', note: 'customer, ¥100' },
  { username: 'charlie', note: 'frozen account' },
  { username: 'barista', note: 'barista queue' },
]

function useAccount(name) {
  username.value = name
  password.value = '123456'
  error.value = ''
}

async function submit() {
  if (!username.value || !password.value) {
    error.value = 'Enter your username and password'
    return
  }
  loading.value = true
  error.value = ''
  try {
    const { token, user } = await api.login(username.value.trim(), password.value)
    saveSession(token, user)
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : null
    router.replace(redirect && redirect !== '/login' ? redirect : homeFor(user))
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <section class="login">
    <div class="login-card card">
      <div class="login-brand">
        <span class="brand-mark big" aria-hidden="true">☕</span>
        <h1>Atlas Coffee</h1>
        <p class="muted">Order ahead, pick up with your code.</p>
      </div>

      <p v-if="route.query.expired" class="notice notice-warn">Your session has expired. Please log in again.</p>

      <form class="form" @submit.prevent="submit">
        <label>
          Username
          <input v-model="username" autocomplete="username" autofocus />
        </label>
        <label>
          Password
          <input v-model="password" type="password" autocomplete="current-password" />
        </label>
        <p v-if="error" class="field-error">{{ error }}</p>
        <button class="btn btn-primary btn-block" :disabled="loading">
          {{ loading ? 'Logging in…' : 'Log in' }}
        </button>
      </form>

      <div class="demo-accounts">
        <p class="muted small">Demo accounts (password 123456)</p>
        <div class="chips">
          <button v-for="a in demoAccounts" :key="a.username" type="button" class="chip" @click="useAccount(a.username)">
            <strong>{{ a.username }}</strong>
            <span>{{ a.note }}</span>
          </button>
        </div>
      </div>
    </div>
  </section>
</template>
