<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { api } from '../api'
import { errorMessage } from '../i18n'
import { dateTime, shortNo } from '../format'
import { toast, toastError } from '../toast'

// Staff side of support: requests from customers, oldest waiting first; answer or close them.
const { t } = useI18n()
const TONE = { OPEN: 'warn', ANSWERED: 'success', CLOSED: 'muted' }

const tickets = ref([])
const loading = ref(true)
const error = ref('')
const showClosed = ref(false)
const selected = ref(null)
const reply = ref('')
const busy = ref(false)
let timer = null

const current = computed(() => tickets.value.find((tk) => tk.ticketNo === selected.value) || null)

async function load({ quiet = false } = {}) {
  if (!quiet) loading.value = true
  try {
    tickets.value = await api.inbox(showClosed.value ? 'ALL' : 'ACTIVE')
    error.value = ''
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  load()
  timer = setInterval(() => load({ quiet: true }), 5000)
})
onUnmounted(() => clearInterval(timer))

function toggleClosed() {
  showClosed.value = !showClosed.value
  load()
}

async function sendReply() {
  if (!reply.value.trim()) return
  busy.value = true
  try {
    await api.staffReply(current.value.ticketNo, reply.value.trim())
    reply.value = ''
    toast(t('support.replySent'), 'success')
    await load({ quiet: true })
  } catch (e) {
    toastError(e)
  } finally {
    busy.value = false
  }
}

async function close() {
  if (!window.confirm(t('support.confirmClose'))) return
  busy.value = true
  try {
    await api.closeTicket(current.value.ticketNo)
    await load({ quiet: true })
  } catch (e) {
    toastError(e)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <section>
    <div class="page-head">
      <h1>{{ t('support.inboxTitle') }}</h1>
      <button type="button" class="link-btn" @click="toggleClosed">
        {{ showClosed ? t('support.hideClosed') : t('support.showClosed') }}
      </button>
    </div>

    <div v-if="loading" class="card skeleton tall"></div>
    <div v-else-if="error && !tickets.length" class="card empty">
      <p>{{ error }}</p>
      <button class="btn btn-primary" @click="load()">{{ t('app.tryAgain') }}</button>
    </div>

    <div v-else class="inbox">
      <div class="inbox-list">
        <p v-if="!tickets.length" class="muted">{{ t('support.inboxEmpty') }}</p>
        <button
          v-for="tk in tickets"
          :key="tk.ticketNo"
          type="button"
          class="support-item card"
          :class="{ active: tk.ticketNo === selected }"
          @click="selected = tk.ticketNo"
        >
          <span class="support-item-top">
            <strong>{{ tk.subject }}</strong>
            <span class="badge" :class="`badge-${TONE[tk.status]}`">{{ t(`support.staffStatus.${tk.status}`) }}</span>
          </span>
          <span class="muted small">
            {{ t('support.from', { name: tk.username }) }}<template v-if="tk.orderNo"> · {{ shortNo(tk.orderNo) }}</template>
            · {{ dateTime(tk.updateTime) }}
          </span>
        </button>
      </div>

      <div class="card inbox-thread">
        <p v-if="!current" class="muted">{{ t('support.pick') }}</p>
        <template v-else>
          <div class="support-thread-head">
            <strong>{{ current.subject }}</strong>
            <span class="badge" :class="`badge-${TONE[current.status]}`">{{ t(`support.staffStatus.${current.status}`) }}</span>
          </div>
          <p class="muted small">
            {{ t('support.from', { name: current.username }) }}
            <template v-if="current.orderNo">
              · <RouterLink :to="`/orders/${current.orderNo}`">{{ t('support.about', { no: shortNo(current.orderNo) }) }}</RouterLink>
            </template>
          </p>
          <div class="support-messages">
            <div v-for="(m, i) in current.messages" :key="i" class="bubble-row" :class="m.author === 'STAFF' ? 'user' : 'assistant'">
              <div class="bubble">
                <small class="bubble-author">{{ m.author === 'STAFF' ? `${t('support.staff')} · ${m.authorName}` : m.authorName }}</small>
                <span>{{ m.body }}</span>
              </div>
              <small class="muted bubble-time">{{ dateTime(m.createTime) }}</small>
            </div>
          </div>
          <p v-if="current.status === 'CLOSED'" class="notice">{{ t('support.closed') }}</p>
          <template v-else>
            <form class="chat-input" @submit.prevent="sendReply">
              <input v-model="reply" maxlength="1000" :placeholder="t('support.staffReplyPlaceholder')" :aria-label="t('support.reply')" />
              <button class="btn btn-primary btn-sm" :disabled="busy || !reply.trim()">{{ t('support.reply') }}</button>
            </form>
            <button type="button" class="link-btn" :disabled="busy" @click="close">{{ t('support.close') }}</button>
          </template>
        </template>
      </div>
    </div>
  </section>
</template>
