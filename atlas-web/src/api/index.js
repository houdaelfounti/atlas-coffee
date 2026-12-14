import http from './http'
import { updateUser } from '../session'

// One function per gateway route (see api-gateway application.yml). Each resolves to the `data` part
// of the response or rejects with an ApiError.
export const api = {
  login: (username, password) => http.post('/user/login', { username, password }),
  me: () => http.get('/user/me'),
  myCoupons: () => http.get('/coupon/my'),
  wallet: () => http.get('/wallet'),
  topUp: (amount, requestId) => http.post('/wallet/top-up', null, { params: { amount, requestId } }),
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
  // Flash drops (service-flash): today's drops, a tap to grab a cup, giving a won cup back; then the
  // order service turns the won cup into an order at the drop price.
  flashDrops: () => http.get('/flash/drops'),
  grabFlash: (key) => http.post(`/flash/${encodeURIComponent(key)}/grab`),
  giveBackFlash: (key) => http.post(`/flash/${encodeURIComponent(key)}/give-back`),
  placeFlash: (instance) => http.post(`/order/flash/${encodeURIComponent(instance)}`),

  // Coffee spaces (service-community): feeds, posts with drink cards, comments, likes, reports, moderation.
  spaces: () => http.get('/community/spaces'),
  space: (key) => http.get(`/community/spaces/${key}`),
  joinSpace: (key) => http.post(`/community/spaces/${key}/join`),
  leaveSpace: (key) => http.post(`/community/spaces/${key}/leave`),
  feed: (key, before) => http.get(`/community/spaces/${key}/posts`, { params: { before } }),
  publishPost: (key, text, drink) => http.post(`/community/spaces/${key}/posts`, { text, drink }),
  deletePost: (id) => http.post(`/community/posts/${id}/delete`),
  likePost: (id) => http.post(`/community/posts/${id}/like`),
  unlikePost: (id) => http.post(`/community/posts/${id}/unlike`),
  reportPost: (id, reason) => http.post(`/community/posts/${id}/report`, { reason }),
  comments: (id) => http.get(`/community/posts/${id}/comments`),
  addComment: (id, text) => http.post(`/community/posts/${id}/comments`, { text }),
  deleteComment: (id) => http.post(`/community/comments/${id}/delete`),
  moderation: () => http.get('/community/moderation'),
  hidePost: (id, note) => http.post(`/community/posts/${id}/hide`, { note }),
  restorePost: (id) => http.post(`/community/posts/${id}/restore`),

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
