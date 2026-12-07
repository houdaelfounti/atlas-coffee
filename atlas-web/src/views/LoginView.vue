<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { api } from '../api'
import { errorMessage } from '../i18n'
import { saveSession, homeFor } from '../session'
import LanguageSwitch from '../components/LanguageSwitch.vue'

const route = useRoute()
const router = useRouter()
const { t } = useI18n()

const username = ref('')
const password = ref('')
const loading = ref(false)
const error = ref('')

// Seed accounts (db/init), all with password 123456. Shown to make the demo quick.
const demoAccounts = ['alice', 'bob', 'charlie', 'barista']

function useAccount(name) {
  username.value = name
  password.value = '123456'
  error.value = ''
}

async function submit() {
  if (!username.value || !password.value) {
    error.value = t('login.missing')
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
    error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <section class="login">
    <div class="login-card card">
      <LanguageSwitch class="login-lang" />
      <div class="login-brand">
        <span class="brand-mark big" aria-hidden="true">☕</span>
        <h1>{{ t('app.name') }}</h1>
        <p class="muted">{{ t('app.tagline') }}</p>
      </div>

      <p v-if="route.query.expired" class="notice notice-warn">{{ t('login.expired') }}</p>

      <form class="form" @submit.prevent="submit">
        <label>
          {{ t('login.username') }}
          <input v-model="username" autocomplete="username" autofocus />
        </label>
        <label>
          {{ t('login.password') }}
          <input v-model="password" type="password" autocomplete="current-password" />
        </label>
        <p v-if="error" class="field-error">{{ error }}</p>
        <button class="btn btn-primary btn-block" :disabled="loading">
          {{ loading ? t('login.submitting') : t('login.submit') }}
        </button>
      </form>

      <div class="demo-accounts">
        <p class="muted small">{{ t('login.demoTitle') }}</p>
        <div class="chips">
          <button v-for="name in demoAccounts" :key="name" type="button" class="chip" @click="useAccount(name)">
            <strong>{{ name }}</strong>
            <span>{{ t(`login.demo.${name}`) }}</span>
          </button>
        </div>
      </div>
    </div>
  </section>
</template>
