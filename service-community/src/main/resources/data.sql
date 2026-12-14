-- service-community seed data (in-memory H2: back to this on every restart). A few posts so the spaces
-- are not empty in the demo. Users from service-user's seed: alice (1), bob (2), barista (4).
-- alice is in Family & Little Ones and Tea & Matcha, bob in Study Club, Latte Art and Family; alice has
-- not joined Study Club or Latte Art, so the demo can show joining.
-- Drink cards hold what service-menu answered when they were posted; these list only the chosen
-- options that differ from the item's defaults (the front end shows only those anyway).

INSERT INTO t_space_member (space_key, user_id, join_time) VALUES
('family',    1, DATEADD('DAY', -6, CURRENT_TIMESTAMP)),
('tea',       1, DATEADD('DAY', -4, CURRENT_TIMESTAMP)),
('study',     2, DATEADD('DAY', -9, CURRENT_TIMESTAMP)),
('latte-art', 2, DATEADD('DAY', -5, CURRENT_TIMESTAMP)),
('family',    2, DATEADD('DAY', -2, CURRENT_TIMESTAMP));

-- Posts get ids 1 to 8 in this order (fresh database).
INSERT INTO t_post (space_key, author_id, author_name, staff, body, drink, status, reviewed, create_time, update_time) VALUES
('study', 4, 'barista', TRUE,
 'Welcome to Study Club! The window seats are quietest before noon, and Study Session (a coffee and a pastry, ¥6 off) starts at 12:00. Tell us what keeps you going.',
 NULL, 'VISIBLE', FALSE, DATEADD('DAY', -3, CURRENT_TIMESTAMP), DATEADD('DAY', -3, CURRENT_TIMESTAMP)),
('study', 2, 'bob', FALSE,
 'Finals week fuel: a large iced Americano and a croissant. Three chapters done before lunch.',
 '{"drinkId":3,"name":{"en":"Americano","zh":"美式"},"options":[{"group":"SIZE","code":"L","name":{"en":"Large","zh":"大杯"},"priceDelta":4.00}],"unitPrice":26.00}',
 'VISIBLE', FALSE, DATEADD('HOUR', -20, CURRENT_TIMESTAMP), DATEADD('HOUR', -20, CURRENT_TIMESTAMP)),
('family', 4, 'barista', TRUE,
 'Little ones are welcome! Every grown-up drink comes with a free Babyccino (up to three per order), and the high chairs are by the window.',
 NULL, 'VISIBLE', FALSE, DATEADD('DAY', -2, CURRENT_TIMESTAMP), DATEADD('DAY', -2, CURRENT_TIMESTAMP)),
('family', 1, 'alice', FALSE,
 'My daughter calls the Babyccino "my coffee". Oat milk works great for her.',
 '{"drinkId":49,"name":{"en":"Babyccino","zh":"宝宝奇诺"},"options":[{"group":"MILK","code":"OAT","name":{"en":"Oat milk","zh":"燕麦奶"},"priceDelta":3.00}],"unitPrice":11.00}',
 'VISIBLE', FALSE, DATEADD('HOUR', -26, CURRENT_TIMESTAMP), DATEADD('HOUR', -26, CURRENT_TIMESTAMP)),
('latte-art', 4, 'barista', TRUE,
 'Latte art tip: pour high and slow to mix, then bring the jug close and go faster for the pattern. A Flat White is the best canvas: thin, silky milk.',
 '{"drinkId":2,"name":{"en":"Flat White","zh":"澳白"},"options":[],"unitPrice":30.00}',
 'VISIBLE', FALSE, DATEADD('DAY', -4, CURRENT_TIMESTAMP), DATEADD('DAY', -4, CURRENT_TIMESTAMP)),
('latte-art', 2, 'bob', FALSE,
 'First rosetta at home today! Wobbly, but it is definitely a leaf.',
 NULL, 'VISIBLE', FALSE, DATEADD('HOUR', -5, CURRENT_TIMESTAMP), DATEADD('HOUR', -5, CURRENT_TIMESTAMP)),
('tea', 4, 'barista', TRUE,
 'Our pick this week: Hojicha Latte with oat milk. Roasted, nutty and cosy. What is yours?',
 '{"drinkId":40,"name":{"en":"Hojicha Latte","zh":"焙茶拿铁"},"options":[{"group":"MILK","code":"OAT","name":{"en":"Oat milk","zh":"燕麦奶"},"priceDelta":3.00}],"unitPrice":32.00}',
 'VISIBLE', FALSE, DATEADD('DAY', -1, CURRENT_TIMESTAMP), DATEADD('DAY', -1, CURRENT_TIMESTAMP)),
('tea', 1, 'alice', FALSE,
 '抹茶拿铁换成椰奶，少甜，刚刚好。下午学习必备！',
 '{"drinkId":7,"name":{"en":"Matcha Latte","zh":"抹茶拿铁"},"options":[{"group":"MILK","code":"COCONUT","name":{"en":"Coconut milk","zh":"椰奶"},"priceDelta":3.00}],"unitPrice":33.00}',
 'VISIBLE', FALSE, DATEADD('HOUR', -3, CURRENT_TIMESTAMP), DATEADD('HOUR', -3, CURRENT_TIMESTAMP));

INSERT INTO t_comment (post_id, author_id, author_name, staff, body, status, create_time) VALUES
(2, 4, 'barista', TRUE, 'Good luck with finals! The corner table has a socket.', 'VISIBLE', DATEADD('HOUR', -19, CURRENT_TIMESTAMP)),
(4, 2, 'bob', FALSE, 'Ours asks for a "baby latte" every morning.', 'VISIBLE', DATEADD('HOUR', -25, CURRENT_TIMESTAMP)),
(6, 4, 'barista', TRUE, 'Lovely! Pour a little slower at the start for a cleaner leaf.', 'VISIBLE', DATEADD('HOUR', -4, CURRENT_TIMESTAMP)),
(8, 4, 'barista', TRUE, '少甜椰奶版本我们也很喜欢！', 'VISIBLE', DATEADD('HOUR', -2, CURRENT_TIMESTAMP));

INSERT INTO t_post_like (post_id, user_id, create_time) VALUES
(1, 2, DATEADD('DAY', -3, CURRENT_TIMESTAMP)),
(2, 4, DATEADD('HOUR', -19, CURRENT_TIMESTAMP)),
(4, 2, DATEADD('HOUR', -25, CURRENT_TIMESTAMP)),
(4, 4, DATEADD('HOUR', -24, CURRENT_TIMESTAMP)),
(6, 4, DATEADD('HOUR', -4, CURRENT_TIMESTAMP)),
(8, 4, DATEADD('HOUR', -2, CURRENT_TIMESTAMP));
