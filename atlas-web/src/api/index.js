import http from './http'
import { updateUser } from '../session'

// One function per gateway route (see api-gateway application.yml). Each resolves to the `data` part
// of the response or rejects with an ApiError.
export const api = {
  login: (username, password) => http.post('/user/login', { username, password }),
  me: () => http.get('/user/me'),
  myCoupons: () => http.get('/coupon/my'),
  rewards: () => http.get('/rewards/me'),
  joinRewards: () => http.post('/rewards/join'),
  redeemReward: (code, requestId) => http.post(`/rewards/redeem/${encodeURIComponent(code)}`, null, { params: { requestId } }),

  drinks: () => http.get('/menu/drinks'),

  store: () => http.get('/order/store'),
  placeOrder: (items, couponId) => http.post('/order/place', { items, couponId }),
  // The cart's price now (menu prices + offers + hints), reserving nothing.
  quote: (items) => http.post('/order/quote', { items }),
  myOrders: () => http.get('/order/my'),
  order: (orderNo) => http.get(`/order/${orderNo}`),
  pay: (orderNo) => http.post(`/order/pay/${orderNo}`),
  cancel: (orderNo) => http.post(`/order/cancel/${orderNo}`),
  refund: (orderNo) => http.post(`/order/refund/${orderNo}`),

  // Seasonal events (service-promo): today's event, the advent calendar, opening today's door.
  currentEvent: () => http.get('/promo/events/current'),
  advent: () => http.get('/promo/advent'),
  openDoor: (day) => http.post(`/promo/advent/open/${day}`),
  // Offers and combos (service-promo): Study Session, Family Table, Little Ones, Bring a Friend.
  offers: () => http.get('/promo/offers'),

  // Assistant (service-assistant). A chat answer may take a few model round trips: longer timeout.
  assistantInfo: () => http.get('/assistant/info'),
  chat: (message, history, lang) => http.post('/assistant/chat', { message, history, lang }, { timeout: 60000 }),
  myTickets: () => http.get('/assistant/tickets/my'),
  openTicket: ({ subject, message, orderNo }) => http.post('/assistant/tickets', { subject, message, orderNo }),
  ticketMessage: (ticketNo, message) => http.post(`/assistant/tickets/${ticketNo}/messages`, { message }),
  ticketRead: (ticketNo) => http.post(`/assistant/tickets/${ticketNo}/read`),
  closeTicket: (ticketNo) => http.post(`/assistant/tickets/${ticketNo}/close`),
  // Staff side of support (role BARISTA)
  inbox: (status) => http.get('/assistant/tickets/inbox', { params: { status } }),
  inboxCount: () => http.get('/assistant/tickets/inbox/count'),
  staffReply: (ticketNo, message) => http.post(`/assistant/tickets/${ticketNo}/reply`, { message }),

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
