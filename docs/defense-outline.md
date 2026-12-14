# Defense outline

Twelve slides for about 10 minutes, then questions. One idea per slide; diagrams come from the README
(Mermaid renders on GitHub, or redraw them). Numbers below were measured on this project; re-check
any you change.

## Slides

### 1. Title

Atlas Coffee (阿特拉斯咖啡): mobile coffee ordering on Spring Cloud Alibaba. Name, course, date.

### 2. Problem and scope

- Luckin-style ordering: browse a 48-item menu (with drinks for little ones), customise drinks (size, temperature, sweetness, milk,
  espresso, flavour, topping), order with a coupon, pay from a wallet, follow the queue, cancel for a refund until the
  barista starts, pick up with a code. English and 简体中文.
- Two roles: customer and barista (who also answers support requests).
- An in-app assistant (Qwen, with a rule-based fallback) for suggestions, order questions and support.
- Atlas Rewards: a free membership; beans earned at pickup, Green and Gold levels, beans exchanged for coupons.
- Seasonal events: at Christmas a festive theme, four holiday items, an advent calendar (a gift behind
  each day's door) and double-beans days, all switched by dates in Nacos.
- Offers and combos: Study Session, Family Table, Little Ones (a free Babyccino), Bring a Friend (a coupon
  for the next visit); applied automatically in the combination that saves the customer most.
- Coffee spaces: Study Club, Family & Little Ones, Latte Art, Tea & Matcha. Each has its set, suggested
  drinks and a members' feed where a post can carry a real drink card ("Order this" opens the same drink
  with the same options). Reports, staff moderation, a per-customer posting limit.
- **Special feature: flash drops (限时秒杀).** Every day at 15:00, 50 Coconut Lattes for ¥9.9, one per
  customer. Hundreds of taps in the same second, exactly 50 winners: decided in Redis by a Lua script,
  guarded by two Sentinel rules, in a service of its own.
- The brief asked for more than CRUD: one request crosses services, checks rules, changes state and
  returns an aggregated object. Here that is `POST /order/place`.
- By the numbers: 8 services + gateway + Vue front end, 36 business rules, 19 acceptance tests,
  9 governance capabilities, 134 unit tests, about 15,000 lines of Java (tests included) and 6,500 of Vue,
  JavaScript and CSS.

### 3. Architecture and service split

- Diagram: front end → gateway → user / menu / order / assistant / promo / community / flash; Nacos, Sentinel, Redis, MySQL, H2, Qwen.
- Split by business capability and data ownership:
  - service-user owns accounts, wallets, coupons and Atlas Rewards (members, beans): beans and the
    coupons they turn into live in one database, so a redemption is one local transaction.
  - service-menu owns drinks, prices and stock.
  - service-order orchestrates and owns orders.
  - service-assistant owns support requests and the chat; it reads the others only through
    shared contracts (menu catalog, order history, popular items, hours) over Feign.
  - service-promo owns the event calendar, the opened advent doors and the offers. Others ask it three
    small questions (which seasons are on, today's bean boost, what this cart's offers are) and work
    without it.
  - service-community owns the spaces' posts, comments, likes and reports. It asks service-user whether
    the author may post and service-menu what a shared drink costs; nobody depends on it, so a busy feed
    can never slow ordering down.
  - service-flash owns the flash drops: when they run and who holds which cup, in Redis. service-order
    asks it to turn a won cup into an order and to take the cup back; it calls nobody, so the rush
    of a drop stays inside it (bulkhead).
- Rules: no code dependencies between services, each owns its tables, only DTOs cross boundaries,
  calls by service name.

### 4. The core flow: placing an order

- Sequence diagram from the README.
- Rule checks along the way: store open, user not frozen, every option offered for its drink,
  server-side prices (base + option surcharges), offers on those prices, coupon after the offers,
  atomic stock.
- The answer aggregates four services: order + items, offers applied, user summary, coupon summary.
- On failure after the stock deduction: undo in reverse order (coupon, then stock).

### 5. Business rules and the order lifecycle

- BR table, condensed to the six that matter most: BR-02, BR-04, BR-05, BR-07, BR-11, BR-12.
- State diagram: CREATED → PAID → PREPARING → READY → PICKED_UP; CREATED → CANCELLED;
  PAID → REFUNDED (customer cancels before the barista starts).
- Every transition is one conditional update (`WHERE status = 'PAID'`): a double click, a second
  barista, the timeout job, or a refund racing "Start preparing" can never apply two transitions.
- After payment: queue position and wait estimate, a ready alert on any page, step times on the tracker.
- After pickup (BR-13 to BR-16): beans credited once per order, 1 per ¥1 paid, Gold +20 %; a reward is a
  coupon, so checkout reuses BR-05 unchanged.
- Offers (BR-20 to BR-23): priced by service-promo from the menu's prices, each item in one set, the best
  combination wins; offers before the coupon; full price if they cannot be checked; gift coupons at
  pickup, once per order.

### 6. Consistency and concurrency

- Stock, wallet and coupon changes are one conditional SQL UPDATE, never read-modify-write.
- Evidence:
  - `StockConcurrencyTest`: 20 parallel buyers for 3 cups → exactly 3 succeed, stock 0. An order whose
    second item is sold out deducts nothing (one transaction).
  - The same test against a read-modify-write version: all 20 "succeed" for 3 cups (oversold). Show both results side by side.
  - End-to-end: 5 simultaneous orders on 3 cups → 3 created, 2 sold out.
- Compensation is idempotent (BR-12): 5 parallel cancels of one order restore stock once.
  A payment that loses a race with the timeout is refunded.
- `OrderLifecycleTest`: refund vs. "Start preparing", 20 rounds of 4 simultaneous calls → exactly one
  wins each time, and money comes back only when the refund won.
- Rewards: a unique `(kind, ref_no)` ledger key makes every bean change happen once. `RewardsServiceTest`:
  10 parallel credits of one order → credited once; 6 parallel redeems with beans for 2 → exactly 2 coupons.
- Advent doors: service-user gives each door's gift once per customer (`advent:<event>:<day>:<user>`),
  then service-promo records the door. A lost answer is repaired by opening the door again, which
  replays the same gift: 6 parallel clicks → one gift.
- Retry instead of blocking: pickup never waits for service-user; `RewardsRetryJob` credits missed
  pickups later, safe because the credit is idempotent (eventual consistency, shown live by stopping
  service-user).
- Honest limit: no distributed transaction manager (see slide 12).

### 7. Gateway and security

- Single entry point on 9000; only public routes exist, internal endpoints are 404 from outside.
- JWT checked at the gateway; it removes any `X-User-*` headers the client sent, then adds its own,
  so nobody can impersonate another user.
- BCrypt passwords; JWT key from the `JWT_SECRET` environment variable, never in git.
- CORS limited to the front end's origin; preflight passes before the auth check.

### 8. Registry, configuration, load balancing, caching

- Nacos registry: services find each other by name.
- Nacos Config: opening hours, the order rate limit, the prep time per item, the event calendar,
  the offers (amounts, hours, on/off), the spaces' posting limits and the flash drops (time, cups, tap limits) change live. Demo: closing the store takes effect in about a second, with a log line, no restart;
  moving the Christmas dates switches the theme, the holiday menu and the doors.
- LoadBalancer: two service-user instances, calls alternate between 8071 and 8072.
- Caching: the menu in Redis (TTL 10 min), cleared on every stock change. Evidence: one "Cache miss" log
  line for two reads, the Redis key with its TTL. Trade-off: clearing the whole cache on each order is
  simple and correct, but busy hours mean more misses.

### 9. Flow control and circuit breaking

- Flow rule on `placeOrder` (5 QPS): 10 parallel orders at QPS 2 → 3 passed, 7 "The store is busy".
- Circuit breaker on the menu-price and user-lookup Feign calls: error ratio above 50 % of at least 3 calls in 10 s → open for 10 s.
  Demo: service-menu stopped → 3 failures, then "circuit open" without calling it; recovers after restart.
- Fallback factories turn every failure into a clear 503 message.
- Never on compensation calls: a restore must always be attempted.
- The assistant: a flow rule on chat messages (the model costs money per call) and a circuit breaker
  on the model call. Fallback = the rule-based assistant, so the chat answers even with the model down.
- Hot-parameter flow control in the spaces: `communityPost` 3 a minute and `communityComment` 6 a minute,
  counted **per user id**. Demo: `node scripts/demo.mjs spaces`: alice's 4th and 5th posts are refused
  (1021), bob right after still posts. A plain QPS rule could only throttle everybody at once.
- Sentinel Dashboard shows passed and blocked QPS.
- Graceful degradation without Sentinel: service-promo is optional. If it is down, service-menu hides
  the holiday items (fails closed), service-order pays without the boost, the front end drops the theme.

### 10. Special feature: the flash drop

- The problem: 50 cups, a few hundred taps in the same second. Read-then-write anywhere = oversold.
- One **Lua script** per tap in Redis: has this customer a cup? one left? take it, note the customer.
  Redis runs scripts one at a time, so this is atomic without locks; under a millisecond per tap; the
  database sees only the winners (the order).
- **Two Sentinel rules on one resource** `flashGrab`: a flow rule (200/s, the whole crowd) protects Redis;
  a hot-parameter rule (2/s per user id) stops auto-clickers without slowing others.
- **Bulkhead:** its own service; if it is down the card disappears and ordering, menu and payment carry on.
  Redis down → grabbing pauses (fail closed).
- **A cup comes back exactly once**: not ordered in 2 min, order cancelled, refunded or unpaid after
  5 min. The script only returns a cup still marked for that order; if service-flash is unreachable,
  `FlashReleaseJob` retries.
- Evidence: `FlashRedisTest` 200 parallel taps for 50 cups → exactly 50; one customer's 10 parallel taps
  → 1 cup. Live: `node scripts/demo.mjs flash 300` → 50 winners, sold out in a fraction of a second,
  Sentinel counts in the log. Opening time moved live in Nacos.

### 11. Front end

- Screenshots: menu with category rail and cart, the options sheet with its live price, order detail
  with pickup code, barista queue, the same page in Chinese.
- English and 简体中文 with vue-i18n; menu texts come from the server in both languages.
- Drink pictures are drawn as SVG from a key in the menu data (no image files); hot and iced cups differ.
- Seasonal theme from one attribute on `<html>` set from the running event: garland, CSS snowfall (off
  with reduced motion), banner, advent calendar page with door states.
- Offer cards above the menu ("Add the set"), and a cart priced by the server as it changes: applied
  sets, "Add a pastry to get Study Session" hints, the gift promised at pickup.
- Coffee spaces: a colour per space, the set and suggestions beside the feed, a composer with a drink
  picker (recent orders and the space's drinks), likes, comments, report menu, staff "Needs a look" list;
  new posts offered at the top instead of jumping the feed.
- Talks only to the gateway; 401 → back to login, 429 → "store is busy" warning, 503 → clear error.
- Polling: the customer sees the barista's progress without reloading, and a toast, chime, browser
  notification and blinking tab title when the order is ready.

### 12. Results, limitations, next steps

- Acceptance tests: AC-1 to AC-18 verified; AC-19 (clean machine + README) by the README walkthrough.
- Limitations:
  - No distributed transactions.
  - In-memory H2 for menu, orders, support requests, advent doors and the spaces' posts, so single instances.
  - Sentinel rules edited in the dashboard are not persisted.
  - Polling instead of push; a one-barista wait estimate.
- Next steps:
  - Seata or MQ with an outbox.
  - MySQL for every service.
  - `sentinel-datasource-nacos` for persistent rules.
  - Word filters, appeals and an audit log for moderation; push instead of polling for new posts.
  - An admin page for offers and events instead of YAML in Nacos.

## Questions to expect

**Why is the event calendar its own service?**
It changes for a different reason and on a different schedule than menu or orders (marketing moves
dates, adds events). Menu and orders only ask it two small questions, and each has a safe answer
without it (out of season, no boost), so it can be down or redeployed without touching ordering.

**What happens when service-promo is down?**
The store is out of season: service-menu hides and refuses the holiday items (it fails closed, so
nothing seasonal is sold outside its dates), payment goes through with the normal bean rate, and the
front end shows the regular look. Within 30 s of a restart everything is back. Shown live in the demo.

**Why is the double-beans boost decided at payment and not at pickup?**
Payment is when the customer commits, and the cart promised double beans. Deciding at pickup would
make the same order earn differently depending on how fast the barista was. The boost is stored on the
order, so it is a snapshot, like prices.

**Can a customer open tomorrow's door by changing their phone's clock?**
No. The server decides which door is today, from its own clock in the store's time zone; the page only
shows what the server says. A request for another door gets 1018.

**How does the system choose between two offers that want the same item?**
It does not use a priority list. service-promo tries the combinations of sets (each item in at most one
set, bounded to 20 000 steps) and keeps the one that saves the customer most. A Latte, a Babyccino and a
croissant get the free Babyccino (¥8) rather than the Study Session (¥6), and the cart suggests adding a
coffee to get both. With 4 offers and at most 20 items the search is instant; a chain with hundreds of
offers would need an optimiser or stricter rules.

**Why are offers applied before the coupon?**
So one order cannot use a set to reach a coupon's minimum and then not pay that amount. The coupon's
minimum spend counts what is left after the sets (BR-21), which is what most chains do. Tested in
`OrderLifecycleTest` (41 − 6 = 35 is checked against the coupon, not 41).

**What if service-promo answers slowly or not at all during checkout?**
The Feign call has a fallback: the order is priced at full price, marked `offersUnavailable`, and the
customer is told before paying (they can cancel). Ordering never depends on marketing being up.

**Why credit beans at pickup and not at payment?**
Only completed orders earn, so a refund or cancellation never has to take beans back (no negative
balances, no clawback rule). The cost is a short delay, and the credit is eventually consistent: if
service-user is down at the counter, the retry job credits the order once it is back.

**Why is a reward a coupon instead of a free item?**
service-order already validates coupons (BR-05), so rewards needed no new pricing code and no new
cross-service call at checkout. The trade-off: "free drink" means a discount up to a cap, not a
specific item.

**Why these service boundaries? Why are coupons in service-user?**
Coupons belong to the customer's account, like the wallet, and are checked together with the user.
Keeping them in one service avoids an extra network hop and a second database. A marketing service
could take them over if promotions grew.

**What happens if service-order crashes right after deducting stock?**
The deduction stays and nothing undoes it: the compensation lives in the crashed request. This is the
known limitation. Fixes: Seata (AT or TCC), a reliable message with an outbox, or a reconciliation job
that compares stock movements with orders.

**How do you prevent overselling? Why not a Redis lock?**
The deduction is one statement, `UPDATE ... SET stock = stock - n WHERE id = ? AND stock >= n`. The
database row lock makes it atomic, and 0 updated rows means sold out. A distributed lock is only needed
when a critical section has several steps; here there is one. The unit test shows 20 buyers for 3 cups
sell exactly 3, and the read-modify-write version oversells.

**Can someone skip the gateway and call a service directly?**
In this local setup the service ports are reachable, and the services trust the `X-User-*` headers. In
production the services would sit on a private network reachable only from the gateway (or use mTLS or a
signed internal token). The gateway already strips client-sent identity headers.

**Why rate-limit `placeOrder` and not the gateway?**
Placing an order is the expensive path (three to five remote calls and several writes); reads are cheap and cached. The
gateway could also limit per route or per user with Sentinel's gateway adapter.

**Why these breaker thresholds, and why not on every call?**
Three calls and 10 seconds make the effect visible in a demo; production values come from traffic and
latency targets. The breaker covers the calls an order needs first (prices, user lookup). Compensation
calls (restore stock, restore coupon, refund) are never broken, because skipping them would lose data.

**What if Nacos goes down?**
Clients keep their last instance list, so running services keep calling each other. New instances cannot
register and config changes stop. Production runs a Nacos cluster.

**Why clear the whole menu cache on each order?**
The drink list contains stock, so any deduction changes it. Clearing everything is simple and correct.
At scale, stock would move out of the cached menu, or be updated in place.

**How do you log a user out or revoke a JWT?**
The front end drops the token. The token itself stays valid until it expires (24 h), because JWTs are
stateless. Production: short-lived access tokens with refresh tokens, or a denylist in Redis.

**Is the timeout job safe against a payment at the same moment?**
Yes. Both use a conditional update from CREATED. If payment wins, the cancel updates 0 rows and restores
nothing. If the cancel wins, the payment is rejected, and if the wallet was already charged it is refunded.

**Could service-order run as two instances?**
Not with its private H2: each instance would see different orders. With a shared MySQL it could. The
timeout job would then run on both, which stays correct thanks to the conditional update, but a job lock
(ShedLock, XXL-JOB) would avoid duplicate work.

**Why OpenFeign instead of RestTemplate or WebClient?**
Declarative clients that read like the provider's controller, with built-in LoadBalancer integration and
Sentinel fallbacks. The order flow is sequential, so blocking calls are fine.

**Can a customer pay less by sending their own price or a cheaper option?**
No. The request carries only item ids, quantities and option codes. service-menu looks up the base price
and every surcharge itself, fills in defaults for missing options, and rejects an option the item does not
offer (1010) instead of ignoring it. The browser's total is only a preview.

**Why send both languages instead of using `Accept-Language`?**
The language switch is instant without a new request, and Redis keeps one copy of the menu instead of one
per language. The response is a little larger; with many languages, per-language caching would win.

**Why is stock counted per item and not per option?**
A cafe runs out of a product (croissants, a cold-brew batch), not of "Large". The deduction sums all lines
of the same item and updates each item once, in id order, so concurrent orders lock rows in the same order.
Ingredient stock (oat milk, syrups) would be a separate table.

**What if the language model makes something up?**
It never talks to a database. It asks for facts through read-only tools, and the only things it can
"do" are show drink cards and offer the support form. Cards are built from service-menu's data, so an
item that does not exist or is sold out gets no card, and the price shown is the menu's. A unit test
feeds a fake model that invents an item and a wrong price and checks neither reaches the customer.

**Why can't the assistant place or refund orders?**
Those move money and stock and need the customer's explicit action. The assistant explains how and
links to the right page; the order service's rules stay the single gate.

**What leaves the system when Qwen is on?**
The message, the menu and the customer's recent orders (items, status, time; no pickup codes, no
names, no payment data), sent to Alibaba Cloud. Without a key nothing leaves: rules answer.

**Why not Spring AI?**
It needs a newer Spring Boot than the course's 3.0.2. The OpenAI-compatible chat API is a single HTTP
call, so the JDK HTTP client is enough, and any compatible provider works by changing two settings.

**Can the barista cheat the pickup code?**
No. Staff answers (queue, order detail, every barista action) never contain it: the code goes only to
the customer who owns the order, so the hand-over really needs the customer's screen. A unit test
checks every staff answer.

**What if the customer cancels just as the barista starts the drink?**
Both are conditional updates on status PAID. The database applies one; the other changes 0 rows and
gets an error (1011 "too late to refund" or 1012 "the customer cancelled"). Money, coupon and stock come
back only if the refund won, and only once. `OrderLifecycleTest` races them 20 times.

**Why polling and not WebSocket or SSE?**
Polling every 4 s while an order is at the bar is simple, works through the gateway and any proxy, and
is enough for a cafe. Push (SSE through the gateway) would cut requests and delay; it is a next step.

**Why Redis and a Lua script for the flash drop, when stock already uses a conditional SQL UPDATE?**
Both are one atomic check-and-change; the difference is the load. Hundreds of taps in one second on
one row turn into a queue of row locks that also slows every normal order of that drink. Redis does it
in memory, one script at a time, in well under a millisecond, and "one cup per customer" (a second
structure) is in the same atomic step. Only the 50 winners ever reach the order database.

**Why no message queue, the usual answer for a flash sale?**
A queue helps when thousands of winners must be turned into orders without overloading the database.
Here Redis has already reduced the crowd to 50 winners, and each places one ordinary order. With far
more cups the next step is: win in Redis, put the order on a queue, let the customer pay when it is
created.

**What if Redis goes down in the middle of a drop?**
Taps are refused with "paused" instead of guessing (fail closed). Cups already won and orders already
placed are safe. Honest limit: the Redis in docker-compose has no append-only file, so a crash can lose
the last seconds of claims; production would use AOF and a replicated Redis.

**How is it fair, and what stops bots?**
The server's clock opens the drop: a tap before the opening gets 1022 even from a phone whose clock is
ahead, and every countdown runs on the server's time. First come, first served in Redis. One cup per
account, a login is required, and the per-customer rule allows 2 taps a second. A real chain would add
risk control (captcha, device checks), which is outside this project.

**Why is the community its own service?**
It has its own data (posts, comments, likes, reports), its own load pattern (many reads, bursts of
writes) and its own failure mode. Ordering never calls it, so a slow or broken feed cannot affect a
purchase. It only borrows facts: whether an account may post (service-user) and what a drink costs
(service-menu).

**Why a hot-parameter rule and not the flow rule you already use?**
A flow rule counts all requests to a resource: at 3 posts a second it would refuse an honest customer
because someone else is busy. The hot-parameter rule counts per value of a parameter, here the user id,
so the limit is per person. It lives in configuration and reloads from Nacos like the other rules.

**How do you stop a like being counted twice?**
A like is a row with a unique key (post, user). A second click, or ten parallel ones, hit the key and
change nothing; the number shown is counted from the rows, never stored. Reports and memberships work the
same way. The unit test fires 10 parallel likes from one customer and expects 1.

**What if someone reports posts to silence a person?**
One report only hides the post from the reporter. It takes 3 different customers to hide it for
everyone, and only until staff look at it; a post staff kept is not hidden by reports again.

**Why does posting stop when service-user is down, but reading does not?**
Reading needs nothing from it (author names are copied onto posts when they are written). Posting needs
to know the account is not frozen; without an answer the safe choice is to wait, like the seasonal menu
that fails closed.

