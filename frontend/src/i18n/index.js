import { createI18n } from 'vue-i18n'
import en from './en'
import zh from './zh'

// UI language: English or Simplified Chinese. Menu texts come from the server in both languages
// ({ en, zh } objects, see loc()), so switching needs no request and the menu cache holds one entry.
const KEY = 'atlas.locale'

export const LOCALES = [
  { code: 'en', label: 'EN' },
  { code: 'zh', label: '中文' },
]

function initialLocale() {
  const saved = localStorage.getItem(KEY)
  if (LOCALES.some((l) => l.code === saved)) return saved
  return (navigator.language || '').toLowerCase().startsWith('zh') ? 'zh' : 'en'
}

export const i18n = createI18n({
  legacy: false,
  locale: initialLocale(),
  fallbackLocale: 'en',
  messages: { en, zh },
})

function applyHtmlLang(code) {
  document.documentElement.lang = code === 'zh' ? 'zh-CN' : 'en'
}

applyHtmlLang(i18n.global.locale.value)

export function currentLocale() {
  return i18n.global.locale.value
}

export function setLocale(code) {
  i18n.global.locale.value = code
  localStorage.setItem(KEY, code)
  applyHtmlLang(code)
}

/** BCP 47 tag for dates and numbers. */
export function localeTag() {
  return currentLocale() === 'zh' ? 'zh-CN' : 'en-US'
}

/** Picks the current language from a server text { en, zh }; falls back to the other one. */
export function loc(text) {
  if (!text) return ''
  if (typeof text === 'string') return text
  return text[currentLocale()] || text.en || text.zh || ''
}

/** The other language, e.g. to show 拿铁 under "Latte". Empty when it would repeat the first. */
export function locOther(text) {
  if (!text || typeof text === 'string') return ''
  const other = currentLocale() === 'zh' ? text.en : text.zh
  return other && other !== loc(text) ? other : ''
}

/**
 * Message for an ApiError. Server messages are English and often more specific ("Latte is sold out"),
 * so English shows them; Chinese shows a translation per business code.
 */
export function errorMessage(error) {
  const { t, te } = i18n.global
  const code = error?.code
  // service-user answers a wrong password with business code 401 in an HTTP 200; the gateway's 401 is HTTP 401.
  if (code === 401 && error?.status !== 401) {
    return currentLocale() === 'en' && error?.message ? error.message : t('errors.badLogin')
  }
  if (currentLocale() !== 'en' && code != null && te(`errors.${code}`)) {
    return t(`errors.${code}`)
  }
  return error?.message || t('errors.unknown')
}
