<script setup>
import { nextTick, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { chat, clearConversation, loadInfo, loadTickets, send, startSupport, unreadTickets } from '../assistant'
import { loc } from '../i18n'
import { money } from '../format'
import DrinkArt from './DrinkArt.vue'
import SupportPanel from './SupportPanel.vue'

// Floating assistant for customers, on every page: a chat with the Atlas assistant (Qwen or built-in
// answers) and a Support tab for requests answered by staff.
const { t } = useI18n()
const router = useRouter()
const input = ref('')
const scroller = ref(null)
const QUICK = ['suggest', 'status', 'hours']

function toggle() {
  chat.open = !chat.open
  if (chat.open) {
    loadInfo()
    loadTickets()
    scrollDown()
  }
}

async function submit(text = input.value) {
  if (!text.trim() || chat.sending) return
  input.value = ''
  await send(text)
}

function quick(key) {
  submit(t(`chat.quick.${key}`))
}

/** A card opens the item on the menu page, with the suggested options pre-selected. */
function choose(s) {
  const query = { drink: String(s.drinkId) }
  if (s.options) query.opts = Object.entries(s.options).map(([g, c]) => `${g}:${c}`).join(',')
  router.push({ path: '/menu', query })
  if (window.matchMedia('(max-width: 560px)').matches) chat.open = false
}

function scrollDown() {
  nextTick(() => {
    const el = scroller.value
    if (el) el.scrollTop = el.scrollHeight
  })
}

watch(() => [chat.messages.length, chat.sending, chat.tab], scrollDown)
</script>

<template>
  <button
    v-if="!chat.open"
    type="button"
    class="chat-launcher"
    :aria-label="t('chat.open')"
    @click="toggle"
  >
    <span aria-hidden="true">💬</span>
    <span class="chat-launcher-label">{{ t('chat.open') }}</span>
    <span v-if="unreadTickets" class="chat-dot" :aria-label="t('chat.unread')">{{ unreadTickets }}</span>
  </button>

  <section v-else class="chat-panel" role="dialog" :aria-label="t('chat.title')" @keydown.esc="chat.open = false">
    <header class="chat-head">
      <div>
        <strong>{{ t('chat.title') }}</strong>
        <span v-if="chat.info" class="chat-mode" :class="{ ai: chat.info.mode === 'AI' }">
          {{ chat.info.mode === 'AI' ? t('chat.ai', { provider: chat.info.provider }) : t('chat.basic') }}
        </span>
      </div>
      <button type="button" class="sheet-close chat-close" :aria-label="t('chat.close')" @click="chat.open = false">×</button>
    </header>

    <nav class="chat-tabs" role="tablist">
      <button type="button" role="tab" :aria-selected="chat.tab === 'chat'" :class="{ active: chat.tab === 'chat' }" @click="chat.tab = 'chat'">
        {{ t('chat.tabs.chat') }}
      </button>
      <button type="button" role="tab" :aria-selected="chat.tab === 'support'" :class="{ active: chat.tab === 'support' }" @click="chat.tab = 'support'">
        {{ t('chat.tabs.support') }}
        <span v-if="unreadTickets" class="chat-dot inline">{{ unreadTickets }}</span>
      </button>
    </nav>

    <template v-if="chat.tab === 'chat'">
      <div ref="scroller" class="chat-scroll" aria-live="polite">
        <div class="bubble-row assistant">
          <div class="bubble">{{ t('chat.welcome') }}</div>
        </div>

        <div v-for="(m, i) in chat.messages" :key="i" class="bubble-row" :class="m.role">
          <div class="bubble" :class="{ error: m.error }">{{ m.text }}</div>
          <p v-if="m.degraded" class="chat-note">{{ t('chat.degraded', { provider: chat.info?.provider || 'AI' }) }}</p>

          <div v-if="m.suggestions?.length" class="chat-cards">
            <article v-for="s in m.suggestions" :key="s.drinkId" class="chat-card">
              <DrinkArt :art="s.image" :temp="s.options?.TEMP || null" :size="44" />
              <div class="chat-card-body">
                <strong>{{ loc(s.name) }}</strong>
                <span v-if="s.reason" class="muted small">{{ loc(s.reason) }}</span>
                <span class="price small">{{ t('menu.from', { price: money(s.price) }) }}</span>
              </div>
              <button type="button" class="btn btn-primary btn-sm" @click="choose(s)">{{ t('chat.choose') }}</button>
            </article>
          </div>

          <div v-for="(a, j) in m.actions || []" :key="j" class="chat-action">
            <button v-if="a.type === 'SUPPORT'" type="button" class="btn btn-ghost btn-sm" @click="startSupport(a)">
              ✉️ {{ t('chat.contactStaff') }}
            </button>
          </div>
        </div>

        <div v-if="chat.sending" class="bubble-row assistant">
          <div class="bubble typing" :aria-label="t('chat.thinking')"><span></span><span></span><span></span></div>
        </div>
      </div>

      <div v-if="!chat.messages.length" class="chat-quick">
        <button v-for="q in QUICK" :key="q" type="button" class="chip" @click="quick(q)">{{ t(`chat.quick.${q}`) }}</button>
        <button type="button" class="chip" @click="startSupport()">{{ t('chat.quick.staff') }}</button>
      </div>

      <form class="chat-input" @submit.prevent="submit()">
        <input
          v-model="input"
          maxlength="500"
          :placeholder="t('chat.placeholder')"
          :aria-label="t('chat.placeholder')"
          :disabled="chat.sending"
        />
        <button class="btn btn-primary btn-sm" :disabled="chat.sending || !input.trim()">{{ t('chat.send') }}</button>
      </form>
      <button v-if="chat.messages.length" type="button" class="link-btn chat-clear" @click="clearConversation">
        {{ t('chat.clear') }}
      </button>
    </template>

    <SupportPanel v-else />
  </section>
</template>
