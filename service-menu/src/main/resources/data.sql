-- Seed menu: 6 categories, 25 items, 5 option groups. Ids 1 to 8 keep their old meaning for the demos:
--   1 Latte has only 3 left (concurrency target), 6 Cold Brew is sold out, 8 Caramel Macchiato is off sale.
-- Option defaults are free, so an item's base price is the price with its default options.

INSERT INTO t_category (code, name_en, name_zh, sort_order) VALUES
('SEASONAL',   'Seasonal specials', '季节限定', 0),
('SIGNATURE',  'Signatures',     '招牌推荐', 1),
('COFFEE',     'Classic coffee', '经典咖啡', 2),
('FRUIT',      'Fruity coffee',  '果味咖啡', 3),
('TEA',        'Tea & matcha',   '茶与抹茶', 4),
('NON_COFFEE', 'Non-coffee',     '非咖啡',   5),
('BAKERY',     'Bakery',         '烘焙轻食', 6);

INSERT INTO t_option_group (code, name_en, name_zh, sort_order) VALUES
('SIZE',  'Size',        '杯型', 1),
('TEMP',  'Temperature', '温度', 2),
('SUGAR', 'Sweetness',   '糖度', 3),
('MILK',  'Milk',        '奶基', 4),
('SHOT',  'Espresso',    '浓缩', 5);

INSERT INTO t_option_value (group_code, code, name_en, name_zh, price_delta, sort_order) VALUES
('SIZE',  'M',        'Medium',           '中杯',       0.00, 1),
('SIZE',  'L',        'Large',            '大杯',       4.00, 2),
('TEMP',  'ICED',     'Iced',             '冰',         0.00, 1),
('TEMP',  'LESS_ICE', 'Less ice',         '少冰',       0.00, 2),
('TEMP',  'HOT',      'Hot',              '热',         0.00, 3),
('SUGAR', 'NONE',     'No added sugar',   '不另外加糖', 0.00, 1),
('SUGAR', 'LESS',     'Less sweet',       '少甜',       0.00, 2),
('SUGAR', 'STANDARD', 'Standard sweet',   '标准甜',     0.00, 3),
('MILK',  'WHOLE',    'Whole milk',       '全脂牛奶',   0.00, 1),
('MILK',  'OAT',      'Oat milk',         '燕麦奶',     3.00, 2),
('MILK',  'COCONUT',  'Coconut milk',     '椰奶',       3.00, 3),
('SHOT',  'STANDARD', 'Regular espresso', '标准浓缩',   0.00, 1),
('SHOT',  'EXTRA',    'Extra shot',       '加浓',       5.00, 2);

INSERT INTO t_drink (id, category, name_en, name_zh, desc_en, desc_zh, image, tags, price, stock, on_sale, sort_order) VALUES
-- Classic coffee
(1,  'COFFEE', 'Latte', '拿铁',
     'Espresso with fresh milk, smooth and balanced', '浓缩咖啡与鲜牛奶，顺滑平衡',
     'latte', 'BEST_SELLER', 28.00, 3, TRUE, 1),
(2,  'COFFEE', 'Flat White', '澳白',
     'Ristretto shots under a thin layer of velvety milk', '短萃浓缩，覆上薄而丝滑的奶沫',
     'flat-white', NULL, 30.00, 40, TRUE, 3),
(3,  'COFFEE', 'Americano', '美式',
     'Espresso and water, clean and bold', '浓缩咖啡加水，干净浓郁',
     'americano', NULL, 22.00, 60, TRUE, 2),
(4,  'COFFEE', 'Cappuccino', '卡布奇诺',
     'Espresso under a deep cap of milk foam, served hot', '浓缩咖啡配厚奶泡，仅供热饮',
     'cappuccino', NULL, 26.00, 40, TRUE, 4),
(5,  'COFFEE', 'Mocha', '摩卡',
     'Espresso, dark chocolate and milk', '浓缩咖啡、黑巧克力与牛奶',
     'mocha', NULL, 30.00, 45, TRUE, 5),
(6,  'COFFEE', 'Cold Brew', '冷萃',
     'Steeped cold for 18 hours, low in bitterness', '低温萃取 18 小时，苦味更低',
     'cold-brew', NULL, 25.00, 0, TRUE, 6),
(8,  'COFFEE', 'Caramel Macchiato', '焦糖玛奇朵',
     'Vanilla milk, espresso and a caramel drizzle', '香草牛奶、浓缩咖啡与焦糖淋酱',
     'caramel', NULL, 29.00, 30, FALSE, 7),
-- Signatures
(9,  'SIGNATURE', 'Coconut Latte', '生椰拿铁',
     'Espresso over fresh coconut milk, light and nutty', '浓缩咖啡遇上生榨椰浆，清爽椰香',
     'coconut', 'BEST_SELLER', 29.00, 80, TRUE, 1),
(10, 'SIGNATURE', 'Velvet Latte', '丝绒拿铁',
     'Ristretto with silky whole milk', '短萃浓缩搭配丝滑全脂奶',
     'velvet', 'NEW', 29.00, 50, TRUE, 2),
(11, 'SIGNATURE', 'Thick Milk Latte', '厚乳拿铁',
     'Extra-creamy milk for a rich, round cup', '浓郁厚乳，口感醇厚',
     'thick-milk', NULL, 30.00, 50, TRUE, 4),
(12, 'SIGNATURE', 'Coconut Cloud Latte', '椰云拿铁',
     'Iced latte under a cloud of coconut cream', '冰拿铁覆上一层椰云奶盖',
     'coconut-cloud', 'NEW', 32.00, 30, TRUE, 3),
-- Fruity coffee
(13, 'FRUIT', 'Orange Americano', '橙C美式',
     'Fresh orange juice topped with espresso', '鲜橙汁上层浮着浓缩咖啡',
     'orange', 'BEST_SELLER', 26.00, 50, TRUE, 1),
(14, 'FRUIT', 'Grapefruit Americano', '西柚美式',
     'Pink grapefruit and espresso, bright and bittersweet', '红西柚与浓缩咖啡，酸甜微苦',
     'grapefruit', NULL, 26.00, 50, TRUE, 2),
(15, 'FRUIT', 'Lemon Cold Brew', '柠檬冷萃',
     'Cold brew with slices of fresh lemon', '冷萃咖啡配新鲜柠檬片',
     'lemon', 'NEW', 27.00, 40, TRUE, 3),
-- Tea & matcha
(7,  'TEA', 'Matcha Latte', '抹茶拿铁',
     'Stone-ground matcha whisked into milk', '石磨抹茶融入鲜牛奶',
     'matcha', NULL, 30.00, 35, TRUE, 1),
(16, 'TEA', 'Jasmine Latte', '茉莉花香拿铁',
     'Jasmine tea notes with espresso and milk', '茉莉花茶香，融合浓缩与牛奶',
     'jasmine', 'NEW', 28.00, 40, TRUE, 2),
(17, 'TEA', 'Earl Grey Milk Tea', '伯爵奶茶',
     'Black tea with bergamot and milk', '佛手柑香气的红茶与牛奶',
     'earl-grey', NULL, 24.00, 50, TRUE, 3),
(18, 'TEA', 'Matcha Coconut', '抹茶生椰',
     'Matcha layered over fresh coconut milk', '抹茶与生榨椰浆分层',
     'matcha-coconut', NULL, 30.00, 30, TRUE, 4),
-- Non-coffee
(19, 'NON_COFFEE', 'Hot Chocolate', '热巧克力',
     'Dark chocolate melted into warm milk', '黑巧克力融入热牛奶',
     'chocolate', NULL, 24.00, 40, TRUE, 1),
(20, 'NON_COFFEE', 'Strawberry Milk', '草莓牛奶',
     'Strawberry purée with cold milk', '草莓果泥搭配冰牛奶',
     'strawberry', NULL, 22.00, 30, TRUE, 2),
(21, 'NON_COFFEE', 'Sparkling Lemonade', '气泡柠檬水',
     'Lemon, soda and a hint of mint', '柠檬、气泡水与一丝薄荷',
     'lemonade', NULL, 18.00, 40, TRUE, 3),
-- Bakery: no options
(22, 'BAKERY', 'Butter Croissant', '黄油可颂',
     'Flaky, baked this morning', '酥脆多层，当日烘焙',
     'croissant', NULL, 15.00, 20, TRUE, 1),
(23, 'BAKERY', 'Chocolate Muffin', '巧克力麦芬',
     'Soft muffin with dark chocolate chips', '松软麦芬，内含黑巧克力豆',
     'muffin', NULL, 14.00, 20, TRUE, 2),
(24, 'BAKERY', 'Ham & Cheese Sandwich', '火腿芝士三明治',
     'Toasted, with ham and cheddar', '烤吐司夹火腿与切达芝士',
     'sandwich', NULL, 22.00, 15, TRUE, 3),
(25, 'BAKERY', 'Cheesecake Slice', '芝士蛋糕',
     'Baked New York style cheesecake', '纽约风格烘烤芝士蛋糕',
     'cheesecake', 'NEW', 20.00, 12, TRUE, 4);

-- Seasonal items: on sale only while service-promo runs their season (here the 12 Days of Christmas).
-- Outside it they stay in the database but are hidden from the menu and refused at checkout.
INSERT INTO t_drink (id, category, name_en, name_zh, desc_en, desc_zh, image, tags, price, stock, on_sale, sort_order, season) VALUES
(26, 'SEASONAL', 'Gingerbread Latte', '姜饼拿铁',
     'Espresso, steamed milk, gingerbread syrup and a pinch of spice', '浓缩咖啡、热牛奶与姜饼糖浆，撒上一点香料',
     'gingerbread', 'NEW', 32.00, 40, TRUE, 1, 'CHRISTMAS'),
(27, 'SEASONAL', 'Peppermint Mocha', '薄荷摩卡',
     'Dark chocolate mocha with a cool peppermint finish', '黑巧克力摩卡，带清凉薄荷尾韵',
     'peppermint', 'NEW', 33.00, 40, TRUE, 2, 'CHRISTMAS'),
(28, 'SEASONAL', 'Chestnut Praline Latte', '栗子榛果拿铁',
     'Roasted chestnut and caramelised praline with espresso and milk', '烤栗子与焦糖榛果，配浓缩咖啡和牛奶',
     'chestnut', 'NEW', 34.00, 30, TRUE, 3, 'CHRISTMAS'),
(29, 'SEASONAL', 'Christmas Stollen', '圣诞史多伦',
     'German fruit bread with marzipan and a snow of icing sugar', '德式水果面包，内含杏仁膏，撒满糖霜',
     'stollen', 'NEW', 18.00, 20, TRUE, 4, 'CHRISTMAS');

-- Option sets used below:
--   SIZE  M,L (Medium)            TEMP  ICED,LESS_ICE,HOT  /  ICED,LESS_ICE (iced only)  /  HOT (hot only)
--   SUGAR NONE,LESS,STANDARD      MILK  WHOLE,OAT,COCONUT  /  WHOLE,OAT                 SHOT STANDARD,EXTRA
INSERT INTO t_drink_option (drink_id, group_code, value_codes, default_code) VALUES
-- 1 Latte
(1,  'SIZE', 'M,L', 'M'), (1, 'TEMP', 'ICED,LESS_ICE,HOT', 'ICED'), (1, 'SUGAR', 'NONE,LESS,STANDARD', 'NONE'),
(1,  'MILK', 'WHOLE,OAT,COCONUT', 'WHOLE'), (1, 'SHOT', 'STANDARD,EXTRA', 'STANDARD'),
-- 2 Flat White (one size)
(2,  'TEMP', 'ICED,LESS_ICE,HOT', 'HOT'), (2, 'MILK', 'WHOLE,OAT', 'WHOLE'), (2, 'SHOT', 'STANDARD,EXTRA', 'STANDARD'),
-- 3 Americano
(3,  'SIZE', 'M,L', 'M'), (3, 'TEMP', 'ICED,LESS_ICE,HOT', 'ICED'), (3, 'SUGAR', 'NONE,LESS,STANDARD', 'NONE'),
(3,  'SHOT', 'STANDARD,EXTRA', 'STANDARD'),
-- 4 Cappuccino (hot only)
(4,  'SIZE', 'M,L', 'M'), (4, 'TEMP', 'HOT', 'HOT'), (4, 'SUGAR', 'NONE,LESS,STANDARD', 'NONE'),
(4,  'MILK', 'WHOLE,OAT', 'WHOLE'), (4, 'SHOT', 'STANDARD,EXTRA', 'STANDARD'),
-- 5 Mocha
(5,  'SIZE', 'M,L', 'M'), (5, 'TEMP', 'ICED,LESS_ICE,HOT', 'ICED'), (5, 'SUGAR', 'LESS,STANDARD', 'STANDARD'),
(5,  'MILK', 'WHOLE,OAT', 'WHOLE'), (5, 'SHOT', 'STANDARD,EXTRA', 'STANDARD'),
-- 6 Cold Brew (iced only)
(6,  'SIZE', 'M,L', 'M'), (6, 'TEMP', 'ICED,LESS_ICE', 'ICED'), (6, 'SUGAR', 'NONE,LESS,STANDARD', 'NONE'),
-- 7 Matcha Latte
(7,  'SIZE', 'M,L', 'M'), (7, 'TEMP', 'ICED,LESS_ICE,HOT', 'ICED'), (7, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
(7,  'MILK', 'WHOLE,OAT,COCONUT', 'WHOLE'),
-- 8 Caramel Macchiato
(8,  'SIZE', 'M,L', 'M'), (8, 'TEMP', 'ICED,LESS_ICE,HOT', 'ICED'), (8, 'SUGAR', 'LESS,STANDARD', 'STANDARD'),
(8,  'MILK', 'WHOLE,OAT', 'WHOLE'), (8, 'SHOT', 'STANDARD,EXTRA', 'STANDARD'),
-- 9 Coconut Latte
(9,  'SIZE', 'M,L', 'M'), (9, 'TEMP', 'ICED,LESS_ICE,HOT', 'ICED'), (9, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
(9,  'SHOT', 'STANDARD,EXTRA', 'STANDARD'),
-- 10 Velvet Latte
(10, 'SIZE', 'M,L', 'M'), (10, 'TEMP', 'ICED,LESS_ICE,HOT', 'ICED'), (10, 'SUGAR', 'NONE,LESS,STANDARD', 'NONE'),
(10, 'SHOT', 'STANDARD,EXTRA', 'STANDARD'),
-- 11 Thick Milk Latte
(11, 'SIZE', 'M,L', 'M'), (11, 'TEMP', 'ICED,LESS_ICE,HOT', 'HOT'), (11, 'SUGAR', 'NONE,LESS,STANDARD', 'NONE'),
(11, 'SHOT', 'STANDARD,EXTRA', 'STANDARD'),
-- 12 Coconut Cloud Latte (iced only)
(12, 'SIZE', 'M,L', 'M'), (12, 'TEMP', 'ICED,LESS_ICE', 'ICED'), (12, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
(12, 'SHOT', 'STANDARD,EXTRA', 'STANDARD'),
-- 13 to 15 fruity coffee (iced only)
(13, 'SIZE', 'M,L', 'M'), (13, 'TEMP', 'ICED,LESS_ICE', 'ICED'), (13, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
(14, 'SIZE', 'M,L', 'M'), (14, 'TEMP', 'ICED,LESS_ICE', 'ICED'), (14, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
(15, 'SIZE', 'M,L', 'M'), (15, 'TEMP', 'ICED,LESS_ICE', 'ICED'), (15, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
-- 16 Jasmine Latte
(16, 'SIZE', 'M,L', 'M'), (16, 'TEMP', 'ICED,LESS_ICE,HOT', 'ICED'), (16, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
(16, 'MILK', 'WHOLE,OAT,COCONUT', 'WHOLE'), (16, 'SHOT', 'STANDARD,EXTRA', 'STANDARD'),
-- 17 Earl Grey Milk Tea
(17, 'SIZE', 'M,L', 'M'), (17, 'TEMP', 'ICED,LESS_ICE,HOT', 'HOT'), (17, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
(17, 'MILK', 'WHOLE,OAT', 'WHOLE'),
-- 18 Matcha Coconut (iced only)
(18, 'SIZE', 'M,L', 'M'), (18, 'TEMP', 'ICED,LESS_ICE', 'ICED'), (18, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
-- 19 Hot Chocolate (hot only)
(19, 'SIZE', 'M,L', 'M'), (19, 'TEMP', 'HOT', 'HOT'), (19, 'SUGAR', 'LESS,STANDARD', 'STANDARD'),
(19, 'MILK', 'WHOLE,OAT', 'WHOLE'),
-- 20 Strawberry Milk, 21 Sparkling Lemonade (iced only)
(20, 'SIZE', 'M,L', 'M'), (20, 'TEMP', 'ICED,LESS_ICE', 'ICED'), (20, 'SUGAR', 'LESS,STANDARD', 'STANDARD'),
(21, 'SIZE', 'M,L', 'M'), (21, 'TEMP', 'ICED,LESS_ICE', 'ICED'), (21, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
-- 26 to 28 Christmas drinks (29 Stollen has no options)
(26, 'SIZE', 'M,L', 'M'), (26, 'TEMP', 'ICED,LESS_ICE,HOT', 'HOT'), (26, 'SUGAR', 'LESS,STANDARD', 'STANDARD'),
(26, 'MILK', 'WHOLE,OAT,COCONUT', 'WHOLE'), (26, 'SHOT', 'STANDARD,EXTRA', 'STANDARD'),
(27, 'SIZE', 'M,L', 'M'), (27, 'TEMP', 'ICED,LESS_ICE,HOT', 'HOT'), (27, 'SUGAR', 'LESS,STANDARD', 'STANDARD'),
(27, 'MILK', 'WHOLE,OAT', 'WHOLE'), (27, 'SHOT', 'STANDARD,EXTRA', 'STANDARD'),
(28, 'SIZE', 'M,L', 'M'), (28, 'TEMP', 'ICED,LESS_ICE,HOT', 'HOT'), (28, 'SUGAR', 'LESS,STANDARD', 'STANDARD'),
(28, 'MILK', 'WHOLE,OAT', 'WHOLE'), (28, 'SHOT', 'STANDARD,EXTRA', 'STANDARD');
