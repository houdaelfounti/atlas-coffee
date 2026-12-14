#!/usr/bin/env node
// Atlas Coffee: demo and test driver. Talks to the running system through the API gateway only,
// exactly like the front end, so every governance effect it shows is the real one.
//
//   node scripts/demo.mjs race [buyers]     AC-9   parallel orders for the last Lattes: never oversold
//   node scripts/demo.mjs burst [requests]  AC-10  parallel orders above the Sentinel QPS: "The store is busy"
//   node scripts/demo.mjs breaker [orders]  AC-11  orders one by one while service-menu is stopped: fallback, then circuit open
//   node scripts/demo.mjs lb [calls]        AC-12  service-order -> service-user through the load balancer: ports alternate
//   node scripts/demo.mjs cache [drinkId]   AC-13  the same drink twice: database, then Redis
//   node scripts/demo.mjs store             AC-18  opening hours as service-order currently sees them (Nacos Config)
//   node scripts/demo.mjs spaces [posts]           one customer posts in a burst: Sentinel hot-parameter rule per customer
//   node scripts/demo.mjs flash [customers]        a crowd taps the moment a flash drop opens: exactly N cups, one each
//
// Orders created by race, burst and breaker are cancelled at the end (stock comes back); add --keep to leave them.
// Posts created by spaces are deleted at the end; add --keep to leave them.
// flash uses simulated customers (ids 900000+, tokens signed with JWT_SECRET, default the dev secret) and never
// orders: the cups they win go back to the pool after the claim time; add --give-back to return them at once.
// Never pays and never uses a coupon, so the MySQL data (wallets, coupons) is not changed.
//
// Environment: ATLAS_API (default http://localhost:9000/api), ATLAS_USER / ATLAS_PASSWORD (default alice / 123456,
// a seed demo account), REDIS_DB (default 0, the database service-menu caches in). Needs Node 18+.

import { execFileSync } from 'node:child_process'
import { createHmac } from 'node:crypto'

const API = (process.env.ATLAS_API || 'http://localhost:9000/api').replace(/\/$/, '')
const USER = process.env.ATLAS_USER || 'alice'
const PASSWORD = process.env.ATLAS_PASSWORD || '123456'
const REDIS_DB = process.env.REDIS_DB || '0'

// Seed menu ids (service-menu data.sql). Orders use each item's default options (Medium, Iced, ...).
const LATTE = 1
const AMERICANO = 3

const args = process.argv.slice(2)
const keep = args.includes('--keep')
const [command = 'help', countArg] = args.filter((a) => !a.startsWith('--'))
const count = (fallback) => {
  const n = Number.parseInt(countArg ?? fallback, 10)
  return Number.isInteger(n) && n > 0 ? n : fallback
}

// ---------------------------------------------------------------- HTTP

/** One call through the gateway. Business errors arrive as HTTP 200 with a code in the body. */
async function call(method, path, { token, body } = {}) {
  const headers = { 'Content-Type': 'application/json' }
  if (token) headers.Authorization = `Bearer ${token}`
  const started = performance.now()
  let res
  try {
    res = await fetch(API + path, { method, headers, body: body ? JSON.stringify(body) : undefined })
  } catch (e) {
    throw new Error(`Cannot reach ${API} (${e.cause?.code || e.message}). Is the API gateway running?`)
  }
  const ms = Math.round(performance.now() - started)
  const json = await res.json().catch(() => null)
  return {
    code: json?.code ?? res.status,
    message: json?.message ?? res.statusText,
    data: json?.data,
    ms,
  }
}

async function login(username = USER, password = PASSWORD) {
  const r = await call('POST', '/user/login', { body: { username, password } })
  if (r.code !== 200) throw new Error(`Login as ${username} failed: ${r.message}`)
  return r.data.token
}

const placeOrder = (token, drinkId, quantity = 1) =>
  call('POST', '/order/place', { token, body: { items: [{ drinkId, quantity }] } })

async function stockOf(token, drinkId) {
  const r = await call('GET', `/menu/drink/${drinkId}`, { token })
  if (r.code !== 200) throw new Error(`Cannot read drink ${drinkId}: ${r.message}`)
  return r.data.stock
}

/** Runs redis-cli in the atlas-redis container; null when Docker or the container is not reachable. */
function redis(...command) {
  try {
    return execFileSync('docker', ['exec', 'atlas-redis', 'redis-cli', '-n', REDIS_DB, ...command], {
      encoding: 'utf8',
      stdio: ['ignore', 'pipe', 'ignore'],
    }).trim()
  } catch {
    return null
  }
}

/** Deletes menu::<id> so the next read really goes to the database. Best effort. */
const evictCache = (drinkId) => redis('del', `menu::${drinkId}`) !== null

// ---------------------------------------------------------------- output

function outcome(r) {
  if (r.code === 200) return 'created'
  if (r.code === 429) return 'busy (Sentinel flow rule)'
  if (r.code === 1004) return 'sold out'
  if (r.code === 503) return /circuit open/.test(r.message) ? 'circuit open (fallback, call skipped)' : 'menu unavailable (fallback)'
  return `${r.code} ${r.message}`
}

function tally(results) {
  const counts = new Map()
  for (const r of results) counts.set(outcome(r), (counts.get(outcome(r)) ?? 0) + 1)
  for (const [label, n] of counts) console.log(`  ${String(n).padStart(3)} x ${label}`)
}

const created = (results) => results.filter((r) => r.code === 200).map((r) => r.data.order.orderNo)

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms))

let failures = 0
function check(ok, text) {
  console.log(`  ${ok ? 'PASS' : 'FAIL'}  ${text}`)
  if (!ok) failures++
}

/** Cancels the orders a test created, so their stock goes back (BR-09/BR-12 path). */
async function cleanUp(token, orderNos) {
  if (!orderNos.length) return
  if (keep) {
    console.log(`\nKept ${orderNos.length} order(s) (--keep). Unpaid orders are cancelled automatically after the timeout.`)
    return
  }
  const results = await Promise.all(orderNos.map((no) => call('POST', `/order/cancel/${no}`, { token })))
  const cancelled = results.filter((r) => r.code === 200).length
  console.log(`\nCancelled the ${cancelled} test order(s) again${cancelled < orderNos.length ? ` (${orderNos.length - cancelled} could not be cancelled)` : ''}.`)
}

// ---------------------------------------------------------------- commands

async function race() {
  const buyers = count(5)
  const token = await login()
  evictCache(LATTE)
  const before = await stockOf(token, LATTE)
  console.log(`Latte has ${before} cup(s) left. ${buyers} customers order 1 cup each at the same moment...\n`)

  const results = await Promise.all(Array.from({ length: buyers }, () => placeOrder(token, LATTE)))
  tally(results)

  const orders = created(results)
  const after = await stockOf(token, LATTE)
  console.log(`\nStock after: ${after}`)
  check(after >= 0, 'stock never negative')
  check(orders.length <= before, `no more orders than cups (${orders.length} orders for ${before} cups)`)
  check(before - after === orders.length, `every order took exactly its cup (${before} - ${after} = ${orders.length})`)
  if (results.some((r) => r.code === 429)) {
    console.log('  Note: some requests were stopped by the flow rule before the stock check; use at most place-order-qps buyers to test stock alone.')
  }

  await cleanUp(token, orders)
  if (!keep && orders.length) console.log(`Stock back to ${await stockOf(token, LATTE)}.`)
}

async function burst() {
  const requests = count(10)
  const token = await login()
  console.log(`${requests} orders for an Americano at the same moment (Sentinel rule "placeOrder" allows place-order-qps per second)...\n`)
  const results = await Promise.all(Array.from({ length: requests }, () => placeOrder(token, AMERICANO)))
  tally(results)
  console.log('\nSentinel Dashboard (http://localhost:8858) > service-order > Real-time monitoring shows the blocked QPS on placeOrder.')
  await cleanUp(token, created(results))
}

async function breaker() {
  const orders = count(5)
  const token = await login()
  console.log(`Placing ${orders} orders one by one. With service-menu stopped: the first calls fail ("unavailable"),`)
  console.log('then the circuit opens and the fallback answers at once without calling service-menu.\n')
  const results = []
  for (let i = 1; i <= orders; i++) {
    if (i > 1) await sleep(300) // stay below the flow rule's QPS, so only the breaker answers
    const r = await placeOrder(token, AMERICANO)
    results.push(r)
    console.log(`  #${i}  ${String(r.ms).padStart(5)} ms  ${outcome(r)}`)
  }
  const failed = results.some((r) => r.code === 503)
  const opened = results.some((r) => r.code === 503 && /circuit open/.test(r.message))
  if (failed && !opened) {
    console.log('\nThe circuit stayed closed: the breaker counts the last 10 s (stat-window-seconds), and successful orders')
    console.log('placed just before this run keep the error ratio under 50 %. Wait 10 s and run again, or pass a higher count.')
  }
  console.log('\nStart service-menu again; within about 10 s (open-seconds) orders go through again.')
  await cleanUp(token, created(results))
}

async function lb() {
  const calls = count(6)
  const token = await login()
  console.log(`service-order calls service-user by name ${calls} times (Spring Cloud LoadBalancer, round robin):\n`)
  const ports = new Set()
  for (let i = 1; i <= calls; i++) {
    const r = await call('GET', '/order/lb/port', { token })
    if (r.code !== 200) {
      console.log(`  #${i}  ${r.code} ${r.message}`)
      continue
    }
    ports.add(r.data.userPort)
    console.log(`  #${i}  service-order :${r.data.orderPort}  ->  service-user :${r.data.userPort}`)
  }
  console.log(`\nservice-user instances that answered: ${[...ports].join(', ') || 'none'}`)
  if (ports.size === 1) {
    console.log('Only one instance: start a second UserApplication with -Dserver.port=8072, wait about 5 s, run again.')
  }
}

async function cache() {
  const drinkId = count(1)
  const key = `menu::${drinkId}`
  const token = await login()
  if (!evictCache(drinkId)) {
    throw new Error('This demo needs Docker access to the atlas-redis container (docker exec atlas-redis redis-cli).')
  }
  console.log(`Redis key ${key}: deleted, so the next read has to go to the database.\n`)

  const first = await call('GET', `/menu/drink/${drinkId}`, { token })
  if (first.code !== 200) throw new Error(first.message)
  const ttl = redis('ttl', key)
  console.log(`  1st read  ${String(first.ms).padStart(4)} ms  from the database: service-menu logs "Cache miss: loading drink ${drinkId} ..."`)
  console.log(`            Redis key ${key} now exists, expires in ${ttl} s`)

  const second = await call('GET', `/menu/drink/${drinkId}`, { token })
  console.log(`  2nd read  ${String(second.ms).padStart(4)} ms  from Redis: no new "Cache miss" line in the service-menu log`)

  console.log('\nThe log line and the Redis key are the evidence. Timing is not: the menu database is an in-memory H2,')
  console.log('so on a warm service both reads take a few milliseconds.')
}

async function store() {
  const token = await login()
  const r = await call('GET', '/order/store', { token })
  if (r.code !== 200) throw new Error(r.message)
  const s = r.data
  console.log(`Opening hours ${s.hours} (${s.zone}): ${s.openNow ? 'OPEN now' : 'CLOSED now'}`)
  console.log('Edit atlas.store.* in service-order.yaml in the Nacos console, Publish, and run this again: no restart needed.')
}

async function spaces() {
  const posts = count(5)
  const space = 'tea'
  const [token, other] = await Promise.all([login(), login('bob', '123456')])
  const before = await call('GET', `/community/spaces/${space}`, { token: other })
  if (before.code !== 200) throw new Error(`Cannot open the ${space} space: ${before.message}. Is service-community running?`)
  await Promise.all([
    call('POST', `/community/spaces/${space}/join`, { token }),
    call('POST', `/community/spaces/${space}/join`, { token: other }),
  ])
  console.log(`${USER} posts ${posts} times in a row in "${before.data.name.en}" (Sentinel hot-parameter rule, counted per customer):\n`)
  const mine = []
  for (let i = 1; i <= posts; i++) {
    const r = await call('POST', `/community/spaces/${space}/posts`, { token, body: { text: `Demo post ${i} from ${USER}` } })
    if (r.code === 200) mine.push([token, r.data.id])
    const label = r.code === 200 ? `published (post ${r.data.id})` : r.code === 1021 ? `refused: ${r.message}` : `${r.code} ${r.message}`
    console.log(`  #${i}  ${String(r.ms).padStart(4)} ms  ${label}`)
  }
  const bob = await call('POST', `/community/spaces/${space}/posts`, { token: other, body: { text: 'Demo post from bob' } })
  if (bob.code === 200) mine.push([other, bob.data.id])
  console.log(`\n  bob, right after:  ${bob.code === 200 ? 'published: other customers are not slowed down' : `${bob.code} ${bob.message}`}`)
  check(mine.length >= 1 && bob.code === 200, 'the limit applies to one customer, not to everyone')
  console.log('\nservice-community logs "communityPost blocked for user ... by Sentinel hot-parameter rule".')
  console.log('Change posts-per-minute in service-community.yaml in Nacos, Publish, and run this again (wait a minute first).')
  if (keep) {
    console.log(`\nKept ${mine.length} post(s) (--keep).`)
  } else {
    await Promise.all(mine.map(([t, id]) => call('POST', `/community/posts/${id}/delete`, { token: t })))
    if (!before.data.joined) await call('POST', `/community/spaces/${space}/leave`, { token: other })
    console.log(`\nDeleted the ${mine.length} demo post(s) again.`)
  }
}

// ---------------------------------------------------------------- flash drop

/** A customer token as service-user would sign it (HS256), for simulated customers that have no account. */
function customerToken(id) {
  const secret = process.env.JWT_SECRET || 'dev-only-insecure-jwt-secret-change-me'
  const part = (o) => Buffer.from(JSON.stringify(o)).toString('base64url')
  const now = Math.floor(Date.now() / 1000)
  const body = `${part({ alg: 'HS256' })}.${part({ uid: id, role: 'CUSTOMER', sub: `crowd${id}`, iat: now, exp: now + 3600 })}`
  return `${body}.${createHmac('sha256', secret).update(body).digest('base64url')}`
}

function flashOutcome(r) {
  if (r.code === 200) return r.data.result === 'WON' ? 'got a cup' : 'already has a cup'
  if (r.code === 1023) return 'too late, sold out'
  if (r.code === 429) return /One tap/.test(r.message) ? 'slowed down: per-customer rule' : 'turned away: crowd rule (tap again)'
  if (r.code === 1022) return 'not live'
  if (r.code === 401) return '401 (JWT_SECRET differs from the gateway\'s)'
  return `${r.code} ${r.message}`
}

async function flash() {
  const crowd = count(300)
  const giveBack = args.includes('--give-back')
  const watcher = customerToken(900000)
  const list = await call('GET', '/flash/drops', { token: watcher })
  if (list.code === 401) throw new Error('The gateway refused the simulated customers: run with the same JWT_SECRET as the gateway.')
  if (list.code !== 200) {
    throw new Error(`GET ${API}/flash/drops answered ${list.code} ${list.message}. Is service-flash running and registered in Nacos, ` +
      'and is the gateway the current build (it needs the flash route)? A proxy in this terminal (http_proxy / NODE_USE_ENV_PROXY ' +
      'without localhost in NO_PROXY) also sends localhost calls elsewhere.')
  }
  const offset = list.data[0] ? list.data[0].serverTime - Date.now() : 0
  const soon = (d) => d.status === 'UPCOMING' && d.startsAt - (Date.now() + offset) < 5 * 60_000
  let drop = list.data.find((d) => d.status === 'LIVE') ?? list.data.find(soon)
  if (!drop) {
    const next = list.data.map((d) => `${d.key} ${d.status.toLowerCase()}, next run ${new Date(d.nextStartsAt).toLocaleTimeString()}`)
    console.log(`No flash drop is live or opens in the next 5 minutes (${next.join('; ') || 'none configured'}).`)
    console.log('In the Nacos console, set atlas.flash.drops.<key>.daily-at in service-flash.yaml to a minute from now')
    console.log('(HH:mm, Asia/Shanghai time) and Publish: the drop opens then, with a fresh set of cups.')
    process.exit(1)
  }
  if (drop.status === 'UPCOMING') {
    console.log(`${drop.name.en}: ${drop.cups} cups, opens at ${new Date(drop.startsAt - offset).toLocaleTimeString()}. Waiting...`)
    while (drop.startsAt - (Date.now() + offset) > 0) {
      const left = drop.startsAt - (Date.now() + offset)
      if (left > 10_000) process.stdout.write(`  ${Math.ceil(left / 1000)} s\n`)
      await sleep(Math.min(left, 10_000))
    }
  }
  const before = (await call('GET', '/flash/drops', { token: watcher })).data.find((d) => d.key === drop.key)
  console.log(`\n${crowd} customers tap "Grab" at the same moment, and customer 900000 taps 5 times (${before.cupsLeft} of ${before.cups} cups left):\n`)

  const taps = []
  for (let i = 1; i <= crowd; i++) taps.push({ id: 900000 + i, token: customerToken(900000 + i) })
  for (let i = 0; i < 5; i++) taps.push({ id: 900000, token: watcher })
  const started = performance.now()
  const results = await Promise.all(taps.map((t) => call('POST', `/flash/${drop.key}/grab`, { token: t.token }).then((r) => ({ ...r, id: t.id }))))
  const elapsed = Math.round(performance.now() - started)

  const counts = new Map()
  for (const r of results) counts.set(flashOutcome(r), (counts.get(flashOutcome(r)) ?? 0) + 1)
  for (const [label, n] of counts) console.log(`  ${String(n).padStart(4)} x ${label}`)
  const winners = results.filter((r) => r.code === 200 && r.data.result === 'WON')
  const winnerIds = new Set(winners.map((r) => r.id))
  const after = (await call('GET', '/flash/drops', { token: watcher })).data.find((d) => d.key === drop.key)
  console.log(`\n  all ${taps.length} answers in ${elapsed} ms; ${after.cupsLeft} of ${after.cups} cups left${after.soldOutSeconds != null ? `, sold out ${after.soldOutSeconds} s after opening` : ''}`)
  const passed = results.filter((r) => r.code === 200 || r.code === 1023).length
  check(winners.length <= before.cupsLeft, `never more cups than there were (${winners.length} won, ${before.cupsLeft} left before)`)
  check(winnerIds.size === winners.length, 'nobody got two cups')
  check(before.cupsLeft - after.cupsLeft === winners.length, 'cups left went down by exactly the number won')
  if (passed > before.cupsLeft) check(winners.length === before.cupsLeft, 'every cup went to someone (more customers got through than there were cups)')
  check(results.filter((r) => r.id === 900000 && r.code === 200 && r.data.result === 'WON').length <= 1,
    'customer 900000 tapped 5 times and holds at most one cup')
  console.log('\nservice-flash logs "Flash ...: customer ... got a cup" and "SOLD OUT ... s after it opened", and every 5 s')
  console.log('"flashGrab: Sentinel turned away ...". The Sentinel dashboard shows the blocked QPS on flashGrab.')

  if (giveBack) {
    await Promise.all(winners.map((r) => call('POST', `/flash/${drop.key}/give-back`, { token: customerToken(r.id) })))
    console.log(`\nGave the ${winners.length} cup(s) back (--give-back).`)
  } else if (winners.length) {
    console.log(`\nThe simulated customers never order: their ${winners.length} cup(s) go back to the pool after the claim time`)
    console.log('(log "unclaimed cup(s) back in the pool"), and real customers can grab them. --give-back returns them at once.')
  }
}

const USAGE = `Usage: node scripts/demo.mjs <command> [count] [--keep]

  race [buyers=5]       parallel orders for the last Lattes: never oversold (AC-9)
  burst [requests=10]   parallel orders above the Sentinel QPS: "The store is busy" (AC-10)
  breaker [orders=5]    run with service-menu stopped: fallback, then circuit open (AC-11)
  lb [calls=6]          service-user ports alternate through the load balancer (AC-12)
  cache [drinkId=1]     first read from the database, second from Redis (AC-13)
  store                 opening hours from Nacos Config (AC-18)
  spaces [posts=5]      one customer posts in a burst: 3 a minute, then refused; others unaffected
  flash [customers=300] a crowd taps when a flash drop opens: exactly N cups, one each, Sentinel limits

Gateway: ${API} (set ATLAS_API to change), user: ${USER} (ATLAS_USER / ATLAS_PASSWORD)`

const help = () => console.log(USAGE)

const commands = { race, burst, breaker, lb, cache, store, spaces, flash, help }

try {
  if (!commands[command]) {
    console.error(`Unknown command "${command}".\n`)
    help()
    process.exit(2)
  }
  await commands[command]()
  process.exit(failures ? 1 : 0)
} catch (e) {
  console.error(`Error: ${e.message}`)
  process.exit(1)
}
