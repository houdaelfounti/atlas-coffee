<script setup>
import { computed, onUnmounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { api } from '../api'
import { chat, loadTickets, startSupport } from '../assistant'
import { dateTime, shortNo } from '../format'
import { toast, toastError } from '../toast'

// The customer's side of support: write to staff (optionally about one of their orders), follow the
// replies, answer back, close the request.
const { t } = useI18n()
const TONE = { OPEN: 'warn', ANSWERED: 'success', CLOSED: 'muted' }

const orders = ref([])
const busy = ref(false)
const reply = ref('')
let poll = null

const current = computed(() => chat.tickets.find((tk) => tk.ticketNo === chat.ticketNo) || null)

// The order list for the form: the customer's recent orders.
watch(
  () => chat.form,
  async (form) => {
    if (!form) return
    try {
      orders.value = (await api.myOrders()).slice(0, 10)
    } catch {
      orders.value = []
    }
    // A pre-filled order the customer no longer has in the list is dropped.
    if (form.orderNo && !orders.value.some((o) => o.orderNo === form.orderNo)) form.orderNo = ''
  },
  { immediate: true },
)

// Reading a staff reply clears its badge; while a thread is open, look for new replies more often.
watch(
  current,
  (ticket) => {
    clearInterval(poll)
    poll = null
    if (!ticket) return
    if (ticket.customerUnread) api.ticketRead(ticket.ticketNo).then(loadTickets).catch(() => {})
    poll = setInterval(loadTickets, 5000)
  },
  { immediate: true },
)
onUnmounted(() => clearInterval(poll))

async function submitForm() {
  const form = chat.form
  if (!form.message.trim()) return
  busy.value = true
  try {
    const ticket = await api.openTicket({
      subject: form.subject.trim() || null,
      message: form.message.trim(),
      orderNo: form.orderNo || null,
    })
    chat.form = null
    await loadTickets()
    chat.ticketNo = ticket.ticketNo
    toast(t('support.sent'), 'success')
  } catch (e) {
    toastError(e)
  } finally {
    busy.value = false
  }
}

async function sendReply() {
  if (!reply.value.trim()) return
  busy.value = true
  try {
    await api.ticketMessage(current.value.ticketNo, reply.value.trim())
    reply.value = ''
    await loadTickets()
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
    await loadTickets()
  } catch (e) {
    toastError(e)
  } finally {
    busy.value = false
  }
}

function lastLine(ticket) {
  const last = ticket.messages[ticket.messages.length - 1]
  return last ? last.body : ''
}
</script>

<template>
  <div class="support">
    <!-- New request -->
    <form v-if="chat.form" class="support-form" @submit.prevent="submitForm">
      <label>
        {{ t('support.subject') }}
        <input v-model="chat.form.subject" maxlength="100" :placeholder="t('support.subjectPlaceholder')" />
      </label>
      <label>
        {{ t('support.order') }}
        <select v-model="chat.form.orderNo">
          <option value="">{{ t('support.noOrder') }}</option>
          <option v-for="o in orders" :key="o.orderNo" :value="o.orderNo">
            {{ shortNo(o.orderNo) }} · {{ t(`status.${o.status}`) }} · {{ dateTime(o.createTime) }}
          </option>
        </select>
      </label>
      <label>
        {{ t('support.message') }}
        <textarea v-model="chat.form.message" rows="4" maxlength="1000" required :placeholder="t('support.messagePlaceholder')"></textarea>
      </label>
      <div class="actions">
        <button class="btn btn-primary btn-sm" :disabled="busy || !chat.form.message.trim()">
          {{ busy ? t('support.sending') : t('support.send') }}
        </button>
        <button type="button" class="btn btn-ghost btn-sm" @click="chat.form = null">{{ t('support.cancel') }}</button>
      </div>
    </form>

    <!-- One request -->
    <div v-else-if="current" class="support-thread">
      <button type="button" class="link-btn" @click="chat.ticketNo = null">← {{ t('support.back') }}</button>
      <div class="support-thread-head">
        <strong>{{ current.subject }}</strong>
        <span class="badge" :class="`badge-${TONE[current.status]}`">{{ t(`support.status.${current.status}`) }}</span>
      </div>
      <p v-if="current.orderNo" class="muted small">{{ t('support.about', { no: shortNo(current.orderNo) }) }}</p>
      <div class="support-messages">
        <div v-for="(m, i) in current.messages" :key="i" class="bubble-row" :class="m.author === 'CUSTOMER' ? 'user' : 'assistant'">
          <div class="bubble">
            <small class="bubble-author">{{ m.author === 'CUSTOMER' ? t('support.you') : `${t('support.staff')} · ${m.authorName}` }}</small>
            <span>{{ m.body }}</span>
          </div>
          <small class="muted bubble-time">{{ dateTime(m.createTime) }}</small>
        </div>
      </div>
      <p v-if="current.status === 'CLOSED'" class="notice">{{ t('support.closed') }}</p>
      <template v-else>
        <form class="chat-input" @submit.prevent="sendReply">
          <input v-model="reply" maxlength="1000" :placeholder="t('support.replyPlaceholder')" :aria-label="t('support.reply')" />
          <button class="btn btn-primary btn-sm" :disabled="busy || !reply.trim()">{{ t('support.reply') }}</button>
        </form>
        <button type="button" class="link-btn" :disabled="busy" @click="close">{{ t('support.close') }}</button>
      </template>
    </div>

    <!-- All requests -->
    <div v-else class="support-list">
      <button type="button" class="btn btn-primary btn-sm" @click="startSupport()">＋ {{ t('support.newRequest') }}</button>
      <p v-if="!chat.tickets.length" class="muted small">{{ t('support.empty') }}</p>
      <button
        v-for="tk in chat.tickets"
        :key="tk.ticketNo"
        type="button"
        class="support-item"
        :class="{ unread: tk.customerUnread }"
        @click="chat.ticketNo = tk.ticketNo"
      >
        <span class="support-item-top">
          <strong>{{ tk.subject }}</strong>
          <span class="badge" :class="`badge-${TONE[tk.status]}`">{{ t(`support.status.${tk.status}`) }}</span>
        </span>
        <span class="muted small support-item-last">{{ lastLine(tk) }}</span>
        <span class="muted small">{{ dateTime(tk.updateTime) }}</span>
      </button>
    </div>
  </div>
</template>
