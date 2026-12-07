import { createApp } from 'vue'
import App from './App.vue'
import router from './router'
import { setUnauthorizedHandler } from './api/http'
import { clearSession } from './session'
import { i18n } from './i18n'
import './styles.css'

// HTTP 401 from the gateway: the token is missing, forged or expired. Drop it and go back to login.
setUnauthorizedHandler(() => {
  clearSession()
  const current = router.currentRoute.value
  if (current.path !== '/login') {
    router.push({ path: '/login', query: { expired: '1', redirect: current.fullPath } })
  }
})

createApp(App).use(router).use(i18n).mount('#app')
