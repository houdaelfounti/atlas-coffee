import { reactive } from 'vue'
import { api } from './api'

// Atlas Rewards status of the logged-in customer, shared by the Rewards page and the cart's
// "you will earn" line. The server decides everything; this is only a cache for display.
export const rewards = reactive({ userId: null, status: null })

export function resetRewards(userId) {
  if (rewards.userId !== userId) {
    rewards.userId = userId
    rewards.status = null
  }
}

/** Loads the status; throws only if asked (the Rewards page shows the error, the cart stays quiet). */
export async function loadRewards({ quiet = true } = {}) {
  try {
    rewards.status = await api.rewards()
  } catch (e) {
    if (!quiet) throw e
  }
  return rewards.status
}

/**
 * Same rule as the server (BR-13, BR-19): whole yuan paid x the level's percentage x the event boost
 * (200 on a double-beans day), rounded down once.
 */
export function beansFor(amount, percent, boost = 100) {
  if (!(amount > 0)) return 0
  return Math.floor((Math.floor(amount) * percent * boost) / 10000)
}

/** A fresh id per redeem intent: a double click or a retry sends the same id, so beans are spent once. */
export function newRequestId() {
  if (globalThis.crypto?.randomUUID) return crypto.randomUUID()
  return `r-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 10)}`
}
