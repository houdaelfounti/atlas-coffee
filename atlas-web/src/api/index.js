import http from './http'
import { updateUser } from '../session'

// One function per gateway route (see api-gateway application.yml). Each resolves to the `data` part
// of the response or rejects with an ApiError.
export const api = {
  login: (username, password) => http.post('/user/login', { username, password }),
  me: () => http.get('/user/me'),
  myCoupons: () => http.get('/coupon/my'),

  drinks: () => http.get('/menu/drinks'),

  store: () => http.get('/order/store'),
  placeOrder: (items, couponId) => http.post('/order/place', { items, couponId }),
  myOrders: () => http.get('/order/my'),
  order: (orderNo) => http.get(`/order/${orderNo}`),
  pay: (orderNo) => http.post(`/order/pay/${orderNo}`),
  cancel: (orderNo) => http.post(`/order/cancel/${orderNo}`),
  refund: (orderNo) => http.post(`/order/refund/${orderNo}`),

  // Barista only (the order service answers 403 for anyone else)
  queue: () => http.get('/order/queue'),
  prepare: (orderNo) => http.post(`/order/prepare/${orderNo}`),
  ready: (orderNo) => http.post(`/order/ready/${orderNo}`),
  pickup: (orderNo, code) => http.post(`/order/pickup/${orderNo}/${encodeURIComponent(code)}`),
}

/** Reloads the logged-in user, e.g. to show the wallet balance after a payment. */
export async function refreshUser() {
  const user = await api.me()
  updateUser(user)
  return user
}
