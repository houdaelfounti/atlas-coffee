<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { api } from '../api'
import { errorMessage, loc } from '../i18n'
import { ago, money, optionsSummary } from '../format'
import { isBarista } from '../session'
import { toast, toastError } from '../toast'
import { changedOptions, loadMenu, menuCache } from '../menuCache'
import { artTemp, chosenOptions, defaultSelection, indexGroups, unitPrice } from '../menuModel'
import { loadOffers, offers } from '../offers'
import DrinkArt from '../components/DrinkArt.vue'
import DrinkCard from '../components/DrinkCard.vue'
import PostCard from '../components/PostCard.vue'

// One coffee space: what it is about, its set and suggested drinks, and the members' feed.
// Customers join to post and comment; staff post anywhere and moderate. The feed checks for new posts
// every 30 s and offers them at the top instead of moving what the customer is reading.
const props = defineProps({ spaceKey: { type: String, required: true } })
const { t } = useI18n()

const MAX_LENGTH = 500
const staff = isBarista()

const space = ref(null)
const posts = ref([])
const nextBefore = ref(null)
const fresh = ref([])
const loading = ref(true)
const error = ref('')
const loadingMore = ref(false)
const joining = ref(false)
const now = ref(Date.now())

const text = ref('')
const drink = ref(null)
const picking = ref(false)
const recent = ref([])
const posting = ref(false)

let poll = null
let clock = null

const canWrite = computed(() => staff || !!space.value?.joined)
const length = computed(() => [...text.value.trim()].length)
const canPost = computed(() => !posting.value && length.value <= MAX_LENGTH && (length.value > 0 || !!drink.value))
const setOffers = computed(() => (space.value?.offers || []).map((code) => offers.list.find((o) => o.code === code)).filter(Boolean))
const suggested = computed(() => (space.value?.drinks || []).map((id) => menuCache.byId.get(id)).filter(Boolean))
const groups = computed(() => indexGroups(menuCache.optionGroups))
const heroArt = computed(() => suggested.value.slice(0, 3))

async function load() {
  loading.value = true
  error.value = ''
  try {
    loadMenu()
    loadOffers()
    const [s, page] = await Promise.all([api.space(props.spaceKey), api.feed(props.spaceKey)])
    space.value = s
    posts.value = page.posts
    nextBefore.value = page.nextBefore
    fresh.value = []
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}

async function loadMore() {
  if (!nextBefore.value || loadingMore.value) return
  loadingMore.value = true
  try {
    const page = await api.feed(props.spaceKey, nextBefore.value)
    const seen = new Set(posts.value.map((p) => p.id))
    posts.value.push(...page.posts.filter((p) => !seen.has(p.id)))
    nextBefore.value = page.nextBefore
  } catch (e) {
    toastError(e)
  } finally {
    loadingMore.value = false
  }
}

async function checkNew() {
  if (document.hidden || !space.value) return
  try {
    const page = await api.feed(props.spaceKey)
    const top = Math.max(0, ...posts.value.map((p) => p.id), ...fresh.value.map((p) => p.id))
    const newer = page.posts.filter((p) => p.id > top)
    if (newer.length) fresh.value = [...newer, ...fresh.value]
  } catch {
    // quiet: the next check tries again
  }
}

function showFresh() {
  posts.value = [...fresh.value, ...posts.value]
  fresh.value = []
}

async function toggleJoin() {
  joining.value = true
  try {
    space.value = space.value.joined ? await api.leaveSpace(props.spaceKey) : await api.joinSpace(props.spaceKey)
    if (space.value.joined) toast(t('spaces.welcome', { name: loc(space.value.name) }), 'success')
  } catch (e) {
    toastError(e)
  } finally {
    joining.value = false
  }
}

// ---------------------------------------------------------------- composer

async function openPicker() {
  picking.value = !picking.value
  if (picking.value && !staff && !recent.value.length) {
    try {
      const orders = await api.myOrders()
      const seen = new Set()
      const lines = []
      for (const o of orders) {
        if (['CANCELLED', 'REFUNDED'].includes(o.status)) continue
        for (const item of o.items) {
          const key = `${item.drinkId}|${(item.options || []).map((x) => x.code).join(',')}`
          if (seen.has(key)) continue
          seen.add(key)
          lines.push({ drinkId: item.drinkId, name: item.drinkName, options: item.options || [], unitPrice: item.price })
        }
      }
      recent.value = lines.slice(0, 6)
    } catch {
      recent.value = []
    }
  }
}

function pickRecent(line) {
  drink.value = { ...line }
  picking.value = false
}

function pickSuggested(d) {
  const selection = defaultSelection(d)
  drink.value = {
    drinkId: d.id,
    name: d.name,
    options: chosenOptions(d, selection, groups.value),
    unitPrice: unitPrice(d, selection, groups.value),
  }
  picking.value = false
}

async function publish() {
  if (!canPost.value) return
  posting.value = true
  try {
    const pick = drink.value
      ? { drinkId: drink.value.drinkId, options: Object.fromEntries(drink.value.options.map((o) => [o.group, o.code])) }
      : null
    const post = await api.publishPost(props.spaceKey, text.value, pick)
    posts.value = [post, ...posts.value]
    text.value = ''
    drink.value = null
    space.value = { ...space.value, posts: space.value.posts + 1 }
  } catch (e) {
    toastError(e)
  } finally {
    posting.value = false
  }
}

function updatePost(p) {
  const i = posts.value.findIndex((x) => x.id === p.id)
  if (i >= 0) posts.value[i] = p
}

function removePost(id) {
  posts.value = posts.value.filter((p) => p.id !== id)
}

function scrollToJoin() {
  document.getElementById('space-join')?.focus()
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

watch(() => props.spaceKey, load)
onMounted(() => {
  load()
  poll = setInterval(checkNew, 30000)
  clock = setInterval(() => (now.value = Date.now()), 60000)
})
onUnmounted(() => {
  clearInterval(poll)
  clearInterval(clock)
})
</script>

<template>
  <section class="space-page" :style="space ? { '--space': space.color } : null">
    <RouterLink to="/spaces" class="back-link small">← {{ t('spaces.all') }}</RouterLink>

    <p v-if="error" class="notice notice-warn">{{ error }}</p>
    <div v-else-if="loading" class="card skeleton space-hero" aria-busy="true"></div>

    <template v-else-if="space">
      <section class="space-hero">
        <div class="space-hero-text">
          <h1>{{ loc(space.name) }}</h1>
          <p class="space-tagline">{{ loc(space.tagline) }}</p>
          <p class="space-desc">{{ loc(space.description) }}</p>
          <p class="space-stats small">
            {{ t('spaces.members', { n: space.members }) }} · {{ t('spaces.posts', { n: space.posts }) }}
            <template v-if="space.lastPostTime"> · {{ t('spaces.lastPost', { when: ago(space.lastPostTime, now) }) }}</template>
          </p>
          <button
            v-if="!staff"
            id="space-join"
            type="button"
            class="btn"
            :class="space.joined ? 'btn-ghost btn-on-color' : 'btn-light'"
            :disabled="joining"
            @click="toggleJoin"
          >
            {{ space.joined ? t('spaces.leave') : t('spaces.join') }}
          </button>
        </div>
        <div class="space-hero-art" aria-hidden="true">
          <DrinkArt v-for="d in heroArt" :key="d.id" :art="d.image" :temp="artTemp(d, defaultSelection(d))" :size="64" />
        </div>
      </section>

      <div class="space-layout">
        <div class="space-main">
          <form v-if="canWrite" class="card composer" @submit.prevent="publish">
            <label class="sr-only" for="composer-text">{{ t('spaces.placeholder') }}</label>
            <textarea
              id="composer-text"
              v-model="text"
              rows="3"
              :placeholder="staff ? t('spaces.placeholderStaff') : t('spaces.placeholder')"
            ></textarea>
            <DrinkCard v-if="drink" :card="drink" removable @remove="drink = null" />
            <div v-if="picking" class="drink-picker">
              <template v-if="recent.length">
                <p class="muted small">{{ t('spaces.fromOrders') }}</p>
                <div class="pick-row">
                  <button v-for="(line, i) in recent" :key="`r${i}`" type="button" class="pick" @click="pickRecent(line)">
                    <DrinkArt
                      :art="menuCache.byId.get(line.drinkId)?.image || ''"
                      :options="Object.fromEntries(line.options.map((o) => [o.group, o.code]))"
                      :temp="line.options.find((o) => o.group === 'TEMP')?.code || null"
                      :size="36"
                    />
                    <span>{{ loc(line.name) }}<small class="muted">{{ optionsSummary(changedOptions(menuCache.byId.get(line.drinkId), line.options)) }}</small></span>
                  </button>
                </div>
              </template>
              <p class="muted small">{{ t('spaces.suggestedHere') }}</p>
              <div class="pick-row">
                <button v-for="d in suggested" :key="d.id" type="button" class="pick" @click="pickSuggested(d)">
                  <DrinkArt :art="d.image" :temp="artTemp(d, defaultSelection(d))" :size="36" />
                  <span>{{ loc(d.name) }}</span>
                </button>
              </div>
            </div>
            <div class="composer-foot">
              <button type="button" class="btn btn-sm btn-ghost" :aria-expanded="picking" @click="openPicker">
                {{ drink ? t('spaces.changeDrink') : t('spaces.shareDrink') }}
              </button>
              <span class="small" :class="length > MAX_LENGTH ? 'over' : 'muted'">{{ length }}/{{ MAX_LENGTH }}</span>
              <button type="submit" class="btn btn-sm btn-primary" :disabled="!canPost">
                {{ posting ? t('spaces.posting') : t('spaces.post') }}
              </button>
            </div>
          </form>
          <div v-else class="card composer composer-closed">
            <p>{{ t('spaces.joinToPost') }}</p>
            <button type="button" class="btn btn-sm btn-primary" :disabled="joining" @click="toggleJoin">{{ t('spaces.join') }}</button>
          </div>

          <button v-if="fresh.length" type="button" class="fresh-pill" @click="showFresh">
            {{ t('spaces.newPosts', { n: fresh.length }) }}
          </button>

          <p v-if="!posts.length" class="muted empty-feed">{{ t('spaces.empty') }}</p>
          <TransitionGroup name="post" tag="div" class="feed">
            <PostCard
              v-for="p in posts"
              :key="p.id"
              :post="p"
              :staff-viewer="staff"
              :can-write="canWrite"
              :now="now"
              @update="updatePost"
              @remove="removePost"
              @join="scrollToJoin"
            />
          </TransitionGroup>
          <button v-if="nextBefore" type="button" class="btn btn-ghost load-more" :disabled="loadingMore" @click="loadMore">
            {{ loadingMore ? t('spaces.loading') : t('spaces.loadMore') }}
          </button>
        </div>

        <aside class="space-side">
          <section v-if="setOffers.length" class="card space-box">
            <h2>{{ t('spaces.theSet') }}</h2>
            <div v-for="o in setOffers" :key="o.code" class="space-offer">
              <div class="offer-title">
                <strong>{{ loc(o.name) }}</strong>
                <span class="offer-badge">{{ loc(o.benefit) }}</span>
              </div>
              <p class="muted small">{{ loc(o.description) }}</p>
              <RouterLink
                v-if="!staff && o.availableNow"
                :to="{ path: '/menu', query: { offer: o.code } }"
                class="btn btn-sm btn-primary"
              >{{ t('spaces.orderSet') }}</RouterLink>
              <span v-else-if="!o.availableNow" class="muted small">{{ t('offers.notNow') }}</span>
            </div>
          </section>
          <section v-if="suggested.length" class="card space-box">
            <h2>{{ t('spaces.suggested') }}</h2>
            <ul class="suggested-list">
              <li v-for="d in suggested" :key="d.id">
                <DrinkArt :art="d.image" :temp="artTemp(d, defaultSelection(d))" :size="40" />
                <span class="suggested-name">{{ loc(d.name) }}<small class="muted">{{ money(d.price) }}</small></span>
                <RouterLink v-if="!staff && d.onSale && d.stock > 0" :to="{ path: '/menu', query: { drink: String(d.id) } }" class="btn btn-sm btn-ghost">
                  {{ t('spaces.order') }}
                </RouterLink>
              </li>
            </ul>
          </section>
        </aside>
      </div>
    </template>
  </section>
</template>
