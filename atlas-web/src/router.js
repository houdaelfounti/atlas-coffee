import { createRouter, createWebHistory } from 'vue-router'
import { session, homeFor } from './session'

const routes = [
  { path: '/login', component: () => import('./views/LoginView.vue'), meta: { public: true } },
  { path: '/menu', component: () => import('./views/MenuView.vue'), meta: { role: 'CUSTOMER' } },
  { path: '/orders', component: () => import('./views/OrdersView.vue'), meta: { role: 'CUSTOMER' } },
  { path: '/orders/:orderNo', component: () => import('./views/OrderDetailView.vue'), props: true },
  { path: '/wallet', component: () => import('./views/WalletView.vue'), meta: { role: 'CUSTOMER' } },
  { path: '/rewards', component: () => import('./views/RewardsView.vue'), meta: { role: 'CUSTOMER' } },
  { path: '/event', component: () => import('./views/EventView.vue'), meta: { role: 'CUSTOMER' } },
  // Coffee spaces: customers and staff (staff post with a badge and moderate).
  { path: '/spaces', component: () => import('./views/SpacesView.vue') },
  { path: '/spaces/:spaceKey', component: () => import('./views/SpaceView.vue'), props: true },
  { path: '/barista', component: () => import('./views/BaristaView.vue'), meta: { role: 'BARISTA' } },
  { path: '/support', component: () => import('./views/SupportView.vue'), meta: { role: 'BARISTA' } },
  { path: '/:pathMatch(.*)*', redirect: () => (session.token ? homeFor(session.user) : '/login') },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

// The real check is the gateway's JWT filter and the services' role checks; this only keeps the UI
// from showing pages the user cannot use.
router.beforeEach((to) => {
  if (to.meta.public) {
    return session.token ? homeFor(session.user) : true
  }
  if (!session.token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.meta.role && session.user?.role !== to.meta.role) {
    return homeFor(session.user)
  }
  return true
})

export default router
