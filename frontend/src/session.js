import { reactive } from 'vue'

// Who is logged in. The JWT is kept in localStorage so a page reload keeps the session; the gateway
// checks it on every call and answers HTTP 401 once it expires (24 h).
const KEY = 'atlas.session'

function load() {
  try {
    return JSON.parse(localStorage.getItem(KEY)) || {}
  } catch {
    return {}
  }
}

const saved = load()

export const session = reactive({
  token: saved.token || null,
  user: saved.user || null,
})

function persist() {
  localStorage.setItem(KEY, JSON.stringify({ token: session.token, user: session.user }))
}

export function saveSession(token, user) {
  session.token = token
  session.user = user
  persist()
}

export function updateUser(user) {
  session.user = user
  persist()
}

export function clearSession() {
  session.token = null
  session.user = null
  localStorage.removeItem(KEY)
}

export function isBarista() {
  return session.user?.role === 'BARISTA'
}

/** Where each role lands after login. */
export function homeFor(user) {
  return user?.role === 'BARISTA' ? '/barista' : '/menu'
}
