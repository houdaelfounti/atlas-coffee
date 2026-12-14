<script setup>
import { computed, onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { api } from '../api'
import { errorMessage, loc, localeTag } from '../i18n'
import { money, shortNo, toDate } from '../format'
import { toast, toastError } from '../toast'
import { loadRewards, newRequestId, rewards } from '../rewards'
import EventBanner from '../components/EventBanner.vue'
import { loadOffers, offerName } from '../offers'

const { t } = useI18n()

const loading = ref(true)
const error = ref('')
const joining = ref(false)
// The reward waiting for "Confirm", with the request id that stays the same for that intent.
const confirming = ref(null)
const redeeming = ref(false)

const s = computed(() => rewards.status)
const gold = computed(() => s.value?.level === 'GOLD')
const progress = computed(() =>
  s.value ? Math.min(100, Math.round((s.value.qualifyingBeans / s.value.goldThreshold) * 100)) : 0,
)

async function load() {
  loading.value = true
  error.value = ''
  // Offer names are only for history lines such as "Gift from Bring a Friend"; optional.
  loadOffers()
  try {
    await loadRewards({ quiet: false })
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}

onMounted(load)

async function join() {
  joining.value = true
  try {
    rewards.status = await api.joinRewards()
    toast(t('rewards.joinedToast', { beans: rewards.status.beans }), 'success')
  } catch (e) {
    toastError(e)
  } finally {
    joining.value = false
  }
}

function missing(r) {
  return Math.max(0, r.cost - (s.value?.beans ?? 0))
}

function askRedeem(r) {
  confirming.value = { code: r.code, requestId: newRequestId() }
}

async function redeem(r) {
  redeeming.value = true
  try {
    const result = await api.redeemReward(r.code, confirming.value.requestId)
    confirming.value = null
    toast(t('rewards.redeemedToast', { name: loc(r.name), code: result.coupon?.code }), 'success', 7000)
    await loadRewards()
  } catch (e) {
    toastError(e)
    if (e.code === 1016) {
      confirming.value = null
      loadRewards()
    }
  } finally {
    redeeming.value = false
  }
}

function day(value) {
  const d = toDate(value)
  return d ? d.toLocaleDateString(localeTag(), { year: 'numeric', month: 'short', day: 'numeric' }) : ''
}

/** "OFFER:PAIR" (a gift coupon from an offer, e.g. Bring a Friend) -> "PAIR"; anything else -> ''. */
function offerCode(note) {
  const m = /^OFFER:([A-Z0-9_]+)$/.exec(note || '')
  return m ? m[1] : ''
}

/** "ADVENT:3" (an advent door gift) -> 3; anything else -> 0. */
function adventDay(note) {
  const m = /^ADVENT:(\d+)$/.exec(note || '')
  return m ? Number(m[1]) : 0
}

function shortDay(value) {
  const d = toDate(value)
  return d ? d.toLocaleDateString(localeTag(), { month: 'short', day: 'numeric' }) : ''
}

function rewardName(code) {
  const r = s.value?.rewards.find((x) => x.code === code)
  return r ? loc(r.name) : code
}

function minSpendText(r) {
  return Number(r.minSpend) > 0 ? t('rewards.minSpend', { amount: money(r.minSpend) }) : t('rewards.noMinSpend')
}
</script>

<template>
  <section class="narrow rewards-page">
    <div class="page-head">
      <h1>{{ t('rewards.title') }}</h1>
    </div>

    <div v-if="loading && !s" class="stack">
      <div class="card skeleton tall"></div>
    </div>

    <div v-else-if="error && !s" class="card empty">
      <p>{{ error }}</p>
      <button class="btn btn-primary" @click="load">{{ t('app.tryAgain') }}</button>
    </div>

    <template v-else-if="s">
      <EventBanner compact />

      <!-- Not a member yet: what the programme gives, and one button. -->
      <div v-if="!s.member" class="card rewards-hero">
        <span class="rewards-mark" aria-hidden="true">☕</span>
        <h2>{{ t('rewards.heroTitle') }}</h2>
        <p class="muted">{{ t('rewards.heroText') }}</p>
        <ul class="perks">
          <li>🎁 {{ t('rewards.perkWelcome', { beans: s.welcomeBonus }) }}</li>
          <li>⭐ {{ t('rewards.perkGold', { beans: s.goldThreshold, percent: s.goldEarnPercent - 100 }) }}</li>
          <li>🥐 {{ t('rewards.perkFree', { beans: s.rewards[0]?.cost ?? 0 }) }}</li>
        </ul>
        <button class="btn btn-primary" :disabled="joining" @click="join">
          {{ joining ? t('rewards.joining') : t('rewards.join') }}
        </button>
        <p class="muted small">{{ t('rewards.joinNote') }}</p>
      </div>

      <!-- Member card: balance, level and the way to Gold. -->
      <div v-else class="card member-card" :class="{ gold }">
        <div class="member-card-top">
          <span class="level-badge">{{ gold ? t('rewards.gold') : t('rewards.green') }}</span>
          <span class="small">{{ t('rewards.since', { date: day(s.joinTime) }) }}</span>
        </div>
        <div class="bean-balance">
          <strong>{{ s.beans }}</strong>
          <span>{{ t('rewards.beans', s.beans) }}</span>
        </div>
        <div class="level-progress">
          <div class="bar" role="progressbar" :aria-valuenow="s.qualifyingBeans" aria-valuemin="0" :aria-valuemax="s.goldThreshold">
            <span :style="{ width: progress + '%' }"></span>
          </div>
          <p v-if="!gold" class="small">
            {{ t('rewards.toGold', { beans: s.beansToGold, earned: s.qualifyingBeans, threshold: s.goldThreshold }) }}
          </p>
          <p v-else class="small">{{ t('rewards.isGold', { percent: s.earnPercent - 100, threshold: s.goldThreshold }) }}</p>
        </div>
      </div>

      <h2 class="rewards-heading">{{ t('rewards.spendTitle') }}</h2>
      <div class="reward-grid">
        <div v-for="r in s.rewards" :key="r.code" class="card reward" :class="{ ready: s.member && !missing(r) }">
          <span class="reward-cost">{{ t('rewards.cost', { beans: r.cost }) }}</span>
          <strong>{{ loc(r.name) }}</strong>
          <span class="muted small">{{ minSpendText(r) }} · {{ t('rewards.validDays', { days: r.validDays }) }}</span>

          <div v-if="confirming?.code === r.code" class="reward-confirm">
            <span class="small">{{ t('rewards.confirm', { beans: r.cost }) }}</span>
            <div class="actions">
              <button class="btn btn-primary btn-sm" :disabled="redeeming" @click="redeem(r)">
                {{ redeeming ? t('rewards.redeeming') : t('rewards.confirmYes') }}
              </button>
              <button class="btn btn-ghost btn-sm" :disabled="redeeming" @click="confirming = null">{{ t('rewards.confirmNo') }}</button>
            </div>
          </div>
          <button v-else-if="!s.member" class="btn btn-ghost btn-sm" disabled>{{ t('rewards.joinToRedeem') }}</button>
          <button v-else-if="missing(r)" class="btn btn-ghost btn-sm" disabled>{{ t('rewards.needMore', { beans: missing(r) }, missing(r)) }}</button>
          <button v-else class="btn btn-primary btn-sm" @click="askRedeem(r)">{{ t('rewards.redeem') }}</button>
        </div>
      </div>

      <h2 class="rewards-heading">{{ t('rewards.howTitle') }}</h2>
      <ul class="card how-list">
        <li>{{ t('rewards.howEarn') }}</li>
        <li>{{ t('rewards.howGold', { beans: s.goldThreshold, days: s.qualifyingDays, percent: s.goldEarnPercent - 100 }) }}</li>
        <li>{{ t('rewards.howSpend') }}</li>
        <li>{{ t('rewards.howNoEarn') }}</li>
      </ul>

      <template v-if="s.member">
        <h2 class="rewards-heading">{{ t('rewards.historyTitle') }}</h2>
        <p v-if="!s.history.length" class="muted">{{ t('rewards.historyEmpty') }}</p>
        <ul v-else class="card bean-history">
          <li v-for="(h, i) in s.history" :key="i">
            <span class="muted small">{{ shortDay(h.time) }}</span>
            <span class="bean-what">
              <RouterLink v-if="h.kind === 'EARN'" :to="`/orders/${h.ref}`">{{ t('rewards.earnLine', { no: shortNo(h.ref) }) }}</RouterLink>
              <RouterLink v-else-if="h.kind === 'BONUS' && adventDay(h.ref)" to="/event">{{ t('rewards.adventLine', { day: adventDay(h.ref) }) }}</RouterLink>
              <template v-else-if="h.kind === 'BONUS' && offerCode(h.ref)">{{ offerName(offerCode(h.ref)) ? t('rewards.offerLine', { name: offerName(offerCode(h.ref)) }) : t('rewards.offerGift') }}</template>
              <template v-else-if="h.kind === 'BONUS'">{{ t('rewards.bonusLine') }}</template>
              <template v-else>{{ t('rewards.redeemLine', { name: rewardName(h.ref) }) }}</template>
            </span>
            <strong v-if="h.beans === 0" class="plus">{{ t('rewards.giftCoupon') }}</strong>
            <strong v-else :class="h.beans > 0 ? 'plus' : 'minus'">{{ h.beans > 0 ? '+' : '−' }}{{ Math.abs(h.beans) }}</strong>
          </li>
        </ul>
      </template>
    </template>
  </section>
</template>
