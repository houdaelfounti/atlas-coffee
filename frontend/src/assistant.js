import { computed, reactive } from 'vue'
import { api } from './api'
import { session } from './session'
import { currentLocale, errorMessage } from './i18n'

// State of the chat panel, shared by the widget and the pages that open it. The conversation is kept
// per user in sessionStorage (the service keeps no chat state: the last turns go with every message).
const KEY = 'atlas.chat'
const MAX_KEPT = 40
const HISTORY_SENT = 10
const TICKET_POLL_MS = 20000

export const chat = reactive({
  open: false,
  tab: 'chat', // 'chat' | 'support'
  messages: [], // { role: 'user' | 'assistant', text, suggestions?, actions?, mode?, degraded?, error? }
  sending: false,
  info: null, // { mode: 'AI' | 'RULES', provider, model }
  tickets: [],
  // Support form: null, or { subject, message, orderNo } pre-filled from the chat
  form: null,
  ticketNo: null, // the request open in the Support tab
  userId: null,
})

export const unreadTickets = computed(() => chat.tickets.filter((t) => t.customerUnread).length)

function storageKey() {
  return `${KEY}.${chat.userId}`
}

function persist() {
  try {
    sessionStorage.setItem(storageKey(), JSON.stringify(chat.messages.slice(-MAX_KEPT)))
  } catch {
    // Private mode or full storage: the chat still works for this page.
  }
}

/** Called when the logged-in user changes: each user gets their own conversation. */
export function resetForUser(userId) {
  if (chat.userId === userId) return
  chat.userId = userId
  chat.open = false
  chat.tab = 'chat'
  chat.form = null
  chat.ticketNo = null
  chat.tickets = []
  chat.info = null
  try {
    chat.messages = userId ? JSON.parse(sessionStorage.getItem(storageKey())) || [] : []
  } catch {
    chat.messages = []
  }
}

export async function loadInfo() {
  try {
    chat.info = await api.assistantInfo()
  } catch {
    chat.info = null
  }
}

export async function send(text) {
  const message = text.trim().slice(0, 500)
  if (!message || chat.sending) return
  // The turns before this one, without failed attempts.
  const history = chat.messages
    .filter((m) => !m.error && m.text)
    .slice(-HISTORY_SENT)
    .map((m) => ({ role: m.role, text: m.text.slice(0, 2000) }))
  chat.messages.push({ role: 'user', text: message })
  chat.sending = true
  persist()
  try {
    const reply = await api.chat(message, history, currentLocale())
    chat.messages.push({
      role: 'assistant',
      text: reply.reply,
      suggestions: reply.suggestions || [],
      actions: reply.actions || [],
      mode: reply.mode,
      degraded: reply.degraded,
    })
  } catch (e) {
    chat.messages.push({ role: 'assistant', text: errorMessage(e), error: true })
  } finally {
    chat.sending = false
    persist()
  }
}

export function clearConversation() {
  chat.messages = []
  persist()
}

/** Opens the Support tab with the form, pre-filled from a chat action or empty. */
export function startSupport(prefill = {}) {
  chat.form = { subject: prefill.subject || '', message: prefill.draft || '', orderNo: prefill.orderNo || '' }
  chat.ticketNo = null
  chat.tab = 'support'
  chat.open = true
}

export async function loadTickets() {
  try {
    chat.tickets = await api.myTickets()
  } catch {
    // Keep what we had; the next poll tries again.
  }
}

let timer = null

/** Polls the customer's support requests so a staff reply shows as a badge on the chat button. */
export function startTicketPolling() {
  if (timer) return
  loadTickets()
  timer = setInterval(() => {
    if (session.token) loadTickets()
  }, TICKET_POLL_MS)
}

export function stopTicketPolling() {
  clearInterval(timer)
  timer = null
}
