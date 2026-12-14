# Demo recording script

Target length about 8 minutes (the brief allows 5 to 8); scene 7 (cache) is optional, and scene 5 can be cut short if you run long. Everything shown is the real system; the
only helper is `scripts/demo.mjs`, which calls the same gateway API as the front end.
"Say" lines are suggestions; keep them short and let the screen do the work.

## Before recording

Do this about 15 minutes before, then do one dry run and reset again.

1. **Infrastructure:** `docker compose up -d`, then `docker compose ps`: mysql, redis and nacos are `healthy`, sentinel is up.
2. **Nacos config:** in the Nacos console, `service-order.yaml` has the hours you want to start with
   (08 to 22 in the daytime; 0 to 24 if you record after 22:00 Shanghai time). If it is missing, run `backend/nacos/publish.sh`.
   For scene 3d, `service-promo.yaml` must put the recording day inside the Christmas event: if you
   record before Dec 14, set `start` to a few days before today (door N opens on start + N − 1) and add
   today's date to `double-beans`, then Publish. service-promo logs `Events changed from Nacos Config`.
3. **Fresh start of the services**, so the in-memory menu has 3 Lattes and no old orders:
   service-user (8071), a **second service-user on 8072**, service-promo, service-menu, service-order,
   service-community, service-flash, api-gateway. (service-promo keeps opened doors in memory, so restarting it closes
   them again; service-community goes back to its seed posts.)
   Start service-order **without** any `--atlas.store.*` arguments, or the Nacos change in scene 8 does nothing.
4. **Reset the shared data:**
   ```bash
   docker exec atlas-redis redis-cli flushall
   docker exec -i atlas-mysql mysql -uroot -proot atlas_user < sql/mysql/03-atlas-user-seed.sql
   ```
   The seed script resets wallets (alice 200) and coupons (WELCOME10 unused). To show joining Atlas
   Rewards from scratch, also remove memberships, bean history and coupons created by rewards:
   ```bash
   docker exec atlas-mysql mysql -uroot -proot atlas_user -e "DELETE FROM t_bean_ledger; DELETE FROM t_member; DELETE FROM t_coupon WHERE id > 3"
   ```
   Without the reset, a demo account that runs low can be topped up on the **Wallet** page (tap the
   balance in the header): ¥100 adds ¥105. The seed script does not clear `t_wallet_topup`, which is only
   history; `DELETE FROM t_wallet_topup` empties it.
5. **Front end:** `cd frontend && npm run dev`.
6. **Windows to have open:**
   - Browser window A at http://localhost:5173: the customer (alice). Logged out.
   - A **private window** (or another browser) B at http://localhost:5173: the barista. The login
     is kept per browser profile, so the barista cannot share alice's window.
   - Nacos console: Service Management > Service List. A second tab with `service-order.yaml` open in Edit.
   - Sentinel Dashboard (`sentinel` / `sentinel`): service-order > Real-time Monitoring.
   - For scene 3g, a third Nacos tab with `service-flash.yaml` open in Edit, and the service-flash log.
   - IDE run windows (or terminals) with the **service-order** and **service-menu** logs visible.
   - A terminal at the repository root for `node scripts/demo.mjs ...`.
7. Bigger fonts in the terminal and the browser, notifications off. Record with Cmd+Shift+5 (macOS).

## Scenes

| # | Time | Scene | Governance effect |
|---|---|---|---|
| 1 | 0:00 | Architecture | |
| 2 | 0:20 | Registry | Nacos discovery |
| 3 | 0:45 | Ordering flow in the browser: options, 中文, queue and ready alert, refund | Gateway, cross-service order, compensation |
| 3b | 3:45 | Assistant and support | 5th service, Feign fan-out, AI fallback |
| 3c | 4:30 | Atlas Rewards | Cross-service credit at pickup, idempotent ledger |
| 3d | — | Christmas event (swap with 3c, or show both if time allows) | 6th service, live calendar in Nacos, fail-closed menu |
| 3e | — | Offers and combos (30 s; can replace 3d) | Pricing across services, best combination, full-price fallback |
| 3f | — | Coffee spaces (40 s; can replace 3d or 3e) | 7th service, per-customer hot-parameter limit, reports and moderation |
| 3g | — | **Flash drop, the special feature** (1 min 30 s; show it, cut 3d to 3f first) | 8th service, Redis Lua (atomic cups), Sentinel flow + hot-parameter rules on one resource, bulkhead, cups returned on timeout |
| 4 | 5:00 | Gateway security | JWT, hidden internal endpoints |
| 5 | 5:20 | Load balancing | LoadBalancer + Feign |
| 6 | 5:40 | Concurrency | Atomic stock |
| 7 | — | Cache (optional, skip if long) | Redis |
| 8 | 6:10 | Flow control | Sentinel flow rule |
| 9 | 6:55 | Circuit breaker and fallback | Sentinel degrade rule |
| 10 | 7:55 | Live configuration | Nacos Config |
| 11 | 8:40 | Wrap-up | |

With every scene the recording runs about 9 minutes. To stay under 8: skip scene 7, keep scene 5 to
the one command, show either the refund (3.10) or scene 3c, not both, and pick 3c or 3d.

### 1. Architecture (20 s)

Show the architecture diagram (README or a slide).

> Say: "Atlas Coffee is a mobile ordering system: a Vue front end, an API gateway, and three
> services for users, menu and orders, on Spring Cloud Alibaba with Nacos, Sentinel and Redis."

### 2. Registry (25 s)

Nacos console > Service List: `api-gateway`, `service-menu`, `service-order`, `service-user`.
Open service-user's details: **two instances, 8071 and 8072**.

> Say: "Every service registers in Nacos by name. Services find each other here, never by address."

### 3. Ordering flow (3 min)

Window A:

1. Log in as **alice** (demo chip). Point at the open/closed badge, the wallet ¥200, the category
   rail, "Only 3 left" on Latte, Cold Brew **sold out**, Caramel Macchiato **not on sale**.
2. **Latte > Choose.** Pick **Large** (+¥4) and **Oat milk** (+¥3): the price moves to ¥35. Pick
   **Hot**: the picture turns into a paper cup. Quantity **2**, **Add to order** (¥70).
3. **Americano > Choose**, keep the defaults, **Add** (¥22). Open the coupon list: OLD5 is expired and
   BIG30 needs ¥200, so only **WELCOME10** can be picked. Total ¥82.
   The cart also shows what the offers would need ("Add a pastry to get Study Session") and, for a
   member, the Bring a Friend coupon promised at pickup: two drinks are enough.
4. **Place order.** The order page is one aggregated answer from four services: items, options and
   prices from the menu, offers from service-promo, the coupon from the user service, the order itself. Point at the options under
   each line and the 10-minute pay countdown.

   > Say: "One click crossed three services: user status, server-side prices including every option,
   > coupon check, an atomic stock deduction and the coupon use. If any step fails, the earlier ones are
   > undone in reverse order."

5. **Click 中文** in the header: the whole page, the drink names and the options switch at once
   (拿铁 · 大杯 / 热 / 燕麦奶). Switch back to **EN**.

   > Say: "The menu service sends every text in both languages, so switching needs no new request."

6. **Pay ¥82.** Wallet chip 200 → **118**, the **pickup code** appears. Above it: **"You're next ·
   Ready in about 5 min"** (3 items × 90 s), and below the totals **Cancel and refund ¥82**.

Window B:

7. Log in as **barista**. The order is in "To prepare" with the options on the ticket, **without** the
   pickup code: the API does not send it to staff at all.
8. **Start preparing.** Switch to window A: within 4 s the tracker moves to Preparing with the time,
   "The barista is making your order", and the refund button is replaced by "can no longer be cancelled".
   In window A click **Menu**, as if the customer kept browsing.
9. **Mark ready.** Window A, still on the menu, shows a green **"Order #… is ready. Show code …"** toast
   with a chime. In window B type a wrong code (1111): "Wrong pickup code". Type alice's code: handed over.

   > Say: "The customer hears about it on any page. Staff never receive the code, so the hand-over
   > really needs the customer's phone."

10. **Refund** (30 s). Window A: add a **Butter Croissant**, place the order, pay ¥15 (wallet 118 → 103),
    then **Cancel and refund ¥15**: status Refunded, wallet back to **118**. In window B the ticket
    disappears from "To prepare" at the next refresh.

    > Say: "Until the barista starts, the customer can cancel and gets money, coupon and stock back.
    > Refund and 'Start preparing' are both conditional updates on status PAID, so if both happen at
    > the same moment exactly one wins. A unit test races them 20 times.

### 3b. Assistant and support (45 s)

Before recording: start service-assistant too (with `DASHSCOPE_API_KEY` for Qwen, or without it for
basic mode; the header of the chat says which). Nacos shows **8 services** (7 + the gateway).

Window A (alice, after scene 3):

1. Click **Ask Atlas**, then **Suggest a drink**. The answer comes with cards: the Latte she just ordered
   ("You ordered it before") with her usual options, plus popular or new items. Click **Choose** on the
   Latte: the menu opens it with **Large + Oat** already selected. Close the sheet.
2. Type "My latte was cold, can I talk to staff?" The assistant offers **Contact staff**; the form is
   pre-filled with her order. **Send to staff**.

Window B (barista):

3. **Support** in the header has a badge. Open the request (it names alice and the order), reply.
4. Window A: the chat button shows a badge; the Support tab shows the staff reply.

> Say: "The assistant is a fifth service. It reads the menu and the customer's orders over Feign and
> gives the language model only tools: it can show drink cards and offer the support form, nothing
> else. Cards always carry the menu's real price. If the model is down, a Sentinel circuit breaker
> switches to built-in answers, so the chat never breaks."

Optional, in scene 9: with Qwen on, stop the network or set a wrong `base-url` in Nacos
(`service-assistant.yaml`): the chat says it is in basic mode and service-assistant logs
`circuit breaker OPEN, model call skipped`.

### 3c. Atlas Rewards (30 s)

Window A (alice). Best done before scene 3, so the Latte order earns beans: **Rewards** in the header >
**Join for free**: 50 welcome beans, Green member, the catalogue shows how many beans each reward needs.
During scene 3 the cart says "You will earn 82 beans when you pick this up".

After the hand-over in scene 3:

1. The order page says **+82 beans earned with this order**.
2. **Rewards**: 132 beans, the history lists the welcome gift and the order. **Redeem** "¥3 off an order
   of ¥20+" > **Yes, redeem**: 72 beans left, and the coupon **BEANS3** is in the menu's coupon list.

> Say: "Beans are credited when the order is picked up: service-order calls service-user after the
> hand-over. Each order number can be credited once, so a retry never doubles the beans, and if
> service-user is down the pickup still works and a job credits the beans later. A reward simply
> becomes a coupon, so checkout reuses the coupon rules."

Optional, in scene 9: stop **both** service-user instances, hand over an order: the service-order log
says `beans not credited yet`; start service-user again: within a minute `Rewards retry job: credited
1 picked-up order(s)` and the beans appear.

### 3d. Christmas event (40 s)

Window A (alice, already a member from scene 3c). The app is in its Christmas look: garland under the
header, light snow, a **12 Days of Christmas** banner on the menu, and a Seasonal specials category at
the top with four holiday items.

1. Banner > **Today's door**: the calendar shows missed doors, today's door and locked ones. **Open**:
   the door flips and shows its gift (beans, a coupon, or both); the toast confirms it.
2. **Rewards**: the history has "Advent calendar, door N".
3. On a double-beans day the banner says so, and the cart says "Double beans today: you will earn …".
   After paying, the order page says "Double beans". (Pick a day for the recording where this is on: see
   preparation step 2.)
4. Optional, the governance part: stop **service-promo**. Within 30 s the menu has no holiday items, the
   theme is gone, and ordering and paying still work (service-order logs `no event bean boost,
   service-promo unavailable`; service-menu logs `seasonal items hidden until it answers`). Start it
   again: the holiday menu is back (`service-promo reachable again`).

> Say: "Seasonal events are a sixth service. It owns the calendar, the menu asks it which seasons are
> on, and the order service asks it for the bean boost at payment. It is optional: if it is down the
> store simply runs out of season. The dates live in Nacos, so marketing can move Christmas without a
> deployment, and each door's gift is given once per customer, even if the customer clicks twice."

### 3e. Offers and combos (30 s)

Window A (alice, cart empty). Above the menu: four offer cards, each with what it needs, what it gives
and when (Study Session from 12:00).

1. **Little Ones > Add the set**: a Flat White and a Babyccino; the cart says **Little Ones −¥8.00**.
2. **Butter Croissant > Add** from Bakery. Study Session (coffee + pastry, ¥6) could now apply too, but
   the Flat White can be in only one set: the cart keeps the free Babyccino (¥8, more for the customer)
   and hints "Add a coffee to get Study Session (¥6 off)". Add an **Americano**: both sets apply.
3. Point at the coupon list: a coupon's minimum spend now counts the price after the sets.
4. Optional, with scene 3d step 4 (service-promo stopped): the cart says "Offers cannot be checked right
   now, so this order would be at full price", and an order placed then says so in its toast.

> Say: "Offers are configuration in service-promo. The order service sends it the cart at menu prices
> and it searches for the combination of sets that saves the customer most, so nobody has to pick a
> deal. The coupon comes after the offers, and the Bring a Friend coupon is given at pickup, once per
> order, like the beans. If service-promo is down, the order still works at full price and says so."

Optional, in scene 10: in `service-promo.yaml` set `atlas.promo.offers.study.amount-off: 8.00` and
Publish; the next cart shows −¥8.00 (log `Offers changed from Nacos Config`).

### 3f. Coffee spaces (40 s)

Window A (alice). Header **Spaces**: four spaces, alice is in Family & Little Ones and Tea & Matcha.

1. Open **Study Club**: the space's colour, its set (Study Session) and suggested drinks. alice is not a
   member, so the composer says "Join this space to post". Click **Join this space** (welcome toast).
2. **Share a drink** > pick the Americano, write "Finals fuel" and **Post**: the post shows the drink card
   with its price from the menu. On bob's Americano card (Large) click **Order this**: the menu opens the
   Americano with **Large** already chosen.
3. Back in the space, like a post and open its comments; write one.
4. In window B (barista): **Spaces** shows "Needs a look". In window A, open the post menu (⋯) on a
   post and **Report** > Spam: it disappears for alice and appears in the barista's list with the
   reason; the barista clicks **Keep visible** (or Hide, with a note for the author).
5. Governance: in the terminal,
   ```bash
   node scripts/demo.mjs spaces
   ```
   alice posts 5 times in a row: 3 published, 2 refused ("You can post 3 times a minute"), and bob,
   right after, still posts. The service-community log shows `communityPost blocked for user 1 by
   Sentinel hot-parameter rule`. The script deletes its posts again.

> Say: "Spaces are a seventh service. Every post can carry a real drink, checked and priced by the menu
> service, so a post leads straight to an order. The rate limit is a Sentinel hot-parameter rule counted
> per customer: one person flooding a space is stopped, nobody else is slowed down. Likes and reports are
> unique rows, so a double click counts once, and three reports hide a post until staff decide."

Optional, in scene 10: in `service-community.yaml` set `atlas.community.posts-per-minute: 1` and
Publish: the log shows `Sentinel rules reloaded from Nacos Config: communityPost <= 1 per customer per
minute`; the second post in a minute is refused ("You can post once a minute").

### 3g. Flash drop (1 min 30 s): the special feature

The drop normally opens at 15:00. To open it during the recording:

1. In the Nacos tab with `service-flash.yaml`, set `daily-at` to **one minute from now** (Shanghai time,
   for example `"14:32"`) and `claim-seconds: 30`, then **Publish**. The service-flash log shows
   `Flash drops changed from Nacos Config: ...`.
2. Window A (alice), **Menu**: the ⚡ Flash Drop card, Coconut Latte for **¥9.90** with ¥29.00 crossed out,
   counting down ("Starts in 00:48 · 50 cups at 14:32"). The countdown follows the server's clock.
3. In the terminal, start the crowd. It waits for the opening by itself:
   ```bash
   node scripts/demo.mjs flash 300
   ```
4. At zero the card turns live ("Grab it for ¥9.90", cups bar). Click **Grab**: the crowd was faster, so
   alice gets "Too late, every cup is gone" and the card says **"All 50 cups gone in 0.3 s"**. The terminal
   shows the tally: 50 got a cup, the rest too late or turned away by the crowd rule, customer 900000
   tapped 5 times and holds one cup, and the PASS lines (never more cups than there were, nobody twice).
   service-flash logs `SOLD OUT 0.3 s after it opened` and `flashGrab: Sentinel turned away N tap(s) by
   the crowd rule and M by the per-customer rule`.
5. Keep talking for 30 s: the simulated customers never order, so service-flash logs
   `50 unclaimed cup(s) back in the pool (not ordered within 30 s)` and the card is live again.
   Click **Grab**: "You got one!", and the order page opens by itself: **Flash Drop −¥19.10**,
   pay **¥9.90**, "pay within 5 minutes or the cup goes back". Click **Pay**: pickup code.
6. Optional: Sentinel Dashboard > service-flash > Real-time Monitoring shows the passed and blocked
   QPS of `flashGrab` at the moment of the opening.

> Say: "This is our special feature, a flash sale. When the drop opens, hundreds of people tap in the same
> second for 50 cups. Every tap is decided in Redis by one Lua script: does this customer have a cup, is
> one left, take it. Redis runs a script on its own, so it is exactly 50 cups, never two for one person,
> and the database only sees the 50 winners. Sentinel guards it twice: a flow rule for the whole crowd
> and a hot-parameter rule per customer against auto-clickers. It is a separate service, a bulkhead:
> the rush never slows the normal menu or payments. A cup that is not ordered, or an order cancelled or
> not paid in 5 minutes, goes back to the crowd, exactly once."

After the scene, set `daily-at` back to `"15:00"` and `claim-seconds: 120` (or run `backend/nacos/publish.sh`).

### 4. Gateway security (20 s)

```bash
curl -i http://localhost:9000/api/order/my                # 401: no token
curl -i -X POST http://localhost:9000/api/menu/stock/deduct  # 404: internal endpoints have no route (with a token too)
```

> Say: "The gateway is the only door. It checks the JWT, replaces any identity headers the client
> sends, and does not expose internal endpoints at all."

### 5. Load balancing (25 s)

```bash
node scripts/demo.mjs lb
```

service-user's port alternates **8071 / 8072**. The service-order log shows `LB demo: service-order 8091 -> service-user ...`.

### 6. Concurrency (30 s)

```bash
node scripts/demo.mjs race
```

After scene 3 only **1** Latte is left, so 5 simultaneous customers give **1 created, 4 sold out**,
stock 0, three PASS lines; the test orders are cancelled and the cup comes back.

> Say: "Stock is changed by one conditional UPDATE, so the database decides who gets the last cup.
> A unit test proves the same with 20 buyers for 3 cups."

### 7. Cache (20 s)

```bash
node scripts/demo.mjs cache
```

The service-menu log shows **one** `Cache miss: loading drink 1` line for two reads, and the script
shows the Redis key with its 600 s TTL.

> Say: "The menu is cached in Redis for 10 minutes and cleared on every stock change, so customers
> never see stale stock for long."

### 8. Flow control (45 s)

Put the Sentinel Dashboard's real-time monitoring for service-order next to the terminal.

```bash
node scripts/demo.mjs burst 15
```

Several answers are **"busy (Sentinel flow rule)"**. Refresh the dashboard: `placeOrder` shows
passed and **blocked** QPS. The service-order log shows `placeOrder blocked by Sentinel flow rule`.

> Say: "Above 5 orders per second the store answers 'busy' instead of slowing everyone down."

**Wait at least 10 seconds** before the next scene (keep talking over the dashboard): the breaker
counts the last 10 seconds, and the successful burst orders would keep the error ratio too low.

### 9. Circuit breaker and fallback (1 min)

1. Stop **service-menu** (IDE stop button).
2. Run:
   ```bash
   node scripts/demo.mjs breaker
   ```
   #1 to #3: **menu unavailable (fallback)**, then **circuit open (fallback, call skipped)**.
   The service-order log shows `circuit breaker OPEN, call skipped`.
   Optionally place an order in window A: the red toast says the menu service is unavailable.
3. Start service-menu again, wait about 10 s, run `node scripts/demo.mjs breaker 1`: **created**.

> Say: "When the menu service is down, orders fail fast with a clear message. Nothing was deducted,
> no coupon was used, and after 10 seconds the breaker lets a test call through and closes again."

### 10. Live configuration (45 s)

1. `node scripts/demo.mjs store`: shows the current hours and **OPEN now**.
2. Nacos console, `service-order.yaml` > Edit: change `close-hour` so that now is outside the hours
   (for example `close-hour: 9` in the daytime, or `open-hour: 23` late in the evening). **Publish**.
3. The service-order log shows `Refresh keys changed: [atlas.store.close-hour]` and
   `Store hours changed from Nacos Config: ...`.
4. Run `store` again: **CLOSED now**. In window A, **without reloading**, place an order: the server
   answers "The store is closed". Now reload: the badge says Closed and the order button is disabled.
5. Change it back and Publish.
6. Optional: change `atlas.order.prep-seconds-per-item` (90 → 180) and Publish: the log shows
   `Prep time changed from Nacos Config: 90 s -> 180 s per item`, and an open order page doubles its wait estimate.
7. Optional: in `service-promo.yaml` set `enabled: false` and Publish: service-promo logs `Events
   changed from Nacos Config`; within 30 s the holiday items leave the menu and, after a reload, the
   Christmas look is gone. Set it back to `true`.

> Say: "Opening hours, the order rate limit, the prep time and the event calendar live in Nacos and apply without a restart."

### 11. Wrap-up (20 s)

> Say: "We saw the registry, the gateway, load balancing, flow control, circuit breaking with
> fallbacks, caching and live configuration, around a real order flow, across seven services and
> 29 business rules.
> The main limitation is that there is no distributed transaction manager; in production this would be
> Seata or a message queue."

## After recording

```bash
docker exec -i atlas-mysql mysql -uroot -proot atlas_user < sql/mysql/03-atlas-user-seed.sql
docker exec atlas-redis redis-cli flushall
```

Restart service-menu, service-order, service-promo and service-community for a fresh menu, an empty
order list, closed doors and the seed posts. Check the hours in Nacos, and run `backend/nacos/publish.sh` to put `service-promo.yaml` back to the dates
in git if you moved them (and `service-flash.yaml` back to 15:00). The flash drop's cups live in Redis, so
`redis-cli flushall` also resets them.

## If something goes wrong

| Problem | Fix |
|---|---|
| Every order says "The store is closed" | Hours in Nacos (step 2), or service-order was started with `--atlas.store.*` arguments |
| Menu shows old stock after a restart | `docker exec atlas-redis redis-cli flushall` |
| `lb` shows one port only | The second service-user is not running, or it started less than 5 s ago |
| Breaker never says "circuit open" | Successful orders in the last 10 s: wait 10 s and run it again |
| No Christmas look, no holiday items | Today is outside the event dates: move `start` in `service-promo.yaml` (preparation step 2), or service-promo is not running |
| No Study Session discount | It runs from 12:00; before noon its card says "Not available now". Set `from-hour` in `service-promo.yaml` (Nacos) for a morning recording |
| The cart says offers cannot be checked | service-promo is not running, or not registered yet (wait a few seconds after starting it) |
| No flash card on the menu | service-flash is not running or not registered yet; or `enabled: false` in `service-flash.yaml` |
| The flash card says the drop has ended | Its 30 minutes are over: set `daily-at` a minute ahead again (a new time is a fresh run with all its cups) |
| `demo.mjs flash` gets 401 | The script signs tokens with `JWT_SECRET`; run it with the same value as the gateway (or neither set) |
| "This door cannot be opened today" | Each door opens only on its own day in Shanghai time; check today's door number on the banner |
| service-order is missing in the Sentinel Dashboard, or shows no metrics | Restart service-order with `SENTINEL_CLIENT_IP=192.168.65.254` (README troubleshooting) |
