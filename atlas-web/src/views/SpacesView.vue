<script setup>
import { computed, onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { api } from '../api'
import { errorMessage, loc } from '../i18n'
import { ago } from '../format'
import { isBarista } from '../session'
import { toastError } from '../toast'
import { loadMenu, menuCache } from '../menuCache'
import { artTemp, defaultSelection } from '../menuModel'
import DrinkArt from '../components/DrinkArt.vue'
import PostCard from '../components/PostCard.vue'

// The coffee spaces: one card per space (members, posts, last activity, joined or not). Staff also see
// the moderation list here: posts hidden by reports or by staff, and reported posts still waiting.
const { t } = useI18n()
const staff = isBarista()

const spaces = ref([])
const loading = ref(true)
const error = ref('')
const queue = ref([])
const queueError = ref('')
const now = Date.now()

const joined = computed(() => spaces.value.filter((s) => s.joined))
const others = computed(() => spaces.value.filter((s) => !s.joined))

function art(space) {
  return space.drinks
    .map((id) => menuCache.byId.get(id))
    .filter(Boolean)
    .slice(0, 2)
}

async function load() {
  loading.value = true
  error.value = ''
  loadMenu()
  try {
    spaces.value = await api.spaces()
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
  if (staff) await loadQueue()
}

async function loadQueue() {
  queueError.value = ''
  try {
    queue.value = await api.moderation()
  } catch (e) {
    queueError.value = errorMessage(e)
  }
}

function updated(post) {
  const item = queue.value.find((m) => m.post.id === post.id)
  if (!item) return
  // kept and no longer reported: off the list; still hidden: stays with its new state
  if (post.status === 'VISIBLE' && !post.hiddenReason) {
    queue.value = queue.value.filter((m) => m.post.id !== post.id)
  } else {
    item.post = post
  }
}

function removed(id) {
  queue.value = queue.value.filter((m) => m.post.id !== id)
}

function reasons(map) {
  return Object.entries(map || {})
    .map(([r, n]) => `${t(`spaces.reasons.${r}`)} ×${n}`)
    .join(', ')
}

onMounted(load)
</script>

<template>
  <section class="spaces-page">
    <header class="page-head">
      <h1>{{ t('spaces.title') }}</h1>
      <p class="muted">{{ staff ? t('spaces.introStaff') : t('spaces.intro') }}</p>
    </header>

    <p v-if="error" class="notice notice-warn">{{ error }}</p>
    <div v-else-if="loading" class="space-grid">
      <div v-for="i in 4" :key="i" class="card skeleton space-tile"></div>
    </div>

    <template v-else>
      <section v-if="staff" class="moderation" aria-labelledby="mod-title">
        <h2 id="mod-title">
          {{ t('spaces.moderation') }}
          <span v-if="queue.length" class="count-badge">{{ queue.length }}</span>
        </h2>
        <p v-if="queueError" class="notice notice-warn">{{ queueError }}</p>
        <p v-else-if="!queue.length" class="muted">{{ t('spaces.moderationEmpty') }}</p>
        <div v-for="m in queue" :key="m.post.id" class="mod-item">
          <p class="small mod-meta">
            <RouterLink :to="`/spaces/${m.post.spaceKey}`">{{ loc(m.spaceName) }}</RouterLink>
            <template v-if="Object.keys(m.reasons).length"> · {{ reasons(m.reasons) }}</template>
          </p>
          <PostCard :post="m.post" staff-viewer @update="updated" @remove="removed" />
        </div>
      </section>

      <section v-if="joined.length && !staff" aria-labelledby="mine-title">
        <h2 id="mine-title" class="section-title">{{ t('spaces.yours') }}</h2>
        <div class="space-grid">
          <RouterLink
            v-for="s in joined"
            :key="s.key"
            :to="`/spaces/${s.key}`"
            class="card space-tile"
            :style="{ '--space': s.color }"
          >
            <span class="space-tile-art" aria-hidden="true">
              <DrinkArt v-for="d in art(s)" :key="d.id" :art="d.image" :temp="artTemp(d, defaultSelection(d))" :size="44" />
            </span>
            <strong>{{ loc(s.name) }}</strong>
            <span class="muted small">{{ loc(s.tagline) }}</span>
            <span class="small space-tile-stats">
              {{ t('spaces.members', { n: s.members }) }} · {{ t('spaces.posts', { n: s.posts }) }}
              <template v-if="s.lastPostTime"> · {{ ago(s.lastPostTime, now) }}</template>
            </span>
            <span class="joined-badge small">✓ {{ t('spaces.joined') }}</span>
          </RouterLink>
        </div>
      </section>

      <section v-if="others.length" aria-labelledby="other-title">
        <h2 v-if="!staff" id="other-title" class="section-title">{{ joined.length ? t('spaces.discover') : t('spaces.pick') }}</h2>
        <h2 v-else id="other-title" class="section-title">{{ t('spaces.allSpaces') }}</h2>
        <div class="space-grid">
          <RouterLink
            v-for="s in others"
            :key="s.key"
            :to="`/spaces/${s.key}`"
            class="card space-tile"
            :style="{ '--space': s.color }"
          >
            <span class="space-tile-art" aria-hidden="true">
              <DrinkArt v-for="d in art(s)" :key="d.id" :art="d.image" :temp="artTemp(d, defaultSelection(d))" :size="44" />
            </span>
            <strong>{{ loc(s.name) }}</strong>
            <span class="muted small">{{ loc(s.tagline) }}</span>
            <span class="small space-tile-stats">
              {{ t('spaces.members', { n: s.members }) }} · {{ t('spaces.posts', { n: s.posts }) }}
              <template v-if="s.lastPostTime"> · {{ ago(s.lastPostTime, now) }}</template>
            </span>
          </RouterLink>
        </div>
      </section>

      <p v-if="!spaces.length" class="muted">{{ t('spaces.none') }}</p>
    </template>
  </section>
</template>
