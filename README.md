# Atlas Coffee (阿特拉斯咖啡)

A mobile coffee-ordering system in the style of Luckin Coffee, built as microservices on
**Spring Cloud Alibaba**. Customers browse a 25-item menu, customise their drinks (size, temperature,
sweetness, milk, espresso), order with a coupon, pay from a wallet and get a pickup code, see their place in the queue and get an
alert when the drink is ready; until the barista starts, they can cancel for a full refund. Baristas work
through a live queue and hand drinks over against the customer's code. The front end is in English and
简体中文.

Built as the capstone project for the course *Architecture-Based Software Development*. The goal is
not CRUD: one order crosses three services, passes twelve business rules, changes state in each of them
and comes back as one aggregated object, under service governance (registry, config center, load
balancing, gateway, flow control, circuit breaking, caching) that can be seen working.

## Contents

- [Architecture](#architecture)
- [Service governance](#service-governance)
- [Tech stack](#tech-stack)
- [Getting started](#getting-started)
- [Seed data](#seed-data)
- [Menu, options and languages](#menu-options-and-languages)
- [API](#api)
- [Business rules and order lifecycle](#business-rules-and-order-lifecycle)
- [Testing](#testing)
- [Demo](#demo)
- [Design decisions and known limitations](#design-decisions-and-known-limitations)
- [Troubleshooting](#troubleshooting)
- [Project structure](#project-structure)

## Architecture

```mermaid
flowchart TB
    web["atlas-web<br/>Vue 3 · :5173"] -->|"REST + JWT"| gw["api-gateway :9000<br/>routing · JWT check · CORS"]
    gw -->|lb://service-user| user["service-user<br/>:8071 (+ :8072)"]
    gw -->|lb://service-menu| menu["service-menu<br/>:8081"]
    gw -->|lb://service-order| order["service-order<br/>:8091 · Sentinel"]
    order -->|"OpenFeign + LoadBalancer"| user
    order -->|"OpenFeign + LoadBalancer"| menu
    user --> mysql[("MySQL 8<br/>users · wallets · coupons")]
    menu --> h2m[("H2<br/>menu · options · stock")]
    menu --> redis[("Redis 7<br/>menu cache")]
    order --> h2o[("H2<br/>orders")]
```

All services register in **Nacos** (registry). service-order also reads live settings from Nacos
Config and reports to the **Sentinel Dashboard**. `atlas-common` is a shared library (result envelope,
error codes, JWT, cross-service DTOs), not a service.

| Module | Role | Port | Owns |
|---|---|---|---|
| `api-gateway` | Single entry point | 9000 | Routing, JWT check, identity headers, CORS |
| `service-user` | Provider | 8071, 8072 | Login (JWT), users, wallet, coupons |
| `service-menu` | Provider | 8081 | Menu, options, prices, stock, Redis cache |
| `service-order` | Orchestrator | 8091 | Order flow, pricing, payment, pickup code, lifecycle, timeout job |
| `atlas-common` | Library | | `Result`, `ResultCode`, `BizException`, `JwtUtil`, DTOs |
| `atlas-web` | Front end | 5173 | Customer pages and the barista queue |

Design rules the code follows:

1. Services never depend on each other's code; they talk over HTTP by **service name** only (no host:port in Java).
2. Each service owns its tables; nobody reads another service's database.
3. Only DTOs from `atlas-common` cross a service boundary; entities stay inside their service.
4. Stock, wallet and coupon changes are **one conditional SQL UPDATE** (`... WHERE stock >= n`), never read-modify-write.

### Placing an order

```mermaid
sequenceDiagram
    participant C as Customer
    participant G as api-gateway
    participant O as service-order
    participant U as service-user
    participant M as service-menu
    C->>G: POST /api/order/place + JWT
    G->>O: /order/place + X-User-Id, X-User-Role
    O->>O: Sentinel flow rule · store open? (BR-01) · item limits (BR-03)
    O->>U: GET /user/{id}: exists and not frozen (BR-07)
    O->>M: POST /menu/prices: on sale, options offered, server price (BR-02, BR-04)
    opt coupon
        O->>U: POST /coupon/validate (BR-05)
    end
    O->>M: POST /menu/stock/deduct: atomic per item, all or nothing (BR-02)
    opt coupon
        O->>U: POST /coupon/use
    end
    O->>O: save order + items as CREATED (local transaction)
    O-->>C: order + items + user summary + coupon summary
    Note over O,M: A failure after the deduction undoes in reverse order: coupon, then stock
```

## Service governance

| Capability | How | Where to see it |
|---|---|---|
| Registry and discovery | Nacos; every service registers under its module name | Nacos console > Service list: 4 services, service-user with 2 instances |
| Config center, live refresh | Nacos Config `service-order.yaml`: opening hours, the order QPS limit and the prep time per item | Edit and publish in the console: service-order logs `Store hours changed from Nacos Config`, `Sentinel rules reloaded`, `Prep time changed from Nacos Config`; the customer's wait estimate follows; no restart |
| Load balancing | Spring Cloud LoadBalancer (round robin) behind OpenFeign and the gateway's `lb://` routes | `GET /api/order/lb/port`: the service-user port alternates 8071 / 8072 |
| API gateway | Spring Cloud Gateway: public routes only, JWT check, strips client-sent identity headers, CORS | No token: HTTP 401; internal endpoints such as `/api/menu/stock/deduct`: 404 |
| Flow control | Sentinel flow rule on `placeOrder` (5 QPS by default) | A burst of orders: "The store is busy" (code 429); dashboard shows blocked QPS |
| Circuit breaking and fallback | Sentinel degrade rules on the menu-price and user-lookup Feign calls (error ratio > 50 % of at least 3 calls in 10 s, open 10 s); Feign fallback factories | Stop service-menu: 3 × "unavailable", then "(circuit open)" without calling it; recovers after restart |
| Caching | Spring Cache on Redis for the menu (`menu::drinks`, `menu::<id>`, TTL 10 min), cleared on every stock change; a cache read error counts as a miss, so the menu works without Redis | First read logs `Cache miss: loading drink 1`, the next one does not; `redis-cli ttl menu::1` |
| Compensation | Reverse-order undo of stock and coupon, guarded by a conditional status update so nothing is restored twice | Cancel the same order 5 times in parallel: stock restored once |

`scripts/demo.mjs` triggers each of these from the command line (see [Testing](#testing)).

## Tech stack

| Area | Technology | Version |
|---|---|---|
| Language / build | Java, Maven multi-module | 17, 3.9 |
| Framework | Spring Boot / Spring Cloud / Spring Cloud Alibaba | 3.0.2 / 2022.0.0 / 2022.0.0.0 |
| Registry and config | Nacos (Docker, standalone) | 2.3.2 |
| Remote calls | OpenFeign + Spring Cloud LoadBalancer | from Spring Cloud 2022.0.0 |
| Flow control, circuit breaking | Sentinel + Sentinel Dashboard | 1.8.6 |
| Gateway | Spring Cloud Gateway (reactive) | from Spring Cloud 2022.0.0 |
| Persistence | MyBatis-Plus (`mybatis-plus-spring-boot3-starter`) | 3.5.5 |
| Databases | MySQL (service-user), H2 in MySQL mode (menu, order) | 8.0, 2.1 |
| Cache | Redis + Spring Cache | 7 |
| Auth | JWT (jjwt), BCrypt passwords | 0.12.6 |
| Front end | Vue, Vue Router, vue-i18n, Axios, Vite | 3.5, 4.6, 11, 1.x, 7 |

The Spring versions are fixed by the course.

## Getting started

**Prerequisites:** JDK 17 (`java -version` must say 17 or newer), Maven 3.9, Docker Desktop, Node.js
20.19+ or 22.12+. There is no Maven wrapper; use `mvn` or the IDE's Maven.

**1. Infrastructure** (MySQL on 3307, Redis 6379, Nacos 8848, Sentinel Dashboard 8858):

```bash
docker compose up -d
docker compose ps        # wait until mysql, redis and nacos are "healthy" (Nacos takes about a minute)
nacos/publish.sh         # once: publishes nacos/service-order.yaml to Nacos Config
```

The MySQL schema and seed data in `db/init` are loaded when the volume is first created.
`docker compose down -v` wipes all volumes (MySQL and Nacos) and starts over; publish the Nacos config again afterwards.

**2. Build** (runs the unit tests too; they need no infrastructure):

```bash
mvn clean install
```

**3. Start the services**, each in its own terminal, in this order (or run each `*Application` class from the IDE):

```bash
java -jar service-user/target/service-user-1.0-SNAPSHOT.jar
java -jar service-menu/target/service-menu-1.0-SNAPSHOT.jar
java -jar service-order/target/service-order-1.0-SNAPSHOT.jar
java -jar api-gateway/target/api-gateway-1.0-SNAPSHOT.jar
```

Optional second service-user instance for the load-balancing demo:

```bash
java -jar service-user/target/service-user-1.0-SNAPSHOT.jar --server.port=8072
```

**4. Front end:**

```bash
cd atlas-web
npm install
npm run dev              # http://localhost:5173 (must be exactly this origin: the gateway's CORS allows only it)
```

Log in with one of the [seed accounts](#seed-data), for example `alice` / `123456`.

**Opening hours.** The store takes orders from 08:00 to 22:00, Asia/Shanghai time (BR-01). Outside
those hours every order is rejected with "The store is closed". To try it at any time, set
`open-hour: 0` and `close-hour: 24` in `service-order.yaml` in the Nacos console
(Configuration Management > Configurations > Edit > Publish); it applies without a restart.

**JWT secret.** service-user and api-gateway read the signing key from the `JWT_SECRET` environment
variable and must use the same value (at least 32 bytes). Without it they fall back to a
development-only key, so the project runs out of the box; set a real secret anywhere else.

**Ports**

| Port | What |
|---|---|
| 5173 | Front end (Vite dev server) |
| 9000 | API gateway: the only port the front end uses |
| 8071, 8072 | service-user (two instances) |
| 8081 | service-menu |
| 8091 | service-order |
| 3307 | MySQL (root / root, database `atlas_user`) |
| 6379 | Redis |
| 8848 (+ 9848, 9849 gRPC) | Nacos, console http://localhost:8848/nacos (auth disabled) |
| 8858 | Sentinel Dashboard, http://localhost:8858, login `sentinel` / `sentinel` |

## Seed data

All passwords are `123456`.

| User | Id | Role | Wallet | Note |
|---|---|---|---|---|
| `alice` | 1 | CUSTOMER | ¥200.00 | Has the coupons below |
| `bob` | 2 | CUSTOMER | ¥100.00 | |
| `charlie` | 3 | CUSTOMER | ¥50.00 | **Frozen**: can log in, cannot order (BR-07) |
| `barista` | 4 | BARISTA | | Barista queue |

| Coupon (alice) | Id | Discount | Minimum spend | State |
|---|---|---|---|---|
| `WELCOME10` | 1 | ¥10 | ¥30 | Valid for 30 days |
| `OLD5` | 2 | ¥5 | ¥20 | Expired |
| `BIG30` | 3 | ¥30 | ¥200 | Valid, high minimum |

The menu has 25 items in six categories (Signatures, Classic coffee, Fruity coffee, Tea & matcha,
Non-coffee, Bakery); all of them are in `service-menu/src/main/resources/data.sql`. The ones the
demos and tests rely on:

| Item | Id | Base price | Stock | Note |
|---|---|---|---|---|
| Latte 拿铁 | 1 | ¥28 | **3** | Concurrency test target |
| Americano 美式 | 3 | ¥22 | 60 | Used by `burst` and `breaker` |
| Cappuccino 卡布奇诺 | 4 | ¥26 | 40 | Hot only: an iced one is rejected (1010) |
| Cold Brew 冷萃 | 6 | ¥25 | **0** | Sold out |
| Caramel Macchiato 焦糖玛奇朵 | 8 | ¥29 | 30 | **Off sale** |
| Butter Croissant 黄油可颂 | 22 | ¥15 | 20 | Bakery: no options |

Menu and orders live in in-memory H2 databases: restarting service-menu or service-order resets them.

## Menu, options and languages

Each drink offers some of five option groups, some of their values, and a default for each:

| Group | Values (surcharge) |
|---|---|
| Size 杯型 | Medium 中杯, Large 大杯 +¥4 |
| Temperature 温度 | Iced 冰, Less ice 少冰, Hot 热 |
| Sweetness 糖度 | No added sugar 不另外加糖, Less sweet 少甜, Standard sweet 标准甜 |
| Milk 奶基 | Whole milk 全脂牛奶, Oat milk 燕麦奶 +¥3, Coconut milk 椰奶 +¥3 |
| Espresso 浓缩 | Regular espresso 标准浓缩, Extra shot 加浓 +¥5 |

For example Cappuccino is hot only, the fruity coffees are iced only, Flat White has one size, and
bakery items have no options. service-menu prices every line: unit price = base price + surcharges of
the chosen options, with defaults for anything not chosen. A Large Latte with oat milk and an extra shot
is 28 + 4 + 3 + 5 = ¥40. An option the item does not offer is rejected (1010), never ignored. Stock is
per item, whatever the options: a Large and a Medium Latte take two of the same 3 cups.

**Languages.** The front end is in English and Simplified Chinese: switch in the header or on the login
page; the choice is remembered, and a first visit follows the browser's language. The menu API returns
every customer-facing text in both languages (`{"en": "Latte", "zh": "拿铁"}`), so switching needs no new
request and Redis keeps one copy of the menu. Server error messages are English; the Chinese interface
shows a translation per business code. Order lines store a snapshot of both names and the chosen options
with their prices, so an old order still reads correctly after the menu changes.

## API

Everything goes through the gateway at `http://localhost:9000/api`. Only login is public; every other
call needs `Authorization: Bearer <token>`. The gateway turns the token into `X-User-Id` /
`X-User-Role` headers (removing any the client sent), so identity never comes from the request body.

| Method | Path | Who | What |
|---|---|---|---|
| POST | `/user/login` | public | `{username, password}` → `{token, user}` |
| GET | `/user/me` | any | Current user and wallet balance |
| GET | `/coupon/my` | any | Current user's coupons |
| GET | `/menu/drinks` | any | Whole menu: categories, option groups with surcharges, items (cached) |
| GET | `/menu/drink/{id}` | any | One item with its options and stock (cached) |
| GET | `/order/store` | any | Opening hours and whether the store is open now |
| POST | `/order/place` | customer | `{items: [{drinkId, quantity, options?}], couponId?}` with options like `{"SIZE": "L", "MILK": "OAT"}` → aggregated order |
| GET | `/order/my` | customer | Own orders, newest first |
| GET | `/order/{orderNo}` | owner, barista | One order (others get 404), with step times; while it waits at the bar also `progress: {ordersAhead, itemsAhead, waitMinutes}`. Only the owner gets the pickup code |
| POST | `/order/pay/{orderNo}` | owner | Pay from the wallet; returns the pickup code |
| POST | `/order/cancel/{orderNo}` | owner | Cancel an unpaid order; stock and coupon come back |
| POST | `/order/refund/{orderNo}` | owner | Cancel a paid order the barista has not started; payment, coupon and stock come back |
| GET | `/order/queue` | barista | Paid, preparing and ready orders, without pickup codes |
| POST | `/order/prepare/{orderNo}`, `/order/ready/{orderNo}` | barista | Move an order forward |
| POST | `/order/pickup/{orderNo}/{code}` | barista | Hand over; needs the customer's code |
| GET | `/order/lb/port`, `/user/port`, `/order/port` | any | Load-balancing demo: which instance answered |

Internal endpoints (wallet deduct/restore, coupon validate/use/restore, menu prices and stock) are
called only by service-order over Feign. The gateway has no route for them, so from outside they are 404.

**Responses** always use one envelope: `{"code": 200, "message": "success", "data": ...}`. Business
errors come back as HTTP 200 with their own code; the gateway's 401 and Sentinel's URL-level 429 are
real HTTP statuses.

| Code | Meaning |
|---|---|
| 400 / 401 / 403 / 404 | Bad request / not logged in / wrong role / not found |
| 429 | The store is busy (flow control) |
| 503 | A downstream service is unavailable (fallback or open circuit) |
| 1001 | Account frozen |
| 1002 | Store closed |
| 1003 | Item not available (unknown or off sale) |
| 1004 | Sold out |
| 1005 | Too many items (10 of one item, 20 per order) |
| 1006 | Coupon cannot be used |
| 1007 | Insufficient balance |
| 1008 | Not allowed in the order's current status |
| 1009 | Wrong pickup code |
| 1010 | Option not offered for this item |
| 1011 | Too late to refund: the barista has started the order |
| 1012 | The customer cancelled this order and was refunded (barista side) |

## Business rules and order lifecycle

| Id | Rule |
|---|---|
| BR-01 | Orders only while the store is open (08:00 to 22:00 Asia/Shanghai, changeable in Nacos Config) |
| BR-02 | Every item must exist, be on sale and have enough stock; every chosen option must be offered for it |
| BR-03 | At most 10 of one item (all options together) and 20 items per order |
| BR-04 | Prices always come from service-menu, never from the client: base price + option surcharges |
| BR-05 | A coupon must belong to the user, be unused, not expired, and the subtotal must reach its minimum; one per order |
| BR-06 | Pay amount = subtotal − discount, never below 0 |
| BR-07 | A frozen user cannot order |
| BR-08 | Payment needs a wallet balance ≥ the pay amount |
| BR-09 | An unpaid order is cancelled after 10 minutes; stock and coupon are restored |
| BR-10 | The customer can cancel an unpaid order, or a paid one until the barista starts it (full refund: payment, coupon, stock) |
| BR-11 | A 4-digit pickup code is issued at payment, unique among active orders, and shown only to the customer; pickup needs the matching code |
| BR-12 | Money, stock and coupon are never given back twice for one order |

```mermaid
stateDiagram-v2
    [*] --> CREATED: place
    CREATED --> PAID: pay (wallet, pickup code)
    CREATED --> CANCELLED: cancel, or 10 min timeout
    PAID --> REFUNDED: customer cancels before preparation
    PAID --> PREPARING: barista
    PREPARING --> READY: barista
    READY --> PICKED_UP: barista + pickup code
    PICKED_UP --> [*]
    CANCELLED --> [*]
    REFUNDED --> [*]
```

Every transition is one conditional update (`... SET status = 'PAID' WHERE order_no = ? AND status = 'CREATED'`),
so a double click, two baristas, the timeout job racing a payment, or a refund racing the barista's
"Start preparing" can never apply two transitions from the same state: exactly one wins, the other
changes nothing and gets an error. Each step stores its time (`pay_time`, `prepare_time`, `ready_time`,
`pickup_time`, `refund_time`), shown on the customer's tracker.

**After payment** the order page shows the place in the queue and a wait estimate: orders paid earlier
that are not ready yet, and (items ahead + own items) × `atlas.order.prep-seconds-per-item` (90 s,
changeable live in Nacos). When the order turns READY the customer gets a toast and a chime on any page,
a browser notification if they allowed it, and a blinking tab title while the tab is in the background.
The front end notices by polling (every 4 s while an order is at the bar).

## Testing

**Unit tests, no infrastructure needed** (20 tests):

- `StockConcurrencyTest` fires 20 parallel deductions at the 3 remaining Lattes and checks that exactly
  3 succeed and stock ends at 0. It also covers multi-cup orders, options sharing one stock, an order
  that fails on its second item deducting nothing, restore, and negative quantities.
- `MenuPricingTest` checks pricing with options: defaults, surcharges adding up, options or groups an
  item does not offer (1010), items off sale, and the bilingual menu.
- `OrderLifecycleTest` (service-order, other services mocked) checks that a refund gives back payment,
  coupon and stock exactly once, that it is refused once the barista has started (1011), that a refund
  racing "Start preparing" lets exactly one of them win (20 rounds), that staff never receive pickup
  codes, and the queue position and wait estimate.

```bash
mvn -pl service-menu,service-order -am test
```

**End-to-end, against the running system:** `scripts/demo.mjs` (Node, no dependencies) drives the
system through the gateway like the front end does. It never pays or uses coupons, and cancels the
orders it creates, so the data stays as it was. (Refunds and the ready alert are shown in the browser.)

```bash
node scripts/demo.mjs race      # 5 customers, 3 cups: 3 created, 2 sold out, stock 0 (AC-9)
node scripts/demo.mjs burst     # 10 orders at once: some "The store is busy" (flow control)
node scripts/demo.mjs breaker   # with service-menu stopped: fallback, then circuit open
node scripts/demo.mjs lb        # service-user port alternates between two instances
node scripts/demo.mjs cache     # Redis key and "Cache miss" log: database first, then cache
node scripts/demo.mjs store     # opening hours as currently configured in Nacos
```

Set `ATLAS_API` to point it at another gateway.

## Demo

[`docs/demo-script.md`](docs/demo-script.md) is the 5 to 8 minute recording script: preparation
checklist, the order of scenes, what to click and what to point at.
[`docs/defense-outline.md`](docs/defense-outline.md) outlines the defense slides and the questions
to expect.

## Design decisions and known limitations

- **No distributed transaction manager.** An order touches three databases. service-order undoes
  completed steps in reverse order when a later one fails, and every restore is guarded so it runs at most
  once. A crash between a deduction and its compensation can still leave stock or a coupon out of step.
  In production this would be Seata (AT or TCC) or a reliable message queue with an outbox.
- **In-memory H2 for menu and orders** keeps the setup to one `docker compose up`. It also means those
  two services run as single instances and lose their data on restart. service-user is on MySQL
  because it runs as two instances for the load-balancing demo.
- **The cache can outlive the menu database.** After a service-menu restart, Redis may serve the old
  stock for up to 10 minutes until the next stock change clears it. Run `docker exec atlas-redis redis-cli flushall` before a demo.
  An entry the service cannot read (for example one written by an older version) is treated as a miss.
- **Both languages in one response** instead of `Accept-Language`: switching is instant and the cache
  needs one entry per key. The cost is a slightly larger menu response.
- **Stock per item, not per option.** A cafe runs out of croissants or of a cold-brew batch, not of
  "Large". Milk or syrup stock would be a separate ingredient table.
- **Sentinel rules come from configuration** (`atlas.sentinel.*`, refreshable through Nacos). Rules
  added in the dashboard live only in the service's memory and are replaced on restart or the next Nacos change.
- **The flow limit is per second per instance**, so a burst that crosses a second boundary lets a few more through.
- **Polling, not push.** The order page and the ready alert poll the order service. Server-sent events
  through the gateway would cut the delay and the requests; polling keeps the stack simple and works
  through every proxy.
- **The wait estimate is deliberately simple**: one barista, the same time for every item. Good enough to
  set expectations, and the time per item can be tuned live in Nacos.
- **Spring Boot 3.0.2** is required by the course; IDEs flag some of its dependencies as vulnerable.

## Troubleshooting

| Symptom | Cause and fix |
|---|---|
| Every order says "The store is closed" | Outside 08:00 to 22:00 Shanghai time: set the hours in Nacos (see above). Command-line `--atlas.store.*` arguments override Nacos, so remove them for the config demo |
| Feign calls time out on macOS | The JDK copies the system proxy (Clash and similar). Services register as `127.0.0.1` (`NACOS_DISCOVERY_IP`) to avoid it |
| service-order does not appear in the Sentinel Dashboard, or shows no metrics | The dashboard needs an IP it can call back. Set `SENTINEL_CLIENT_IP=192.168.65.254` (Docker Desktop's host address) |
| Browser shows CORS errors | Open the front end at exactly `http://localhost:5173` (not `127.0.0.1`), and make sure the gateway runs |
| `db/init` changes are not applied | The scripts run only when the MySQL volume is created: `docker compose down -v && docker compose up -d`. This also empties Nacos, so run `nacos/publish.sh` again |
| Port 9000 or 5173 already in use | Stop the other process; the front end fails instead of moving to another port because CORS allows only 5173 |
| `java -jar` fails with `UnsupportedClassVersionError` | The terminal's `java` is older than 17 |
| Nacos is slow to start on Apple Silicon | The image is amd64-only and runs under emulation; wait for `healthy` |

## Project structure

```
atlas-cloud/
├── pom.xml                  parent: module list and all versions
├── docker-compose.yml       MySQL, Redis, Nacos, Sentinel Dashboard
├── db/init/                 MySQL schema and seed data for service-user
├── nacos/                   service-order.yaml (Nacos Config) and publish.sh
├── atlas-common/            shared library: Result, ResultCode, BizException, JwtUtil, DTOs
├── service-user/            login, users, wallet, coupons (MySQL)
├── service-menu/            menu, options, prices, stock, Redis cache (H2)
├── service-order/           order flow, Feign clients + fallbacks, Sentinel rules, lifecycle, timeout job (H2)
├── api-gateway/             routes, JWT filter, CORS
├── atlas-web/               Vue 3 front end, English and 简体中文
├── scripts/demo.mjs         end-to-end demo and test driver
└── docs/                    demo script, defense outline
```
