# Atlas Coffee (阿特拉斯咖啡)

A mobile coffee-ordering system in the style of Luckin Coffee, built as microservices on
**Spring Cloud Alibaba**. Customers browse a 48-item menu (with drinks for little ones), customise their
drinks (size, temperature, sweetness, milk, espresso, syrup, topping), order with a coupon, pay from a wallet and get a pickup code, see their place in the queue and get an
alert when the drink is ready; until the barista starts, they can cancel for a full refund. An in-app
assistant suggests drinks from their history, answers questions about orders and opening hours, and
passes problems to staff as support requests. Members of **Atlas Rewards** earn beans on every order they
pick up and exchange them for coupons and free drinks. Seasonal events change the whole app: at
Christmas a festive theme, four holiday items on the menu, an advent calendar with a gift behind each
day's door, and double-beans days. Combo offers (a study set, a family table, a free Babyccino for
toddlers, a coupon for bringing a friend) apply by themselves, always in the combination that saves the
customer most, and the cart says what to add to get the next one. **Coffee spaces** bring people who
like the same drinks together (a study club, families with little ones, latte-art fans, tea lovers): each
space has its own set and suggestions and a members' feed where people share the drink they order,
exactly as they order it, so anyone can order the same with one tap. Every afternoon a **flash drop**
puts 50 Coconut Lattes on sale for ¥9.9: a countdown, one tap to grab a cup, one cup per customer, and
never a cup more than there is, however many people tap in the same second. Baristas work through a live queue,
answer support requests, post tips in the spaces and look after reported posts, and hand drinks over
against the customer's code. The front end is in English and 简体中文.

Built as the capstone project for the course *Architecture-Based Software Development*. The goal is
not CRUD: one order crosses four services, passes a dozen business rules, changes state in three of them
and comes back as one aggregated object, under service governance (registry, config center, load
balancing, gateway, flow control, circuit breaking, caching) that can be seen working.

| Folder | What is in it |
|---|---|
| [`frontend/`](frontend) | Vue 3 front end |
| [`backend/`](backend) | 7 services, the API gateway and the shared library (Spring Cloud Alibaba, Maven) |
| [`sql/`](sql) | All database scripts |
| [`PPT/`](PPT) | Defense slides, PowerPoint and PDF |

[Getting started](#getting-started) explains how to run it.

## Contents

- [Architecture](#architecture)
- [Service governance](#service-governance)
- [Tech stack](#tech-stack)
- [Getting started](#getting-started)
- [Seed data](#seed-data)
- [Menu, options and languages](#menu-options-and-languages)
- [Assistant and support](#assistant-and-support)
- [Wallet top-up](#wallet-top-up)
- [Atlas Rewards](#atlas-rewards)
- [Seasonal events](#seasonal-events)
- [Offers and combos](#offers-and-combos)
- [Coffee spaces](#coffee-spaces)
- [Flash drops](#flash-drops)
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
    web["frontend<br/>Vue 3 · :5173"] -->|"REST + JWT"| gw["api-gateway :9000<br/>routing · JWT check · CORS"]
    gw -->|lb://service-user| user["service-user<br/>:8071 (+ :8072)"]
    gw -->|lb://service-menu| menu["service-menu<br/>:8081"]
    gw -->|lb://service-order| order["service-order<br/>:8091 · Sentinel"]
    gw -->|lb://service-assistant| assistant["service-assistant<br/>:8101 · Sentinel"]
    gw -->|lb://service-promo| promo["service-promo<br/>:8111 · events · offers"]
    gw -->|lb://service-community| community["service-community<br/>:8121 · spaces · Sentinel"]
    gw -->|lb://service-flash| flash["service-flash<br/>:8131 · flash drops · Sentinel"]
    order -->|"OpenFeign + LoadBalancer"| user
    order -->|"OpenFeign + LoadBalancer"| menu
    assistant -->|"OpenFeign: catalog"| menu
    assistant -->|"OpenFeign: history, popular, hours"| order
    assistant -->|"OpenFeign: names"| user
    assistant -.->|"HTTPS, optional"| qwen(["Qwen<br/>Alibaba Cloud Model Studio"])
    order -.->|"OpenFeign: beans and gift coupons at pickup, retried"| user
    menu -.->|"OpenFeign: seasons (cached 30 s)"| promo
    order -.->|"OpenFeign: offers at checkout, bean boost at payment"| promo
    promo -->|"OpenFeign: door gifts"| user
    community -->|"OpenFeign: author, frozen check"| user
    community -->|"OpenFeign: drink cards priced"| menu
    order -->|"OpenFeign: use / return a won cup"| flash
    user --> mysql[("MySQL 8<br/>users · wallets · coupons · beans")]
    menu --> h2m[("H2<br/>menu · options · stock")]
    menu --> redis[("Redis 7<br/>menu cache · flash cups")]
    order --> h2o[("H2<br/>orders")]
    assistant --> h2a[("H2<br/>support requests")]
    promo --> h2p[("H2<br/>opened advent doors")]
    community --> h2c[("H2<br/>posts · comments · likes · reports")]
    flash -->|"Lua scripts"| redis
```

All services register in **Nacos** (registry). service-order, service-assistant, service-promo, service-community and
service-flash also read live settings from Nacos Config; service-order, service-assistant, service-community and
service-flash report to the **Sentinel Dashboard**. `atlas-common` is a shared library (result envelope,
error codes, JWT, cross-service DTOs), not a service.

| Module | Role | Port | Owns |
|---|---|---|---|
| `api-gateway` | Single entry point | 9000 | Routing, JWT check, identity headers, CORS |
| `service-user` | Provider | 8071, 8072 | Login (JWT), users, wallet and top-ups, coupons, Atlas Rewards (members, beans) |
| `service-menu` | Provider | 8081 | Menu, options, prices, stock, Redis cache |
| `service-order` | Orchestrator | 8091 | Order flow, pricing, payment, pickup code, lifecycle, timeout job |
| `service-assistant` | Consumer | 8101 | Chat assistant (Qwen with a rule-based fallback), suggestions, support requests |
| `service-promo` | Provider and consumer | 8111 | Seasonal event calendar, advent doors, double-beans days, offers and combos |
| `service-community` | Provider and consumer | 8121 | Coffee spaces: members, posts with drink cards, comments, likes, reports, moderation |
| `service-flash` | Provider | 8131 | Flash drops: daily windows, cups and who won them (in Redis), per-customer and crowd limits |
| `atlas-common` | Library | | `Result`, `ResultCode`, `BizException`, `JwtUtil`, DTOs |
| `frontend` | Front end | 5173 | Customer pages and the barista queue |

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
| Registry and discovery | Nacos; every service registers under its module name | Nacos console > Service list: 8 services, service-user with 2 instances |
| Config center, live refresh | Nacos Config `service-order.yaml`: opening hours, the order QPS limit and the prep time per item. `service-assistant.yaml`: model on/off, model name, chat limit. `service-promo.yaml`: event dates, double-beans days and offers (amount, hours, on/off). `service-community.yaml`: posts and comments per minute, the report threshold, a space on or off. `service-flash.yaml`: a drop's time, cups and price, the tap limits | Edit and publish in the console: service-order logs `Store hours changed from Nacos Config`, `Sentinel rules reloaded`, `Prep time changed from Nacos Config`; the customer's wait estimate follows. Switching the model off makes the chat answer with rules at once. Changing the Christmas dates switches the theme, the holiday menu and the doors on or off (`Events changed from Nacos Config`); changing an offer's amount or hours applies to the next cart (`Offers changed from Nacos Config`); a new posting limit applies at once (`Sentinel rules reloaded from Nacos Config: communityPost <= N per customer per minute`); moving a flash drop's `daily-at` starts a fresh run at that time (`Flash drops changed from Nacos Config`); no restart |
| Load balancing | Spring Cloud LoadBalancer (round robin) behind OpenFeign and the gateway's `lb://` routes | `GET /api/order/lb/port`: the service-user port alternates 8071 / 8072 |
| API gateway | Spring Cloud Gateway: public routes only, JWT check, strips client-sent identity headers, CORS | No token: HTTP 401; internal endpoints such as `/api/menu/stock/deduct`: 404 |
| Flow control | Sentinel flow rules on `placeOrder` (5 QPS) and on chat messages, `assistantChat` (5 QPS: the model costs money per call) | A burst of orders: "The store is busy" (code 429); dashboard shows blocked QPS |
| Hot-parameter flow control (per customer) | Sentinel `ParamFlowRule` on `communityPost` (3 a minute) and `communityComment` (6 a minute), counted per user id: one customer posting in a loop is stopped without slowing anyone else down. A plain QPS rule would block every customer together | `node scripts/demo.mjs spaces`: posts 1 to 3 published, 4 and 5 refused with code 1021 "You can post 3 times a minute", bob right after still posts; log `communityPost blocked for user 1 by Sentinel hot-parameter rule` |
| High-concurrency flash sale (秒杀) | The cups are decided in **Redis by one Lua script per tap** (atomic: no cup counted twice, never two for one customer), before any database is involved. Sentinel on `flashGrab`: a **flow rule** (200 taps/s for everyone) shields Redis from a stampede, and a **hot-parameter rule** (2 taps/s per customer) stops auto-clickers. A separate service is the **bulkhead**: the rush never touches the menu, normal orders or payment | `node scripts/demo.mjs flash 300`: 300 customers tap at the moment the drop opens, exactly 50 win, nobody twice; one customer tapping 5 times holds one cup; logs `Flash coconut:...: SOLD OUT 0.4 s after it opened` and `flashGrab: Sentinel turned away N tap(s) by the crowd rule and M by the per-customer rule` |
| Circuit breaking and fallback | Sentinel degrade rules on the menu-price and user-lookup Feign calls (error ratio > 50 % of at least 3 calls in 10 s, open 10 s); Feign fallback factories. A degrade rule on the language-model call, `assistantLlm` (open 30 s), with the rule-based assistant as fallback | Stop service-menu: 3 × "unavailable", then "(circuit open)" without calling it; recovers after restart. Model unreachable: the chat answers with rules ("basic answers"), then logs `circuit breaker OPEN, model call skipped` |
| Caching | Spring Cache on Redis for the menu (`menu::drinks`, `menu::<id>`, TTL 10 min), cleared on every stock change; a cache read error counts as a miss, so the menu works without Redis | First read logs `Cache miss: loading drink 1`, the next one does not; `redis-cli ttl menu::1` |
| Compensation | Reverse-order undo of stock and coupon, guarded by a conditional status update so nothing is restored twice | Cancel the same order 5 times in parallel: stock restored once |
| Graceful degradation | service-promo is optional: service-menu fails closed (holiday items hidden and refused while it cannot ask), service-order prices orders without offers (full price, and the customer is told) and pays without the boost (fallback 100 %), the front end drops the theme and the offer cards. In the spaces, reading needs no other service: with service-menu down a post can still go out without its drink card, and with service-user down posting pauses (fail closed: a frozen account could not be checked) while the feeds keep working | Stop service-promo: the regular menu, ordering and payment keep working; logs `seasonal items hidden until it answers`, `priced without offers, service-promo unavailable`, `no event bean boost, service-promo unavailable`; back on its own within 30 s of a restart (`service-promo reachable again`). Stop service-menu: a post with a drink gets "Post without the drink, or try again in a moment", words alone go out. Stop service-flash: the flash card disappears, everything else works; a flash order cancelled meanwhile is cancelled at once and its cup returned when service-flash is back (`Flash release job: returned the cups of 1 closed order(s)`) |
| Retry with idempotency | Beans are credited at pickup with a best-effort Feign call; if service-user is down the pickup still succeeds and `RewardsRetryJob` credits the order later. service-user credits each order number once (unique key), so retries never double the beans. Advent gifts work the same way: service-user gives each door's gift once per customer (`advent:<event>:<day>:<user>`), so a lost answer is fixed by opening the door again. An offer's gift coupon is issued at pickup once per order (`offer:<orderNo>`) and retried by the same job | Stop service-user, hand over an order: log `beans not credited yet`; start it again: `Rewards retry job: credited 1 picked-up order(s)` |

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
| Databases | MySQL (service-user), H2 in MySQL mode (menu, order, assistant, promo) | 8.0, 2.1 |
| Cache | Redis + Spring Cache | 7 |
| Auth | JWT (jjwt), BCrypt passwords | 0.12.6 |
| Front end | Vue, Vue Router, vue-i18n, Axios, Vite | 3.5, 4.6, 11, 1.x, 7 |
| Assistant model (optional) | Qwen on Alibaba Cloud Model Studio, OpenAI-compatible API, called with the JDK HTTP client | `qwen-plus` |

The Spring versions are fixed by the course.

## Getting started

**Prerequisites:** JDK 17 (`java -version` must say 17 or newer), Maven 3.9, Docker Desktop, Node.js
20.19+ or 22.12+. There is no Maven wrapper; use `mvn` or the IDE's Maven.

**1. Infrastructure** (MySQL on 3307, Redis 6379, Nacos 8848, Sentinel Dashboard 8858):

```bash
docker compose up -d
docker compose ps        # wait until mysql, redis and nacos are "healthy" (Nacos takes about a minute)
backend/nacos/publish.sh # once: publishes backend/nacos/*.yaml (service-order, -assistant, -promo, -community, -flash) to Nacos Config
```

The MySQL schema and seed data in `sql/mysql` are loaded when the volume is first created. The other
services create their tables themselves when they start (see [`sql/README.md`](sql/README.md)).
`docker compose down -v` wipes all volumes (MySQL and Nacos) and starts over; publish the Nacos config again afterwards.

**2. Build** (runs the unit tests too; they need no infrastructure):

```bash
cd backend
mvn clean install
```

**3. Start the services**, each in its own terminal in `backend/`, in this order (or run each `*Application` class from the IDE):

```bash
java -jar service-user/target/service-user-1.0-SNAPSHOT.jar
java -jar service-promo/target/service-promo-1.0-SNAPSHOT.jar
java -jar service-menu/target/service-menu-1.0-SNAPSHOT.jar
java -jar service-order/target/service-order-1.0-SNAPSHOT.jar
java -jar service-assistant/target/service-assistant-1.0-SNAPSHOT.jar
java -jar service-community/target/service-community-1.0-SNAPSHOT.jar
java -jar service-flash/target/service-flash-1.0-SNAPSHOT.jar
java -jar api-gateway/target/api-gateway-1.0-SNAPSHOT.jar
```

**Assistant with Qwen (optional).** Without an API key the assistant answers with its built-in rules.
To use the language model, create an API key in Alibaba Cloud Model Studio (DashScope) and start
service-assistant with it in the environment; it never goes into a file or Nacos:

```bash
DASHSCOPE_API_KEY=sk-... java -jar service-assistant/target/service-assistant-1.0-SNAPSHOT.jar
```

Optional second service-user instance for the load-balancing demo:

```bash
java -jar service-user/target/service-user-1.0-SNAPSHOT.jar --server.port=8072
```

**4. Front end**, in a new terminal from the project folder:

```bash
cd frontend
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
| 8101 | service-assistant |
| 8111 | service-promo |
| 8121 | service-community |
| 8131 | service-flash |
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

The menu has 48 items in seven categories (Signatures, Classic coffee, Fruity coffee, Tea & matcha,
Non-coffee, Little ones, Bakery), plus four Christmas items (ids 26 to 29: Gingerbread Latte, Peppermint Mocha,
Chestnut Praline Latte, Christmas Stollen) in a seventh category, Seasonal specials, shown only while the
Christmas event runs. All of them are in `sql/service-menu/data.sql`. The ones the demos
and tests rely on:

| Item | Id | Base price | Stock | Note |
|---|---|---|---|---|
| Latte 拿铁 | 1 | ¥28 | **3** | Concurrency test target |
| Americano 美式 | 3 | ¥22 | 60 | Used by `burst` and `breaker` |
| Cappuccino 卡布奇诺 | 4 | ¥26 | 40 | Hot only: an iced one is rejected (1010) |
| Cold Brew 冷萃 | 6 | ¥25 | **0** | Sold out |
| Caramel Macchiato 焦糖玛奇朵 | 8 | ¥29 | 30 | **Off sale** |
| Butter Croissant 黄油可颂 | 22 | ¥15 | 20 | Bakery: no options |
| Babyccino 宝宝奇诺 | 49 | ¥8 | 40 | Little ones: warm milk, no coffee; free with Little Ones |

Little ones (ids 49 to 52): Babyccino, Kids' Hot Chocolate, Vanilla Milk Steamer, Apple Juice. They are
small, caffeine free and offer no espresso, size or sweetness options.

Menu and orders live in in-memory H2 databases: restarting service-menu or service-order resets them.

## Menu, options and languages

Each item offers some of eight option groups, some of their values, and a default for each:

| Group | Values (surcharge) |
|---|---|
| Size 杯型 | Medium 中杯, Large 大杯 +¥4, Extra large 超大杯 +¥7 |
| Temperature 温度 | Iced 冰, Less ice 少冰, Hot 热 |
| Sweetness 糖度 | No added sugar 不另外加糖, Less sweet 少甜, Standard sweet 标准甜 |
| Milk 奶基 | Whole milk 全脂牛奶, Skim milk 脱脂牛奶, Oat milk 燕麦奶 +¥3, Coconut milk 椰奶 +¥3, Almond milk 杏仁奶 +¥3 |
| Espresso 浓缩 | Regular espresso 标准浓缩, Extra shot 加浓 +¥5, Decaf espresso 低因浓缩 +¥2 |
| Flavour 风味 | No flavour 不加风味, Vanilla 香草 / Caramel 焦糖 / Hazelnut 榛果 / Osmanthus 桂花 +¥3 |
| Topping 顶料 | No topping 不加顶料, Whipped cream 奶油顶 +¥3, Cheese foam 芝士奶盖 +¥5, Cocoa 可可粉 / Cinnamon 肉桂粉 dusting |
| Warming 加热 | As it is 常温, Warmed 加热 (bakery) |

For example Cappuccino is hot only and has no Extra large, the fruity coffees are iced only, Flat White
has one size, Dirty Latte is iced only, the sandwich, bagel and egg tart come warmed unless the customer
says otherwise, and the croissant, cheesecake and tiramisu have no options. Defaults are always free.
service-menu prices every line: unit price = base price + surcharges of the chosen options, with defaults
for anything not chosen. A Large Latte with oat milk and an extra shot is 28 + 4 + 3 + 5 = ¥40; an Extra
large Latte with almond milk, vanilla and decaf is 28 + 7 + 3 + 3 + 2 = ¥43. "Nothing added" choices
(codes starting `NO_`) are left off cup labels, cart lines and barista tickets. An option the item does not offer is rejected (1010), never ignored. Stock is
per item, whatever the options: a Large and a Medium Latte take two of the same 3 cups.

**Pictures and motion.** Product pictures are drawn in SVG (`DrinkArt.vue`, picked by `t_drink.image`;
no image files) and follow the chosen options: the cup grows with the size, whipped cream sits under a dome
lid, cheese foam and dustings show on top, warmed pastry steams. Pages fade in, menu cards rise in one
after another and lift on hover, counters and prices bump when they change, and the page background
drifts slowly. Anyone whose system asks for reduced motion gets none of the animation.

**Languages.** The front end is in English and Simplified Chinese: switch in the header or on the login
page; the choice is remembered, and a first visit follows the browser's language. The menu API returns
every customer-facing text in both languages (`{"en": "Latte", "zh": "拿铁"}`), so switching needs no new
request and Redis keeps one copy of the menu. Server error messages are English; the Chinese interface
shows a translation per business code. Order lines store a snapshot of both names and the chosen options
with their prices, so an old order still reads correctly after the menu changes.

## Assistant and support

A chat button on every customer page opens the **Atlas assistant**: drink suggestions, "where is my
order?", opening hours, refund questions, and a **Support** tab for requests that staff answer.

- **Grounded in live data.** For each message service-assistant loads the menu (service-menu), the
  customer's latest orders, this week's popular items and the opening hours (service-order) over Feign.
  The language model gets these only through tools (`get_menu`, `get_recommendations`, `get_my_orders`,
  `get_store_info`) and can do two things: show up to 3 drink cards (`show_items`) and offer the support
  form (`offer_support`). It cannot order, pay or refund.
- **Cards are always real.** A card is built from service-menu's data, never from the model's text: an
  unknown or sold-out item gets no card, and the price on the card is the menu's even if the model says
  otherwise. "Choose" opens the item with the suggested options already selected.
- **Suggestions you can explain.** 3 × times you ordered it (up to 5) + a bonus for this week's most
  ordered items (2.5 / 2 / 1.5 / 1) + 2 for a best seller + 1.5 for a new item; at most two picks
  repeat your history, and a repeat pre-selects your usual options.
- **Always answers.** Without an API key, with the model switched off in Nacos, or when the model call
  fails, a rule-based assistant answers from the same data (keywords in English and Chinese). A
  Sentinel circuit breaker on the model call skips it for 30 s after repeated failures, so the chat
  stays fast; the chat says it is in basic mode.
- **Support requests** are stored by service-assistant (H2): OPEN (waiting for staff) → ANSWERED
  (waiting for the customer) → OPEN … → CLOSED, each change one conditional update. A request can refer
  to one of the customer's own orders (checked with service-order); at most 3 open requests per
  customer. Staff see a Support page with a badge for waiting requests; the customer sees the reply in
  the chat's Support tab, with a badge on the chat button.
- **Privacy.** With Qwen switched on, the customer's message, their recent orders (items, status, time,
  no pickup codes) and the menu are sent to Alibaba Cloud. Nothing else leaves the system.

## Wallet top-up

Customers pay orders from a wallet, so it needs a way in. Tapping the balance in the header opens the
**Wallet** page (充值), and an order that cannot be paid links straight to it with the amount it needs
and a way back.

- **Fixed amounts with a bonus**, in the style of Luckin: ¥50, ¥100 (+¥5), ¥200 (+¥15), ¥500 (+¥50).
  Any other amount is refused (400), so the client cannot invent a top-up.
- **A cap:** a wallet holds at most ¥2,000. The top-up is one conditional update
  (`wallet_balance = wallet_balance + x WHERE wallet_balance + x <= 2000`), so two top-ups at the same
  moment cannot pass the cap together; the page greys out the amounts that would not fit (1025 if one
  is tried anyway).
- **Never twice:** the page sends a request id per top-up; `t_wallet_topup` has a unique
  `(user_id, request_id)`, written in the same local transaction as the balance, so a double click or a
  retried request adds the money once and gets the first answer back.
- **Customers only**, not frozen accounts (1001). Staff have no wallet page (403).
- **No real payment:** this project has no payment provider, so confirming a top-up stands for a payment
  made elsewhere (WeChat Pay or Alipay in a real store). The page says so.

Amounts, bonuses and the cap are in `atlas.wallet.*` (service-user `application.yml`). The table is
created at start-up like the Rewards tables (`db/wallet-schema.sql`).

## Atlas Rewards

A free membership in the style of Starbucks Rewards. Customers join on the **Rewards** page; points are
called **beans**. Every rule is deterministic, so the same order always earns the same beans:

- **Earn:** 1 bean per whole ¥1 paid, credited when the order is **picked up**. A coupon lowers what is
  paid, and the beans with it. Cancelled and refunded orders never reach pickup, so there is nothing to
  take back. Joining gives 50 welcome beans.
- **Levels:** Green, and Gold from 500 beans earned from orders in the last 12 months (welcome beans do
  not count). Gold earns 20 % more: ¥33.90 paid is 33 beans at Green and 39 at Gold.
- **Spend:** 60 beans for ¥3 off ¥20+, 150 for ¥8 off ¥30+, 300 for a drink or treat up to ¥30, 450 for
  any drink up to ¥45. A reward becomes an ordinary coupon in the customer's account, so checkout applies
  the usual coupon rules (BR-05) without any new code in service-order.
- **Never twice.** Every change writes a ledger row whose `(kind, ref_no)` is unique: an order number is
  credited once, the welcome bonus is given once, and a redeem request (with the id the page generates
  per click) spends beans once. Spending is one conditional update (`beans = beans - n WHERE beans >= n`),
  and beans, ledger and coupon are in service-user's own database, so a redemption is one local
  transaction.
- **Pickup never waits for rewards.** service-order calls service-user after the hand-over; if that
  fails, the order is marked as not yet credited and a job retries every minute for 7 days.

The catalogue and thresholds are in `atlas.rewards.*` (service-user `application.yml`). The tables
(`t_member`, `t_bean_ledger`) are created by service-user at start-up if missing, so an existing MySQL
volume needs no migration step.

## Seasonal events

**service-promo** owns a calendar of seasonal events. The first one is **12 Days of Christmas**
(Dec 14 to 25 by default). While an event runs:

- **The app dresses up.** The front end reads `GET /promo/events/current` and puts the event's theme on
  the page: a garland under the header, light snowfall (off for people who ask their system for less
  motion), a banner on the menu and the Rewards page, and a ★ link to the event page.
- **Holiday menu.** Items with `season = CHRISTMAS` appear in a Seasonal specials category at the top
  of the menu. service-menu asks service-promo which seasons are on (cached 30 s); outside the event they
  are hidden and an order for them is refused (1003), even from an old link. The Redis cache keeps the
  whole menu; the season filter runs after it, so a season change needs no cache flush.
- **Advent calendar.** One door a day for Atlas Rewards members, opened only on its own day (store time),
  once. Behind each: bonus beans, a coupon, or both (12 doors: 10 to 50 beans; ¥3 to ¥12 coupons valid 3 to
  7 days). service-user grants the gift idempotently per customer and door; service-promo then records the
  opened door. If the second step fails, opening the door again replays the same gift, so it is never
  given twice. Gift beans can be spent but do not count towards Gold.
- **Double beans.** On the event's double-beans days (Dec 24 and 25) every order paid that day earns
  twice the beans at pickup. service-order asks service-promo at **payment** and stores the boost on the
  order, so an order paid on Dec 24 and picked up on Dec 26 still gets double, and the cart shows the
  doubled number before checkout.

Everything is in `atlas.promo.events.*` (service-promo `application.yml`); `backend/nacos/service-promo.yaml`
overrides the dates live. To demo it in any month, move `start` back so today falls inside and add
today to `double-beans`. With service-promo stopped, the app is simply out of season: regular menu,
normal beans, no theme.

## Offers and combos

service-promo also keeps the **offers**: sets that cost less together, and gifts for an order. Four ship
with the app, inspired by what coffee chains do for the moments people order in:

| Offer | Needs | Gives | When |
|---|---|---|---|
| **Study Session** 自习时光 | a coffee + a pastry | ¥6 off the pair, up to 2 per order | from 12:00 until closing |
| **Family Table** 家庭分享 | 2 grown-up drinks + 1 kids' drink + 2 pastries | 15 % off the set | all day |
| **Little Ones** 小小咖啡客 | a grown-up drink + a Babyccino | the Babyccino free, up to 3 per order | all day |
| **Bring a Friend** 好友同享 | 2 or more grown-up drinks | a coupon for the next visit (¥5 off ¥25+, 7 days), Atlas Rewards members, at pickup | all day |

- **Nobody has to choose.** The customer just fills the cart; service-order asks service-promo
  (`POST /promo/internal/offers/quote`) with the menu's prices, and service-promo applies the combination
  of sets that saves the most. Each item counts in at most one set. A Latte, a Babyccino and a croissant
  get the free Babyccino (¥8), not the Study Session (¥6); the croissant is then left over, and the cart
  says "Add a coffee to get Study Session".
- **The cart shows the real price as it changes.** `POST /order/quote` prices the cart like an order
  (menu prices, options, offers) without reserving anything; the cart shows each applied set, the hints
  (up to two offers that need one more item) and the gift. The offer cards above the menu add a ready-made
  set in one click.
- **Offers come before the coupon.** The coupon's minimum spend counts what is left after the sets
  (BR-21), so one order cannot use a set to reach a coupon's threshold that it then does not pay.
- **Gift coupons come at pickup**, like beans: service-order asks service-user to grant the coupon
  (`/rewards/grant`, ref `offer:<orderNo>`) only once the order is picked up, so a cancelled or refunded
  order never leaves a coupon behind. Only members get it; if service-user is down, `RewardsRetryJob`
  tries again.
- **Everything is configuration.** Offers and their item groups (by category or item id) are
  `atlas.promo.offers.*` and `atlas.promo.item-groups.*` in service-promo; `backend/nacos/service-promo.yaml`
  changes an amount, the hours or switches an offer off live. A broken offer (for example an unknown item
  group) is logged once and skipped; the others keep working.
- **If service-promo is down**, orders go through at full price: the cart says offers cannot be checked,
  and an order placed then says so too (`offersUnavailable: true`), so the customer can cancel before
  paying.

## Coffee spaces

**service-community** gives people who like the same things a place to meet, in the spirit of language
exchange apps but around coffee. Four spaces ship with the app:

| Space | For | Its set | Suggested |
|---|---|---|---|
| **Study Club** 自习俱乐部 | students and remote workers | Study Session | Americano, Flat White, a pastry |
| **Family & Little Ones** 亲子时光 | parents and carers | Family Table, Little Ones | Babyccino, kids' hot chocolate, steamer, egg tart |
| **Latte Art & Home Brewing** 拉花与手冲 | people who pour at home | | Flat White, Cappuccino, Latte |
| **Tea & Matcha** 茶与抹茶 | leaf lovers | | Matcha, Hojicha, Oolong, Jasmine |

- **Each space ties back to ordering.** Its page shows the space's set (from service-promo; "Order the
  set" fills the cart like the menu's offer cards) and its suggested drinks, and every post can carry a
  **drink card**: an item with the options its author chose ("Matcha Latte, coconut milk, ¥33").
  "Order this" opens the menu with the same item and options selected. A card is checked and priced by
  service-menu when it is posted (an option the item does not offer is refused with 1010); the cart
  always uses today's price.
- **Members post, everyone reads.** Anyone can read and like; customers join a space to post and
  comment (free, one click). Staff post anywhere with an "Atlas staff" badge. A frozen account cannot
  post or comment (service-user is asked at the moment of posting, and if it cannot answer, posting
  pauses instead of letting an unchecked account through).
- **Simple rules, enforced by the server.** A post is up to 500 characters and may be just a drink card;
  a comment up to 300. Links are refused (1020): the spaces are for coffee, and a drink card is the way
  to share a product. Each customer can post 3 times and comment 6 times a minute: a **Sentinel
  hot-parameter rule** counts per user id, so one person flooding a space is stopped (1021) while
  everyone else posts normally. Both limits change live in Nacos.
- **Counted once.** Likes, reports and memberships are rows with a unique key (one per customer and post
  or space); the numbers are counted from those rows, so a double click or 10 parallel likes count once.
- **Reports and moderation.** A customer can report a post (spam or selling, rude, off topic, other); from
  then on they no longer see it. When 3 different customers have reported a post it is hidden until staff
  look at it; its author still sees it, marked as hidden. Staff see a "Needs a look" list on the Spaces
  page with the reasons, and either keep the post (it is not hidden by reports again) or hide it with a
  note for the author. Staff can hide any post directly. Authors and staff can delete posts and comments.
- **Configuration, again.** The spaces themselves (names and descriptions in both languages, colour, set,
  suggested drinks) are `atlas.community.spaces.*` in service-community; `backend/nacos/service-community.yaml`
  switches a space off and on live (its posts come back with it) and sets the limits and the report
  threshold.
- **New posts without push.** A space's feed checks for new posts every 30 s and offers them at the top
  ("New posts (2), show them") instead of moving what the customer is reading. Older posts load in pages
  of 20.

## Flash drops

**service-flash** runs the flash sale (限时秒杀) coffee chains are known for: once a day one drink goes on
sale for a fraction of its price, for a short time, with a fixed number of cups and one per customer. The
drop that ships: **Coconut Latte for ¥9.9** (usually ¥29), 50 cups, every day at 15:00 for 30 minutes.

- **The hard part is the crowd, not the price.** When a drop opens, hundreds of people tap within the same
  second for 50 cups. If two taps read "1 left" from a database before either writes, both win.
  service-flash decides each tap in **Redis with one Lua script**: has this customer a cup already, is one
  left, take it and note who has it. Redis runs a script on its own, so the 50 cups go to exactly 50
  customers, never two to one person, and no database is touched until someone has really won.
- **Winning a cup is not ordering it.** A won cup is kept for its customer for 2 minutes; the menu page
  places the order at once and opens it to pay. service-order (`POST /order/flash/{run}`) asks
  service-flash to mark the cup as used by that order number (a cup goes into one order only), takes the
  stock from service-menu, and records the discount like an offer ("Flash Drop −¥19.10"), so receipts,
  refunds and the queue need nothing special. A flash order takes no coupon and no other offer, and must
  be paid within 5 minutes instead of 10.
- **Cups that are not used go back to the crowd.** A cup not ordered within 2 minutes, an order
  cancelled, refunded or not paid in time: the cup returns to the pool once (the script checks it still
  belongs to that order) and someone else can grab it. A customer can also give a won cup back. If
  service-flash cannot be reached when a flash order is cancelled, the cancel goes through and
  `FlashReleaseJob` returns the cup later.
- **Two Sentinel rules on one resource, `flashGrab`.** A flow rule (200 taps a second for everyone) keeps a
  stampede from hitting Redis at full speed: the others are told "So many people are grabbing right now,
  tap again". A hot-parameter rule per user id (2 taps a second) stops one customer's auto-clicker without
  slowing anyone else down ("One tap is enough"). Both limits are live in Nacos; every 5 s the log says
  how many taps each rule turned away.
- **A service of its own on purpose (bulkhead).** The rush lands on service-flash and Redis; the menu,
  normal orders and payment do not share its threads or a database with it. If service-flash is down,
  the flash card disappears and the rest of the app carries on. If Redis is down, grabbing pauses (fail
  closed: without Redis nobody can be sure the cups are counted right).
- **Configuration only.** Drops are `atlas.flash.drops.<key>` (item, options, price, cups, daily time and
  length, names in both languages); `backend/nacos/service-flash.yaml` changes them live. Moving `daily-at` starts
  a fresh run with all its cups, which is how the demo opens a drop a minute from now.
- **Everyone sees the same countdown.** Every answer carries the server's time, and the page counts down
  against that rather than the phone's clock, so the button goes live for everyone at the same moment.

## API

Everything goes through the gateway at `http://localhost:9000/api`. Only login is public; every other
call needs `Authorization: Bearer <token>`. The gateway turns the token into `X-User-Id` /
`X-User-Role` headers (removing any the client sent), so identity never comes from the request body.

| Method | Path | Who | What |
|---|---|---|---|
| POST | `/user/login` | public | `{username, password}` → `{token, user}` |
| GET | `/user/me` | any | Current user and wallet balance |
| GET | `/coupon/my` | any | Current user's coupons |
| GET | `/wallet` | customer | Balance, the top-up amounts (with bonus and whether each still fits under the cap) and the last 10 top-ups |
| POST | `/wallet/top-up?amount=&requestId=` | customer, not frozen | Add one of the offered amounts plus its bonus; the same `requestId` again returns the first result (`repeated: true`) |
| GET | `/rewards/me` | customer | Membership, beans, level, progress to Gold, catalogue, last 20 bean changes |
| POST | `/rewards/join` | customer | Join Atlas Rewards (free, welcome beans once) |
| POST | `/rewards/redeem/{code}?requestId=` | customer | Exchange beans for the reward's coupon; the same `requestId` again returns the first result |
| GET | `/promo/events/current` | any | The running event (name, theme, day N of M, double beans today) or `null` |
| GET | `/promo/advent` | any | The advent calendar: 12 doors with their state (OPENED, TODAY, MISSED, LOCKED); gifts only for opened doors |
| POST | `/promo/advent/open/{day}` | customer, member | Open today's door: the gift is added once; opening it again returns the same door |
| GET | `/promo/offers` | any | The offers with what they need, what they give (EN/ZH), their hours, whether they apply now, and a suggested set |
| GET | `/menu/drinks` | any | Whole menu: categories, option groups with surcharges, items (cached; seasonal items only in season) |
| GET | `/menu/drink/{id}` | any | One item with its options and stock (cached) |
| GET | `/order/store` | any | Opening hours and whether the store is open now |
| POST | `/order/quote` | any | Same body as `/order/place` without the coupon → `{subtotal, offers, offerDiscount, total, gift, hints, offersUnavailable}`; reserves nothing |
| POST | `/order/place` | customer | `{items: [{drinkId, quantity, options?}], couponId?}` with options like `{"SIZE": "L", "MILK": "OAT"}` → aggregated order with the applied `offers`, `offerDiscount` and the promised `gift`, plus `offersUnavailable` |
| GET | `/order/my` | customer | Own orders, newest first |
| GET | `/order/{orderNo}` | owner, barista | One order (others get 404), with step times; while it waits at the bar also `progress: {ordersAhead, itemsAhead, waitMinutes}`. Only the owner gets the pickup code |
| POST | `/order/pay/{orderNo}` | owner | Pay from the wallet; returns the pickup code and `beanBoost` (200 on a double-beans day) |
| POST | `/order/cancel/{orderNo}` | owner | Cancel an unpaid order; stock and coupon come back |
| POST | `/order/refund/{orderNo}` | owner | Cancel a paid order the barista has not started; payment, coupon and stock come back |
| GET | `/order/queue` | barista | Paid, preparing and ready orders, without pickup codes |
| POST | `/order/prepare/{orderNo}`, `/order/ready/{orderNo}` | barista | Move an order forward |
| POST | `/order/pickup/{orderNo}/{code}` | barista | Hand over; needs the customer's code |
| POST | `/assistant/chat` | any | `{message, history?, lang}` → `{reply, mode: AI or RULES, degraded, suggestions, actions}` |
| GET | `/assistant/info` | any | Whether the language model is in use, and which |
| POST | `/assistant/tickets` | customer | Open a support request `{subject?, message, orderNo?}`; the order must be the customer's |
| GET | `/assistant/tickets/my` | customer | Own requests with their messages |
| POST | `/assistant/tickets/{no}/messages`, `/{no}/read` | customer | Write back; mark the staff reply as read |
| POST | `/assistant/tickets/{no}/close` | owner, barista | Close a request |
| GET | `/assistant/tickets/inbox`, `/inbox/count` | barista | Requests to answer, waiting ones first; how many wait |
| POST | `/assistant/tickets/{no}/reply` | barista | Answer a request |
| GET | `/community/spaces` | any | The spaces with members, posts, last post time and whether the caller joined |
| GET | `/community/spaces/{key}` | any | One space (404 if unknown or switched off) |
| POST | `/community/spaces/{key}/join`, `/leave` | customer | Join or leave (repeating is harmless) |
| GET | `/community/spaces/{key}/posts?before=&limit=` | any | The feed, newest first, 20 a page; `nextBefore` for the next page |
| POST | `/community/spaces/{key}/posts` | member, barista | `{text?, drink?: {drinkId, options}}` → the post with its priced drink card |
| GET | `/community/posts/{id}` | any | One post (hidden posts only for their author and staff) |
| POST | `/community/posts/{id}/like`, `/unlike` | any | → `{liked, likes}`; idempotent |
| GET, POST | `/community/posts/{id}/comments` | any; members to write | Comments, oldest first; `{text}` adds one |
| POST | `/community/posts/{id}/report` | customer | `{reason: SPAM, RUDE, OFF_TOPIC or OTHER}`; once per customer |
| POST | `/community/posts/{id}/delete`, `/community/comments/{id}/delete` | author, barista | Delete |
| GET | `/community/moderation` | barista | Hidden posts and reported posts waiting for a decision, with the reasons |
| POST | `/community/posts/{id}/hide`, `/restore` | barista | Hide with an optional `{note}` for the author; keep visible |
| GET | `/flash/drops` | any | Today's drops: status (UPCOMING, LIVE, SOLD_OUT, ENDED), cups left, start and end, `serverTime`, the caller's cup (`mine`) |
| POST | `/flash/{key}/grab` | customer | Try for a cup → `{result: WON or ALREADY, drop}`; 1022 not on now, 1023 all gone, 429 too many taps |
| POST | `/flash/{key}/give-back` | customer | Give back a won cup that is not in an order yet |
| POST | `/order/flash/{run}` | customer | Turn the caller's won cup in run `{key}:{yyyyMMdd}:{HHmm}` into an order at the drop price (pay within 5 min) |
| GET | `/order/lb/port`, `/user/port`, `/order/port` | any | Load-balancing demo: which instance answered |

Internal endpoints (wallet deduct/restore, coupon validate/use/restore, `/rewards/earn` and
`/rewards/grant`, menu prices, stock and `/menu/catalog`, service-order's `/internal/...` reads for the
assistant, and service-promo's `/promo/internal/seasons`, `/promo/internal/boost` and
`/promo/internal/offers/quote`, service-flash's `/flash/internal/claims/use` and `/release`) are called only by
other services over Feign. The gateway has no route for them, so from outside they are 404.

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
| 1013 | Too many open support requests (3 per customer) |
| 1014 | The support request is closed |
| 1015 | Join Atlas Rewards first |
| 1016 | Not enough beans for this reward |
| 1017 | No event is running |
| 1018 | This door cannot be opened today (not yet, missed, or no such door) |
| 1019 | Join this space to post and comment |
| 1020 | This post cannot be published (it contains a link) |
| 1021 | Posting too fast (per-customer limit) |
| 1022 | The flash drop is not on now (not started, or over for today) |
| 1023 | All cups of the flash drop are gone |
| 1024 | No cup reserved in this flash drop (never won, given back, expired, or already in another order) |
| 1025 | Top-up would take the wallet above its cap (¥2,000) |

## Business rules and order lifecycle

| Id | Rule |
|---|---|
| BR-01 | Orders only while the store is open (08:00 to 22:00 Asia/Shanghai, changeable in Nacos Config) |
| BR-02 | Every item must exist, be on sale and have enough stock; every chosen option must be offered for it |
| BR-03 | At most 10 of one item (all options together) and 20 items per order |
| BR-04 | Prices always come from service-menu, never from the client: base price + option surcharges |
| BR-05 | A coupon must belong to the user, be unused, not expired, and the amount must reach its minimum; one per order |
| BR-06 | Pay amount = subtotal − offers − coupon, never below 0 |
| BR-07 | A frozen user cannot order |
| BR-08 | Payment needs a wallet balance ≥ the pay amount |
| BR-09 | An unpaid order is cancelled after 10 minutes; stock and coupon are restored |
| BR-10 | The customer can cancel an unpaid order, or a paid one until the barista starts it (full refund: payment, coupon, stock) |
| BR-11 | A 4-digit pickup code is issued at payment, unique among active orders, and shown only to the customer; pickup needs the matching code |
| BR-12 | Money, stock and coupon are never given back twice for one order |
| BR-13 | Atlas Rewards members earn 1 bean per whole ¥1 paid (Gold: +20 %, rounded down) when an order is picked up; each order is credited once |
| BR-14 | Gold from 500 beans earned from orders in the last 12 months; welcome beans do not count |
| BR-15 | A reward needs enough beans; spending is one conditional update and creates the coupon in the same transaction; a repeated request spends once |
| BR-16 | A pickup never fails because of rewards; an unconfirmed credit is retried until service-user confirms it |
| BR-17 | An advent door opens only on its own day (Asia/Shanghai), only for members, and gives its gift once per customer |
| BR-18 | Seasonal items are on sale only while their event runs; if that cannot be checked, they are not |
| BR-19 | An order paid on a double-beans day earns beans × the event's boost (200 %, at most 500 %) at pickup, rounded down once; payment never fails because of events |
| BR-20 | Offers are priced by service-promo from the menu's prices; each item counts in at most one set, the combination that saves the most is applied automatically, and an offer applies only within its hours |
| BR-21 | Offers come off before the coupon; the coupon's minimum spend counts the amount after offers |
| BR-22 | If offers cannot be checked, the order is placed at full price and the customer is told |
| BR-23 | An offer's gift coupon is issued at pickup, to members only, once per order; an unconfirmed gift is retried |
| BR-24 | Customers post and comment only in spaces they joined; frozen accounts cannot; staff post anywhere, marked as staff |
| BR-25 | A post is not empty (a drink card alone is enough), at most 500 characters; a comment at most 300; no links |
| BR-26 | A drink card must be orderable with its options when posted (checked and priced by service-menu); ordering it uses today's price |
| BR-27 | Each customer posts at most 3 times and comments at most 6 times a minute (changeable live) |
| BR-28 | One like and one report per customer and post; the numbers are counted from those, never stored |
| BR-29 | Reports from 3 different customers hide a post until staff decide; a post staff kept is not hidden by reports again; a hidden post is seen only by its author and staff |
| BR-30 | A flash drop runs only in its daily window (Asia/Shanghai), for customers only |
| BR-31 | A drop sells at most its number of cups, one per customer, decided atomically; taps are limited for everyone and per customer |
| BR-32 | A won cup is kept for 2 minutes, then goes back to the pool; the customer may give it back sooner |
| BR-33 | A flash order holds exactly that cup at the drop price (recorded as a discount on the menu price), with no coupon or other offer, and must be paid within 5 minutes |
| BR-34 | A cancelled, refunded or expired flash order returns its cup exactly once (retried if service-flash is down) |
| BR-35 | A wallet is topped up only by the offered amounts (each with its bonus), by active customers, once per request id |
| BR-36 | A wallet never holds more than ¥2,000; the cap is checked in the same update that adds the money |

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

**Unit tests** (134 tests; all but 6 need no infrastructure):

- `StockConcurrencyTest` fires 20 parallel deductions at the 3 remaining Lattes and checks that exactly
  3 succeed and stock ends at 0. It also covers multi-cup orders, options sharing one stock, an order
  that fails on its second item deducting nothing, restore, and negative quantities.
- `MenuPricingTest` checks pricing with options: defaults, surcharges adding up (also Extra large,
  flavour, topping and warming), options or groups an item does not offer (1010), items off sale, and
  the bilingual menu.
- `OrderLifecycleTest` (service-order, other services mocked) checks that a refund gives back payment,
  coupon and stock exactly once, that it is refused once the barista has started (1011), that a refund
  racing "Start preparing" lets exactly one of them win (20 rounds), that staff never receive pickup
  codes, and the queue position and wait estimate. Three more check that pickup credits beans once, still
  succeeds with service-user down, and that the retry job credits the order afterwards.
- service-user Rewards (18 tests): `RewardsRulesTest` (beans per yuan, Gold rate, rounding, level threshold) and
  `RewardsServiceTest` on H2 with the production schema: welcome bonus once, an order credited once even
  by 10 parallel calls, Gold after 500 beans in 12 months and not from older orders, redeem creates a
  coupon that follows BR-05, a repeated request id spends once, and 6 parallel redeems with beans for
  2 create exactly 2 coupons.
- service-user also has `WalletServiceTest` (7, H2): amount plus bonus, a repeated request id adds once
  (also 6 parallel repeats), only the offered amounts, staff and frozen accounts refused, a top-up over
  the cap refused without leaving a row, and 8 parallel top-ups near the cap where exactly the 4 that fit
  succeed.
- Christmas event: `EventCalendarTest` (6, no Spring: first and last day inclusive, days in the store's
  time zone, double-beans days, the seasonal menu, moving the dates moves the doors, an invalid event is
  skipped instead of stopping the service) and `AdventServiceTest` (9: today's door opens once and shows
  its gift, coupon doors, only today's door, missed and locked doors, nothing stored when service-user
  refuses, service-user down leaves the door closed to open later, parallel clicks open it once, nothing
  outside the event) in service-promo;
  `SeasonalMenuTest` (3) in service-menu (hidden and refused out of season, shown in season, fails closed
  when service-promo is down); 4 more in service-user (a gift is given once per ref, coupon gifts,
  members only, double beans) and 2 in service-order (boost stored at payment and used at pickup,
  payment without service-promo).
- Offers: `OfferServiceTest` (10, service-promo, with the shipped configuration): Study Session and its
  hours, a live change of amount and hours, the best combination (free Babyccino beats Study Session,
  leftovers give hints), Little Ones capped at 3, Family Table rounding, kids' drinks and pastries not
  counting for the gift, a broken or disabled offer left out, a discount never above the set's price, bad
  lines rejected. 5 in `OrderLifecycleTest`: offers before the coupon whose minimum counts what is left,
  full price when service-promo is down, a quote reserves nothing, the gift coupon issued once at pickup,
  and a gift waiting for service-user and skipped for non-members. `MenuPricingTest` checks the kids'
  drinks (no espresso option).
- service-assistant (22 tests): `RecommenderTest` (scores, reasons, usual options, nothing unorderable),
  `RuleAssistantTest` (intents in English and Chinese), `LlmAssistantTest` (a scripted fake model drives
  the tool loop: cards only for real items at the menu's price, the support offer, the round limit, and
  the fallback to rules when the model fails), `TicketServiceTest` (the full request conversation, the
  3-request limit, only own orders, other customers' requests look missing).
- service-community (12 tests, `CommunityServiceTest` on H2 with the seed posts, service-user and
  service-menu mocked): spaces from configuration and a space switched off; the feed in pages with the
  seeded drink cards; joining needed to post and comment, staff anywhere; length, empty and link checks;
  drink cards priced by the menu, 1010 passed on, menu down refuses the card but not the words; frozen
  accounts and service-user down (nothing posted); the per-customer limit (the 4th post in a minute is
  refused, another customer is not); 10 parallel likes by one customer count once; reports hide a post
  at 3, the reporter stops seeing it, staff keep or hide it; deleting own posts and comments only.
- Flash drops: `DropCatalogTest` (4, no Spring: drops from configuration, broken or switched-off drops
  left out, a run is upcoming, live, then over, and moving the time makes a fresh run) and `FlashRedisTest`
  (6, against the local Redis, database 15, **skipped if no Redis answers**): 200 customers at once for 50
  cups give exactly 50 winners; one customer tapping 10 times at once gets one cup; a cup goes into one
  order and comes back once; an unordered cup expires and someone else can win it; the service's opening
  time, customer-only rule and sold-out answer; the per-customer Sentinel rule slows one customer and not
  the next. 5 in `OrderLifecycleTest`: a won cup becomes an order at the drop price with a 5-minute pay
  window, no order without a cup, a frozen account's cup goes back, a cancel returns the cup once (and the
  retry job finishes it when service-flash was down), and an unpaid flash order expires after 5 minutes
  while a normal one does not.

```bash
cd backend
mvn -pl service-menu,service-order,service-assistant,service-user,service-promo,service-community,service-flash -am test
```

**End-to-end, against the running system:** `scripts/demo.mjs` (Node, no dependencies) drives the
system through the gateway like the front end does. It never pays or uses coupons, and cancels the
orders it creates (and deletes the posts it writes), so the data stays as it was. (Refunds and the ready alert are shown in the browser.)

```bash
node scripts/demo.mjs race      # 5 customers, 3 cups: 3 created, 2 sold out, stock 0 (AC-9)
node scripts/demo.mjs burst     # 10 orders at once: some "The store is busy" (flow control)
node scripts/demo.mjs breaker   # with service-menu stopped: fallback, then circuit open
node scripts/demo.mjs lb        # service-user port alternates between two instances
node scripts/demo.mjs cache     # Redis key and "Cache miss" log: database first, then cache
node scripts/demo.mjs store     # opening hours as currently configured in Nacos
node scripts/demo.mjs spaces    # one customer posts 5 times: 3 published, 2 refused (per-customer limit), bob unaffected
node scripts/demo.mjs flash 300 # waits for a flash drop to open, then 300 simulated customers tap at once: exactly 50 cups
```

Set `ATLAS_API` to point it at another gateway. `flash` signs tokens for simulated customers (ids 900000
and up) with `JWT_SECRET` (the development key if unset), so it must match the gateway's; they never
order, so their cups go back after 2 minutes (`--give-back` returns them at once). If no drop opens
within 5 minutes it says how to move one in Nacos.

## Demo

[`docs/demo-script.md`](docs/demo-script.md) is the 5 to 8 minute recording script: preparation
checklist, the order of scenes, what to click and what to point at.
[`docs/defense-outline.md`](docs/defense-outline.md) outlines the defense slides and the questions
to expect.

## Design decisions and known limitations

- **The assistant talks to the model over plain HTTP.** Spring AI needs a newer Spring Boot than the
  course's 3.0.2, so service-assistant calls the OpenAI-compatible chat-completions API with the JDK's
  HTTP client. Any compatible provider works by changing `base-url` and `model`.
- **The chat keeps no server state.** The front end sends the last turns with each message, so any
  service-assistant instance can answer; the conversation lives in the browser tab.
- **Beans are credited at pickup, not at payment.** Only completed orders earn, so a refund never has to
  take beans back. The credit is eventually consistent: if service-user is down at the counter, the
  customer gets the drink at once and the beans up to a minute after service-user is back.
- **Rewards reuse coupons.** A reward is a coupon with the reward's code, so service-order needed no new
  pricing logic. The limit: a "free drink" is a discount up to a cap, not a specific item.
- **The event calendar is configuration, not an admin page.** Dates, gifts and double-beans days are
  YAML in service-promo, changeable live in Nacos. Enough for a store's yearly calendar; a marketing team
  would want a back office.
- **Offers are searched, not ordered by priority.** With few offers and at most 20 items, service-promo
  tries the combinations of sets (bounded to 20 000 steps) and keeps the cheapest for the customer.
  Simple rules like "first matching offer wins" give a worse price whenever two offers share an item.
  A chain with hundreds of offers would need an optimiser or stricter rules.
- **Offer gifts follow the beans.** The coupon is issued at pickup through the same idempotent grant as
  advent gifts, so a refund never has to take a coupon back, and a lost answer is retried without giving
  it twice.
- **The double-beans boost is decided at payment.** That is when the customer commits; deciding at pickup
  would make the same order earn differently depending on how busy the bar was.
- **Seasonal items fail closed.** If service-menu cannot ask service-promo, it hides them rather than
  selling a Christmas drink in March. The cost: during a service-promo outage in December, the holiday
  items disappear for a while.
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
- **The spaces are a feed, not a chat.** No direct messages and no follower graph: posts live in a space,
  which keeps moderation to one list and keeps strangers from messaging each other. Author names are
  copied onto posts when they are written, so a feed needs no call to service-user per post.
- **Moderation is deliberately small.** A link filter, a per-customer rate limit, reports with an
  automatic hide threshold and a staff list. A real community would add word filters, appeals and an
  audit trail of staff actions.
- **Posts are in H2 like orders**, so a restart of service-community goes back to the seed posts.
  For a real deployment the posts would move to MySQL; the code uses only portable SQL.
- **Flash cups live in Redis, not in a database.** Redis answers a tap in well under a millisecond and runs
  each Lua script alone, which is exactly what a few hundred people in the same second need; a database
  row lock would queue them. The cost: Redis is now part of correctness, not just a cache, so service-flash
  refuses taps when Redis is down instead of guessing. Runs keep their keys for 2 days, then Redis drops
  them.
- **A flash cup is not stock.** The drop's 50 cups are a quota on top of the menu stock; the stock is
  taken only when the won cup becomes an order. If the item really ran out, the order fails (1004) and the
  cup goes back.
- **Spring Boot 3.0.2** is required by the course; IDEs flag some of its dependencies as vulnerable.

## Troubleshooting

| Symptom | Cause and fix |
|---|---|
| Every order says "The store is closed" | Outside 08:00 to 22:00 Shanghai time: set the hours in Nacos (see above). Command-line `--atlas.store.*` arguments override Nacos, so remove them for the config demo |
| Feign calls time out on macOS | The JDK copies the system proxy (Clash and similar). Services register as `127.0.0.1` (`NACOS_DISCOVERY_IP`) to avoid it |
| service-order does not appear in the Sentinel Dashboard, or shows no metrics | The dashboard needs an IP it can call back. Set `SENTINEL_CLIENT_IP=192.168.65.254` (Docker Desktop's host address) |
| Browser shows CORS errors | Open the front end at exactly `http://localhost:5173` (not `127.0.0.1`), and make sure the gateway runs |
| `sql/mysql` changes are not applied | The scripts run only when the MySQL volume is created: `docker compose down -v && docker compose up -d`. This also empties Nacos, so run `backend/nacos/publish.sh` again |
| Port 9000 or 5173 already in use | Stop the other process; the front end fails instead of moving to another port because CORS allows only 5173 |
| `java -jar` fails with `UnsupportedClassVersionError` | The terminal's `java` is older than 17 |
| Nacos is slow to start on Apple Silicon | The image is amd64-only and runs under emulation; wait for `healthy` |

## Project structure

```
atlas-coffee/
├── frontend/                Vue 3 front end, English and 简体中文
├── backend/                 Spring Cloud Alibaba services (Maven multi-module)
│   ├── pom.xml              parent: module list and all versions
│   ├── atlas-common/        shared library: Result, ResultCode, BizException, JwtUtil, DTOs
│   ├── api-gateway/         routes, JWT filter, CORS
│   ├── service-user/        login, users, wallet, coupons, Atlas Rewards (MySQL)
│   ├── service-menu/        menu, options, prices, stock, Redis cache (H2)
│   ├── service-order/       order flow, Feign clients + fallbacks, Sentinel rules, lifecycle, timeout job (H2)
│   ├── service-assistant/   chat assistant (Qwen + rules), recommender, support requests (H2)
│   ├── service-promo/       seasonal event calendar, advent doors, double-beans days, offers (H2)
│   ├── service-community/   coffee spaces: posts, drink cards, comments, likes, reports, moderation (H2)
│   ├── service-flash/       flash drops: daily windows, cups and winners in Redis (Lua), Sentinel limits
│   └── nacos/               settings of five services for Nacos Config, and publish.sh
├── sql/                     all database scripts: mysql/ and one folder per service
├── PPT/                     defense slides (PowerPoint and PDF)
├── docs/                    demo script, defense outline
├── scripts/demo.mjs         end-to-end demo and test driver
└── docker-compose.yml       MySQL, Redis, Nacos, Sentinel Dashboard
```
