<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { api } from '../api'
import { errorMessage } from '../i18n'
import { dateTime, money, yuan } from '../format'
import { toast, toastError } from '../toast'
import { newRequestId } from '../rewards'
import { session, updateUser } from '../session'

const { t } = useI18n()
const route = useRoute()

const wallet = ref(null)
const loading = ref(true)
const error = ref('')
// The amount waiting for "Confirm", with the request id that stays the same for that intent:
// a double click or a retry sends the same id, and service-user adds the money once.
const confirming = ref(null)
const busy = ref(false)

// Coming from an order that could not be paid: show what it needs and the way back.
const backTo = computed(() => {
  const back = route.query.back
  return typeof back === 'string' && /^\/orders\/[A-Za-z0-9]+$/.test(back) ? back : null
})
const needed = computed(() => {
  const n = Number(route.query.need)
  return backTo.value && Number.isFinite(n) && n > 0 ? n : null
})
const enough = computed(() => wallet.value && needed.value != null && Number(wallet.value.balance) >= needed.value)
const afterTopUp = computed(() =>
  confirming.value ? Number(wallet.value.balance) + Number(confirming.value.option.total) : 0,
)

async function load() {
  error.value = ''
  try {
    const w = await api.wallet()
    wallet.value = w
    if (session.user) updateUser({ ...session.user, walletBalance: w.balance })
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}

onMounted(load)

function choose(option) {
  if (!option.allowed || busy.value) return
  if (confirming.value?.option.amount === option.amount) return
  confirming.value = { option, requestId: newRequestId() }
}

async function topUp() {
  const pending = confirming.value
  if (!pending || busy.value) return
  busy.value = true
  try {
    const r = await api.topUp(pending.option.amount, pending.requestId)
    toast(t('wallet.done', { total: yuan(Number(r.amount) + Number(r.bonus)) }), 'success')
    confirming.value = null
    await load()
  } catch (e) {
    toastError(e)
    // Over the limit (another tab topped up meanwhile): show the amounts that still fit.
    if (e.code === 1025) {
      confirming.value = null
      await load()
    }
  } finally {
    busy.value = false
  }
}

function line(h) {
  return Number(h.bonus) > 0
    ? t('wallet.withBonus', { amount: yuan(h.amount), bonus: yuan(h.bonus) })
    : t('wallet.historyLine', { amount: yuan(h.amount) })
}
</script>

<template>
  <section class="narrow wallet-page">
    <div class="page-head">
      <h1>{{ t('wallet.title') }}</h1>
    </div>

    <div v-if="loading && !wallet" class="stack">
      <div class="card skeleton tall"></div>
    </div>

    <div v-else-if="error && !wallet" class="card empty">
      <p>{{ error }}</p>
      <button class="btn btn-primary" @click="load">{{ t('app.tryAgain') }}</button>
    </div>

    <template v-else-if="wallet">
      <div class="card wallet-card">
        <span class="wallet-card-label">{{ t('wallet.balance') }}</span>
        <strong class="wallet-card-balance">{{ money(wallet.balance) }}</strong>
        <span class="small">{{ t('wallet.limitNote', { max: yuan(wallet.maxBalance) }) }}</span>
      </div>

      <div v-if="needed != null" class="notice wallet-back" :class="enough ? 'notice-ok' : 'notice-warn'">
        <span>{{ enough ? t('wallet.nowEnough', { amount: money(needed) }) : t('wallet.needMore', { amount: money(needed) }) }}</span>
        <RouterLink :to="backTo" class="btn btn-sm" :class="enough ? 'btn-primary' : 'btn-ghost'">{{ t('wallet.backToOrder') }}</RouterLink>
      </div>

      <h2 class="wallet-heading">{{ t('wallet.topUpTitle') }}</h2>
      <p class="muted">{{ t('wallet.topUpText') }}</p>
      <div class="topup-grid">
        <button
          v-for="o in wallet.options"
          :key="o.amount"
          type="button"
          class="card topup-option"
          :class="{ picked: confirming?.option.amount === o.amount }"
          :disabled="!o.allowed || busy"
          :aria-pressed="confirming?.option.amount === o.amount"
          @click="choose(o)"
        >
          <strong class="topup-amount">{{ yuan(o.amount) }}</strong>
          <span v-if="Number(o.bonus) > 0" class="topup-bonus">{{ t('wallet.bonus', { amount: yuan(o.bonus) }) }}</span>
          <span class="small">
            {{ o.allowed ? t('wallet.youGet', { total: yuan(o.total) }) : t('wallet.overLimit', { max: yuan(wallet.maxBalance) }) }}
          </span>
        </button>
      </div>

      <div v-if="confirming" class="card topup-confirm">
        <strong>{{ t('wallet.confirmTitle', { amount: yuan(confirming.option.amount) }) }}</strong>
        <p>{{ t('wallet.confirmText', { from: money(wallet.balance), to: money(afterTopUp) }) }}</p>
        <p class="small muted">{{ t('wallet.demoNote') }}</p>
        <div class="actions">
          <button class="btn btn-primary" :disabled="busy" @click="topUp">
            {{ busy ? t('wallet.toppingUp') : t('wallet.confirm', { amount: yuan(confirming.option.amount) }) }}
          </button>
          <button class="btn btn-ghost" :disabled="busy" @click="confirming = null">{{ t('wallet.notNow') }}</button>
        </div>
      </div>

      <h2 class="wallet-heading">{{ t('wallet.historyTitle') }}</h2>
      <p v-if="!wallet.history.length" class="muted">{{ t('wallet.historyEmpty') }}</p>
      <ul v-else class="card wallet-history">
        <li v-for="(h, i) in wallet.history" :key="i">
          <span class="muted small">{{ dateTime(h.time) }}</span>
          <span>{{ line(h) }}</span>
          <strong>+{{ money(Number(h.amount) + Number(h.bonus)) }}</strong>
        </li>
      </ul>
    </template>
  </section>
</template>
