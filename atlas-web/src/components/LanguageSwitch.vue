<script setup>
import { useI18n } from 'vue-i18n'
import { LOCALES, setLocale } from '../i18n'

const { locale, t } = useI18n()
</script>

<template>
  <div class="lang-switch" role="group" :aria-label="t('app.language')">
    <button
      v-for="l in LOCALES"
      :key="l.code"
      type="button"
      :class="{ active: locale === l.code }"
      :aria-pressed="locale === l.code"
      :lang="l.code === 'zh' ? 'zh-CN' : 'en'"
      @click="setLocale(l.code)"
    >
      {{ l.label }}
    </button>
  </div>
</template>
