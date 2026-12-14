# Database scripts

Every service owns its tables, so every service has its own folder here. No service reads the tables of another one.

| Folder | Database | Tables | When it runs |
|---|---|---|---|
| [`mysql/`](mysql) | MySQL `atlas_user` (service-user) | `t_user`, `t_coupon`, with test accounts and coupons | Docker runs the three files in order when the MySQL volume is created |
| [`service-user/db/`](service-user/db) | MySQL `atlas_user` (service-user) | `t_member`, `t_bean_ledger`, `t_wallet_topup` | service-user creates the tables at the start if they are missing |
| [`service-menu/`](service-menu) | H2 | `t_category`, `t_drink`, `t_option_group`, `t_option_value`, `t_drink_option`, with the whole menu | At every start of service-menu |
| [`service-order/`](service-order) | H2 | `t_order`, `t_order_item` | At every start of service-order |
| [`service-assistant/`](service-assistant) | H2 | `t_ticket`, `t_ticket_message` | At every start of service-assistant |
| [`service-promo/`](service-promo) | H2 | `t_advent_door` | At every start of service-promo |
| [`service-community/`](service-community) | H2 | `t_space_member`, `t_post`, `t_comment`, `t_post_like`, `t_post_report`, with example posts | At every start of service-community |

service-flash has no SQL: its cups and winners are in Redis.

Nothing has to be imported by hand. `docker compose up -d` runs the MySQL scripts, and Maven packs each `service-*`
folder into its own service (see `<resources>` in [`backend/pom.xml`](../backend/pom.xml)). H2 runs in MySQL mode inside
the service and keeps its data in memory, so a restart goes back to these scripts.
