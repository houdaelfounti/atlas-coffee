<script setup>
import { computed, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { api } from '../api'
import { ago } from '../format'
import { toast, toastError } from '../toast'
import DrinkCard from './DrinkCard.vue'

// One post in a space's feed with its actions. Likes update at once and are corrected by the server's
// answer; reporting removes the post from this customer's feed (the server leaves it out from now on).
const props = defineProps({
  post: { type: Object, required: true },
  staffViewer: { type: Boolean, default: false },
  canWrite: { type: Boolean, default: false },
  now: { type: Number, default: () => Date.now() },
})
const emit = defineEmits(['update', 'remove', 'join'])

const { t } = useI18n()

const busy = ref(false)
const menuOpen = ref(false)
const reporting = ref(false)
const showComments = ref(false)
const comments = ref([])
const commentsLoading = ref(false)
const draft = ref('')
const sending = ref(false)

const hidden = computed(() => props.post.status === 'HIDDEN')
const initial = computed(() => (props.post.authorName || '?').charAt(0).toUpperCase())
const canReport = computed(() => !props.staffViewer && !props.post.mine)
const canDelete = computed(() => props.staffViewer || props.post.mine)

function update(changes) {
  emit('update', { ...props.post, ...changes })
}

async function toggleLike() {
  if (busy.value || hidden.value) return
  const liked = !props.post.liked
  const before = { liked: props.post.liked, likes: props.post.likes }
  update({ liked, likes: props.post.likes + (liked ? 1 : -1) })
  busy.value = true
  try {
    const r = liked ? await api.likePost(props.post.id) : await api.unlikePost(props.post.id)
    update({ liked: r.liked, likes: r.likes })
  } catch (e) {
    update(before)
    toastError(e)
  } finally {
    busy.value = false
  }
}

async function toggleComments() {
  showComments.value = !showComments.value
  if (showComments.value) await loadComments()
}

async function loadComments() {
  commentsLoading.value = true
  try {
    comments.value = await api.comments(props.post.id)
  } catch (e) {
    toastError(e)
  } finally {
    commentsLoading.value = false
  }
}

async function send() {
  if (!draft.value.trim() || sending.value) return
  sending.value = true
  try {
    const c = await api.addComment(props.post.id, draft.value)
    comments.value.push(c)
    draft.value = ''
    update({ comments: props.post.comments + 1 })
  } catch (e) {
    toastError(e)
  } finally {
    sending.value = false
  }
}

async function removeComment(c) {
  if (!confirm(t('spaces.deleteCommentConfirm'))) return
  try {
    await api.deleteComment(c.id)
    comments.value = comments.value.filter((x) => x.id !== c.id)
    update({ comments: Math.max(props.post.comments - 1, 0) })
  } catch (e) {
    toastError(e)
  }
}

async function report(reason) {
  menuOpen.value = false
  reporting.value = false
  try {
    await api.reportPost(props.post.id, reason)
    toast(t('spaces.reported'), 'success')
    emit('remove', props.post.id)
  } catch (e) {
    toastError(e)
  }
}

async function remove() {
  menuOpen.value = false
  if (!confirm(t('spaces.deleteConfirm'))) return
  try {
    await api.deletePost(props.post.id)
    emit('remove', props.post.id)
  } catch (e) {
    toastError(e)
  }
}

async function hide() {
  menuOpen.value = false
  const note = prompt(t('spaces.hideNotePrompt'), '')
  if (note === null) return
  try {
    emit('update', await api.hidePost(props.post.id, note))
  } catch (e) {
    toastError(e)
  }
}

async function keep() {
  menuOpen.value = false
  try {
    emit('update', await api.restorePost(props.post.id))
  } catch (e) {
    toastError(e)
  }
}

const REASONS = ['SPAM', 'RUDE', 'OFF_TOPIC', 'OTHER']
</script>

<template>
  <article class="card post" :class="{ 'post-hidden': hidden, 'post-staff': post.staff }">
    <header class="post-head">
      <span class="post-avatar" aria-hidden="true">{{ initial }}</span>
      <div class="post-who">
        <strong>{{ post.authorName }}</strong>
        <span v-if="post.staff" class="staff-badge">{{ t('spaces.staffBadge') }}</span>
        <span v-else-if="post.mine" class="muted small">· {{ t('spaces.you') }}</span>
        <time class="muted small" :datetime="post.createTime">{{ ago(post.createTime, now) }}</time>
      </div>
      <div v-if="canReport || canDelete" class="post-menu">
        <button
          type="button"
          class="icon-btn"
          :aria-label="t('spaces.more')"
          :aria-expanded="menuOpen"
          @click="menuOpen = !menuOpen; reporting = false"
        >⋯</button>
        <div v-if="menuOpen" class="post-menu-list" role="menu">
          <template v-if="reporting">
            <span class="muted small post-menu-title">{{ t('spaces.reportWhy') }}</span>
            <button v-for="r in REASONS" :key="r" type="button" role="menuitem" @click="report(r)">
              {{ t(`spaces.reasons.${r}`) }}
            </button>
          </template>
          <template v-else>
            <button v-if="canReport" type="button" role="menuitem" @click="reporting = true">{{ t('spaces.report') }}</button>
            <button v-if="staffViewer && !hidden" type="button" role="menuitem" @click="hide">{{ t('spaces.hide') }}</button>
            <button v-if="staffViewer && (hidden || post.reports)" type="button" role="menuitem" @click="keep">{{ t('spaces.keep') }}</button>
            <button v-if="canDelete" type="button" role="menuitem" class="danger" @click="remove">{{ t('spaces.delete') }}</button>
          </template>
        </div>
      </div>
    </header>

    <p v-if="hidden" class="notice notice-warn small post-state">
      {{ post.hiddenReason === 'REPORTS' ? t('spaces.hiddenReports') : t('spaces.hiddenStaff') }}
      <template v-if="post.hideNote"> “{{ post.hideNote }}”</template>
      <template v-if="post.mine"> {{ t('spaces.onlyYou') }}</template>
    </p>
    <p v-else-if="staffViewer && post.reports" class="notice notice-warn small post-state">
      {{ t('spaces.reportCount', { n: post.reports }) }}
    </p>

    <p v-if="post.body" class="post-body">{{ post.body }}</p>
    <DrinkCard v-if="post.drink" :card="post.drink" :can-order="!staffViewer" />

    <footer class="post-actions">
      <button
        type="button"
        class="post-action"
        :class="{ on: post.liked }"
        :aria-pressed="post.liked"
        :disabled="hidden"
        @click="toggleLike"
      >
        <span aria-hidden="true">{{ post.liked ? '♥' : '♡' }}</span>
        {{ post.likes }}<span class="sr-only"> {{ t('spaces.likes') }}</span>
      </button>
      <button type="button" class="post-action" :aria-expanded="showComments" @click="toggleComments">
        <span aria-hidden="true">💬</span> {{ post.comments }}<span class="sr-only"> {{ t('spaces.commentsLabel') }}</span>
      </button>
    </footer>

    <section v-if="showComments" class="comments">
      <p v-if="commentsLoading" class="muted small">{{ t('spaces.loading') }}</p>
      <ul v-else-if="comments.length" class="comment-list">
        <li v-for="c in comments" :key="c.id">
          <strong>{{ c.authorName }}</strong>
          <span v-if="c.staff" class="staff-badge">{{ t('spaces.staffBadge') }}</span>
          <span class="comment-body">{{ c.body }}</span>
          <time class="muted small">{{ ago(c.createTime, now) }}</time>
          <button
            v-if="c.mine || staffViewer"
            type="button"
            class="icon-btn small"
            :aria-label="t('spaces.deleteComment')"
            @click="removeComment(c)"
          >×</button>
        </li>
      </ul>
      <p v-else class="muted small">{{ t('spaces.noComments') }}</p>
      <form v-if="canWrite && !hidden" class="comment-form" @submit.prevent="send">
        <input v-model="draft" type="text" maxlength="300" :placeholder="t('spaces.commentPlaceholder')" :aria-label="t('spaces.commentPlaceholder')" />
        <button type="submit" class="btn btn-sm btn-primary" :disabled="!draft.trim() || sending">{{ t('spaces.send') }}</button>
      </form>
      <button v-else-if="!hidden && !staffViewer" type="button" class="link-btn small" @click="$emit('join')">
        {{ t('spaces.joinToComment') }}
      </button>
    </section>
  </article>
</template>
