-- Seed menu: 8 categories, 48 items all year + 4 seasonal, 8 option groups. Ids 1 to 8 keep their old
-- meaning for the demos: 1 Latte has only 3 left (concurrency target), 6 Cold Brew is sold out,
-- 8 Caramel Macchiato is off sale; 22 Butter Croissant has no options.
-- Option defaults are free, so an item's base price is the price with its default options.
-- Values whose code starts with NO_ mean "nothing added"; the front end leaves them off cup labels.

INSERT INTO t_category (code, name_en, name_zh, sort_order) VALUES
('SEASONAL',   'Seasonal specials', '季节限定', 0),
('SIGNATURE',  'Signatures',     '招牌推荐', 1),
('COFFEE',     'Classic coffee', '经典咖啡', 2),
('FRUIT',      'Fruity coffee',  '果味咖啡', 3),
('TEA',        'Tea & matcha',   '茶与抹茶', 4),
('NON_COFFEE', 'Non-coffee',     '非咖啡',   5),
('KIDS',       'Little ones',    '小朋友',   6),
('BAKERY',     'Bakery',         '烘焙轻食', 7);

INSERT INTO t_option_group (code, name_en, name_zh, sort_order) VALUES
('SIZE',    'Size',        '杯型', 1),
('TEMP',    'Temperature', '温度', 2),
('SUGAR',   'Sweetness',   '糖度', 3),
('MILK',    'Milk',        '奶基', 4),
('SHOT',    'Espresso',    '浓缩', 5),
('SYRUP',   'Flavour',     '风味', 6),
('TOPPING', 'Topping',     '顶料', 7),
('HEAT',    'Warming',     '加热', 8);

INSERT INTO t_option_value (group_code, code, name_en, name_zh, price_delta, sort_order) VALUES
('SIZE',    'M',           'Medium',           '中杯',       0.00, 1),
('SIZE',    'L',           'Large',            '大杯',       4.00, 2),
('SIZE',    'XL',          'Extra large',      '超大杯',     7.00, 3),
('TEMP',    'ICED',        'Iced',             '冰',         0.00, 1),
('TEMP',    'LESS_ICE',    'Less ice',         '少冰',       0.00, 2),
('TEMP',    'HOT',         'Hot',              '热',         0.00, 3),
('SUGAR',   'NONE',        'No added sugar',   '不另外加糖', 0.00, 1),
('SUGAR',   'LESS',        'Less sweet',       '少甜',       0.00, 2),
('SUGAR',   'STANDARD',    'Standard sweet',   '标准甜',     0.00, 3),
('MILK',    'WHOLE',       'Whole milk',       '全脂牛奶',   0.00, 1),
('MILK',    'SKIM',        'Skim milk',        '脱脂牛奶',   0.00, 2),
('MILK',    'OAT',         'Oat milk',         '燕麦奶',     3.00, 3),
('MILK',    'COCONUT',     'Coconut milk',     '椰奶',       3.00, 4),
('MILK',    'ALMOND',      'Almond milk',      '杏仁奶',     3.00, 5),
('SHOT',    'STANDARD',    'Regular espresso', '标准浓缩',   0.00, 1),
('SHOT',    'EXTRA',       'Extra shot',       '加浓',       5.00, 2),
('SHOT',    'DECAF',       'Decaf espresso',   '低因浓缩',   2.00, 3),
('SYRUP',   'NO_SYRUP',    'No flavour',       '不加风味',   0.00, 1),
('SYRUP',   'VANILLA',     'Vanilla',          '香草',       3.00, 2),
('SYRUP',   'CARAMEL',     'Caramel',          '焦糖',       3.00, 3),
('SYRUP',   'HAZELNUT',    'Hazelnut',         '榛果',       3.00, 4),
('SYRUP',   'OSMANTHUS',   'Osmanthus',        '桂花',       3.00, 5),
('TOPPING', 'NO_TOPPING',  'No topping',       '不加顶料',   0.00, 1),
('TOPPING', 'CREAM',       'Whipped cream',    '奶油顶',     3.00, 2),
('TOPPING', 'CHEESE_FOAM', 'Cheese foam',      '芝士奶盖',   5.00, 3),
('TOPPING', 'COCOA',       'Cocoa dusting',    '可可粉',     0.00, 4),
('TOPPING', 'CINNAMON',    'Cinnamon dusting', '肉桂粉',     0.00, 5),
('HEAT',    'NO_HEAT',     'As it is',         '常温',       0.00, 1),
('HEAT',    'WARM',        'Warmed',           '加热',       0.00, 2);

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
(30, 'COFFEE', 'Cortado', '可塔朵',
     'Equal parts espresso and warm milk, small and strong', '浓缩咖啡与等量热牛奶，小杯浓烈',
     'cortado', NULL, 26.00, 35, TRUE, 8),
(31, 'COFFEE', 'Spanish Latte', '西班牙拿铁',
     'Espresso, milk and a ribbon of condensed milk', '浓缩咖啡、牛奶与一抹炼乳',
     'spanish', 'NEW', 30.00, 40, TRUE, 9),
(32, 'COFFEE', 'Dirty Latte', '脏拿铁',
     'A hot ristretto poured over ice-cold milk; drink it while it is still layered', '热短萃浓缩倒入冰牛奶，趁分层时喝',
     'dirty', 'NEW', 31.00, 25, TRUE, 10),
(33, 'COFFEE', 'Affogato', '阿芙佳朵',
     'A scoop of vanilla ice cream drowned in hot espresso', '一球香草冰淇淋，浇上热浓缩咖啡',
     'affogato', NULL, 28.00, 20, TRUE, 11),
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
(34, 'SIGNATURE', 'Brown Sugar Oat Latte', '黑糖燕麦拿铁',
     'Brown sugar syrup, oat milk and espresso, with tiger stripes down the cup', '黑糖糖浆、燕麦奶与浓缩咖啡，杯壁挂着虎纹',
     'brown-sugar', 'BEST_SELLER', 31.00, 45, TRUE, 5),
(35, 'SIGNATURE', 'Osmanthus Oat Latte', '桂花燕麦拿铁',
     'Sweet osmanthus blossoms, oat milk and espresso', '桂花香甜，燕麦奶与浓缩咖啡',
     'osmanthus', 'NEW', 31.00, 35, TRUE, 6),
(36, 'SIGNATURE', 'Rose Latte', '玫瑰拿铁',
     'Rose petals steeped in milk, with espresso', '玫瑰花瓣浸入牛奶，配浓缩咖啡',
     'rose', NULL, 30.00, 30, TRUE, 7),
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
(37, 'FRUIT', 'Lychee Cold Brew', '荔枝冷萃',
     'Cold brew with lychee, floral and juicy', '冷萃咖啡与荔枝，花香多汁',
     'lychee', 'NEW', 28.00, 40, TRUE, 4),
(38, 'FRUIT', 'Peach Americano', '白桃美式',
     'White peach juice with an espresso float', '白桃果汁，上层浮着浓缩咖啡',
     'peach', NULL, 27.00, 45, TRUE, 5),
(39, 'FRUIT', 'Coconut Water Americano', '椰青美式',
     'Young coconut water and espresso, light and refreshing', '椰青水与浓缩咖啡，清爽解腻',
     'coconut-water', NULL, 26.00, 40, TRUE, 6),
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
(40, 'TEA', 'Hojicha Latte', '焙茶拿铁',
     'Roasted green tea with milk, toasty and low in caffeine', '烘焙绿茶与牛奶，焙香浓郁，咖啡因低',
     'hojicha', 'NEW', 29.00, 30, TRUE, 5),
(41, 'TEA', 'Peach Oolong Tea', '白桃乌龙茶',
     'Oolong tea with white peach, no milk', '乌龙茶与白桃，无奶清爽',
     'peach-oolong', NULL, 22.00, 50, TRUE, 6),
(42, 'TEA', 'Taro Milk Tea', '芋泥奶茶',
     'Mashed taro, black tea and milk, thick and creamy', '芋泥、红茶与牛奶，绵密顺滑',
     'taro', NULL, 26.00, 35, TRUE, 7),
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
(43, 'NON_COFFEE', 'Mango Smoothie', '芒果冰沙',
     'Ripe mango blended with ice', '熟芒果与冰块打成冰沙',
     'mango', 'NEW', 25.00, 30, TRUE, 4),
(44, 'NON_COFFEE', 'Blueberry Yogurt', '蓝莓酸奶',
     'Thick yogurt layered with blueberry jam', '浓稠酸奶与蓝莓果酱分层',
     'blueberry', NULL, 24.00, 25, TRUE, 5),
-- Bakery (22 Croissant and 25 Cheesecake have no options; some others can be warmed)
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
     'cheesecake', 'NEW', 20.00, 12, TRUE, 4),
(45, 'BAKERY', 'Tiramisu', '提拉米苏',
     'Espresso-soaked sponge, mascarpone and cocoa', '浓缩咖啡浸润的手指饼、马斯卡彭与可可粉',
     'tiramisu', 'NEW', 24.00, 12, TRUE, 5),
(46, 'BAKERY', 'Chocolate Chip Cookie', '巧克力曲奇',
     'Crisp edges, soft centre, dark chocolate chunks', '边缘酥脆、中心柔软，大块黑巧克力',
     'cookie', NULL, 10.00, 30, TRUE, 6),
(47, 'BAKERY', 'Cream Cheese Bagel', '奶酪贝果',
     'Chewy sesame bagel with cream cheese', '芝麻贝果抹上奶油奶酪，嚼劲十足',
     'bagel', NULL, 16.00, 18, TRUE, 7),
(48, 'BAKERY', 'Portuguese Egg Tart', '葡式蛋挞',
     'Flaky pastry around a caramelised custard', '酥皮包裹焦糖化的蛋奶馅',
     'egg-tart', 'BEST_SELLER', 9.00, 24, TRUE, 8),
-- Little ones: kid-sized, caffeine-free, served warm rather than hot (the Little Ones and Family Table offers)
(49, 'KIDS', 'Babyccino', '宝宝奇诺',
     'Warm frothed milk in a small cup, cocoa on top. No coffee', '小杯温热奶泡，撒上可可粉，不含咖啡',
     'babyccino', 'NEW', 8.00, 40, TRUE, 1),
(50, 'KIDS', 'Kids'' Hot Chocolate', '儿童热可可',
     'Milk chocolate, served warm, not hot', '牛奶巧克力，温热不烫口',
     'kids-chocolate', NULL, 12.00, 30, TRUE, 2),
(51, 'KIDS', 'Vanilla Milk Steamer', '香草暖奶',
     'Warm milk with a little vanilla', '温热牛奶，带一点香草',
     'steamer', NULL, 10.00, 30, TRUE, 3),
(52, 'KIDS', 'Apple Juice', '苹果汁',
     'Pressed apple juice in a kid-sized cup', '儿童杯鲜榨苹果汁',
     'apple-juice', NULL, 9.00, 30, TRUE, 4);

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

-- Option sets used below (the item's default is the last column):
--   SIZE  M,L / M,L,XL            TEMP  ICED,LESS_ICE,HOT / ICED,LESS_ICE (iced only) / HOT (hot only)
--   SUGAR NONE,LESS,STANDARD      MILK  WHOLE,SKIM,OAT,COCONUT,ALMOND or a subset
--   SHOT  STANDARD,EXTRA,DECAF    SYRUP NO_SYRUP + flavours     TOPPING NO_TOPPING + toppings
--   HEAT  NO_HEAT,WARM (bakery)
INSERT INTO t_drink_option (drink_id, group_code, value_codes, default_code) VALUES
-- 1 Latte (no topping: tests check that)
(1,  'SIZE', 'M,L,XL', 'M'), (1, 'TEMP', 'ICED,LESS_ICE,HOT', 'ICED'), (1, 'SUGAR', 'NONE,LESS,STANDARD', 'NONE'),
(1,  'MILK', 'WHOLE,SKIM,OAT,COCONUT,ALMOND', 'WHOLE'), (1, 'SHOT', 'STANDARD,EXTRA,DECAF', 'STANDARD'),
(1,  'SYRUP', 'NO_SYRUP,VANILLA,CARAMEL,HAZELNUT,OSMANTHUS', 'NO_SYRUP'),
-- 2 Flat White (one size)
(2,  'TEMP', 'ICED,LESS_ICE,HOT', 'HOT'), (2, 'MILK', 'WHOLE,SKIM,OAT,ALMOND', 'WHOLE'), (2, 'SHOT', 'STANDARD,EXTRA,DECAF', 'STANDARD'),
-- 3 Americano
(3,  'SIZE', 'M,L,XL', 'M'), (3, 'TEMP', 'ICED,LESS_ICE,HOT', 'ICED'), (3, 'SUGAR', 'NONE,LESS,STANDARD', 'NONE'),
(3,  'SHOT', 'STANDARD,EXTRA,DECAF', 'STANDARD'), (3, 'SYRUP', 'NO_SYRUP,VANILLA,CARAMEL,HAZELNUT', 'NO_SYRUP'),
-- 4 Cappuccino (hot only, two sizes)
(4,  'SIZE', 'M,L', 'M'), (4, 'TEMP', 'HOT', 'HOT'), (4, 'SUGAR', 'NONE,LESS,STANDARD', 'NONE'),
(4,  'MILK', 'WHOLE,SKIM,OAT,ALMOND', 'WHOLE'), (4, 'SHOT', 'STANDARD,EXTRA,DECAF', 'STANDARD'),
(4,  'TOPPING', 'NO_TOPPING,COCOA,CINNAMON', 'NO_TOPPING'),
-- 5 Mocha
(5,  'SIZE', 'M,L', 'M'), (5, 'TEMP', 'ICED,LESS_ICE,HOT', 'ICED'), (5, 'SUGAR', 'LESS,STANDARD', 'STANDARD'),
(5,  'MILK', 'WHOLE,OAT,ALMOND', 'WHOLE'), (5, 'SHOT', 'STANDARD,EXTRA,DECAF', 'STANDARD'),
(5,  'TOPPING', 'NO_TOPPING,CREAM,COCOA', 'NO_TOPPING'),
-- 6 Cold Brew (iced only)
(6,  'SIZE', 'M,L,XL', 'M'), (6, 'TEMP', 'ICED,LESS_ICE', 'ICED'), (6, 'SUGAR', 'NONE,LESS,STANDARD', 'NONE'),
(6,  'SYRUP', 'NO_SYRUP,VANILLA,CARAMEL', 'NO_SYRUP'), (6, 'TOPPING', 'NO_TOPPING,CHEESE_FOAM', 'NO_TOPPING'),
-- 7 Matcha Latte
(7,  'SIZE', 'M,L', 'M'), (7, 'TEMP', 'ICED,LESS_ICE,HOT', 'ICED'), (7, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
(7,  'MILK', 'WHOLE,SKIM,OAT,COCONUT,ALMOND', 'WHOLE'), (7, 'TOPPING', 'NO_TOPPING,CREAM,CHEESE_FOAM', 'NO_TOPPING'),
-- 8 Caramel Macchiato (off sale)
(8,  'SIZE', 'M,L', 'M'), (8, 'TEMP', 'ICED,LESS_ICE,HOT', 'ICED'), (8, 'SUGAR', 'LESS,STANDARD', 'STANDARD'),
(8,  'MILK', 'WHOLE,OAT', 'WHOLE'), (8, 'SHOT', 'STANDARD,EXTRA', 'STANDARD'),
-- 9 Coconut Latte
(9,  'SIZE', 'M,L,XL', 'M'), (9, 'TEMP', 'ICED,LESS_ICE,HOT', 'ICED'), (9, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
(9,  'SHOT', 'STANDARD,EXTRA,DECAF', 'STANDARD'), (9, 'SYRUP', 'NO_SYRUP,VANILLA,HAZELNUT', 'NO_SYRUP'),
-- 10 Velvet Latte
(10, 'SIZE', 'M,L', 'M'), (10, 'TEMP', 'ICED,LESS_ICE,HOT', 'ICED'), (10, 'SUGAR', 'NONE,LESS,STANDARD', 'NONE'),
(10, 'SHOT', 'STANDARD,EXTRA,DECAF', 'STANDARD'), (10, 'SYRUP', 'NO_SYRUP,VANILLA,CARAMEL,HAZELNUT', 'NO_SYRUP'),
-- 11 Thick Milk Latte
(11, 'SIZE', 'M,L', 'M'), (11, 'TEMP', 'ICED,LESS_ICE,HOT', 'HOT'), (11, 'SUGAR', 'NONE,LESS,STANDARD', 'NONE'),
(11, 'SHOT', 'STANDARD,EXTRA,DECAF', 'STANDARD'), (11, 'SYRUP', 'NO_SYRUP,CARAMEL,HAZELNUT', 'NO_SYRUP'),
-- 12 Coconut Cloud Latte (iced only)
(12, 'SIZE', 'M,L', 'M'), (12, 'TEMP', 'ICED,LESS_ICE', 'ICED'), (12, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
(12, 'SHOT', 'STANDARD,EXTRA,DECAF', 'STANDARD'),
-- 13 to 15 fruity coffee (iced only)
(13, 'SIZE', 'M,L,XL', 'M'), (13, 'TEMP', 'ICED,LESS_ICE', 'ICED'), (13, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
(14, 'SIZE', 'M,L', 'M'), (14, 'TEMP', 'ICED,LESS_ICE', 'ICED'), (14, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
(15, 'SIZE', 'M,L', 'M'), (15, 'TEMP', 'ICED,LESS_ICE', 'ICED'), (15, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
-- 16 Jasmine Latte
(16, 'SIZE', 'M,L', 'M'), (16, 'TEMP', 'ICED,LESS_ICE,HOT', 'ICED'), (16, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
(16, 'MILK', 'WHOLE,SKIM,OAT,COCONUT,ALMOND', 'WHOLE'), (16, 'SHOT', 'STANDARD,EXTRA,DECAF', 'STANDARD'),
(16, 'SYRUP', 'NO_SYRUP,VANILLA,OSMANTHUS', 'NO_SYRUP'),
-- 17 Earl Grey Milk Tea
(17, 'SIZE', 'M,L', 'M'), (17, 'TEMP', 'ICED,LESS_ICE,HOT', 'HOT'), (17, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
(17, 'MILK', 'WHOLE,SKIM,OAT,ALMOND', 'WHOLE'), (17, 'SYRUP', 'NO_SYRUP,VANILLA,CARAMEL', 'NO_SYRUP'),
(17, 'TOPPING', 'NO_TOPPING,CREAM,CHEESE_FOAM', 'NO_TOPPING'),
-- 18 Matcha Coconut (iced only)
(18, 'SIZE', 'M,L', 'M'), (18, 'TEMP', 'ICED,LESS_ICE', 'ICED'), (18, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
(18, 'TOPPING', 'NO_TOPPING,CHEESE_FOAM', 'NO_TOPPING'),
-- 19 Hot Chocolate (hot only)
(19, 'SIZE', 'M,L', 'M'), (19, 'TEMP', 'HOT', 'HOT'), (19, 'SUGAR', 'LESS,STANDARD', 'STANDARD'),
(19, 'MILK', 'WHOLE,SKIM,OAT,ALMOND', 'WHOLE'), (19, 'SYRUP', 'NO_SYRUP,VANILLA,HAZELNUT', 'NO_SYRUP'),
(19, 'TOPPING', 'NO_TOPPING,CREAM,CINNAMON', 'NO_TOPPING'),
-- 20 Strawberry Milk, 21 Sparkling Lemonade (iced only)
(20, 'SIZE', 'M,L', 'M'), (20, 'TEMP', 'ICED,LESS_ICE', 'ICED'), (20, 'SUGAR', 'LESS,STANDARD', 'STANDARD'),
(20, 'MILK', 'WHOLE,SKIM,OAT', 'WHOLE'), (20, 'TOPPING', 'NO_TOPPING,CREAM,CHEESE_FOAM', 'NO_TOPPING'),
(21, 'SIZE', 'M,L,XL', 'M'), (21, 'TEMP', 'ICED,LESS_ICE', 'ICED'), (21, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
-- 23 Muffin, 24 Sandwich: can be warmed (22 Croissant and 25 Cheesecake have no options)
(23, 'HEAT', 'NO_HEAT,WARM', 'NO_HEAT'),
(24, 'HEAT', 'NO_HEAT,WARM', 'WARM'),
-- 26 to 28 Christmas drinks (29 Stollen has no options)
(26, 'SIZE', 'M,L', 'M'), (26, 'TEMP', 'ICED,LESS_ICE,HOT', 'HOT'), (26, 'SUGAR', 'LESS,STANDARD', 'STANDARD'),
(26, 'MILK', 'WHOLE,OAT,COCONUT', 'WHOLE'), (26, 'SHOT', 'STANDARD,EXTRA,DECAF', 'STANDARD'),
(26, 'TOPPING', 'NO_TOPPING,CREAM,CINNAMON', 'NO_TOPPING'),
(27, 'SIZE', 'M,L', 'M'), (27, 'TEMP', 'ICED,LESS_ICE,HOT', 'HOT'), (27, 'SUGAR', 'LESS,STANDARD', 'STANDARD'),
(27, 'MILK', 'WHOLE,OAT', 'WHOLE'), (27, 'SHOT', 'STANDARD,EXTRA,DECAF', 'STANDARD'),
(27, 'TOPPING', 'NO_TOPPING,CREAM,COCOA', 'NO_TOPPING'),
(28, 'SIZE', 'M,L', 'M'), (28, 'TEMP', 'ICED,LESS_ICE,HOT', 'HOT'), (28, 'SUGAR', 'LESS,STANDARD', 'STANDARD'),
(28, 'MILK', 'WHOLE,OAT', 'WHOLE'), (28, 'SHOT', 'STANDARD,EXTRA', 'STANDARD'),
-- 30 Cortado (one size)
(30, 'TEMP', 'ICED,HOT', 'HOT'), (30, 'MILK', 'WHOLE,SKIM,OAT,ALMOND', 'WHOLE'), (30, 'SHOT', 'STANDARD,EXTRA,DECAF', 'STANDARD'),
-- 31 Spanish Latte
(31, 'SIZE', 'M,L,XL', 'M'), (31, 'TEMP', 'ICED,LESS_ICE,HOT', 'ICED'), (31, 'SUGAR', 'LESS,STANDARD', 'STANDARD'),
(31, 'MILK', 'WHOLE,OAT', 'WHOLE'), (31, 'SHOT', 'STANDARD,EXTRA,DECAF', 'STANDARD'),
-- 32 Dirty Latte (iced only, one size)
(32, 'TEMP', 'ICED', 'ICED'), (32, 'MILK', 'WHOLE,OAT', 'WHOLE'), (32, 'SHOT', 'STANDARD,EXTRA', 'STANDARD'),
-- 33 Affogato
(33, 'SHOT', 'STANDARD,EXTRA,DECAF', 'STANDARD'), (33, 'TOPPING', 'NO_TOPPING,COCOA,CINNAMON', 'NO_TOPPING'),
-- 34 Brown Sugar Oat Latte (oat milk is the recipe)
(34, 'SIZE', 'M,L,XL', 'M'), (34, 'TEMP', 'ICED,LESS_ICE,HOT', 'ICED'), (34, 'SUGAR', 'LESS,STANDARD', 'STANDARD'),
(34, 'SHOT', 'STANDARD,EXTRA,DECAF', 'STANDARD'), (34, 'TOPPING', 'NO_TOPPING,CHEESE_FOAM', 'NO_TOPPING'),
-- 35 Osmanthus Oat Latte
(35, 'SIZE', 'M,L', 'M'), (35, 'TEMP', 'ICED,LESS_ICE,HOT', 'ICED'), (35, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
(35, 'SHOT', 'STANDARD,EXTRA,DECAF', 'STANDARD'),
-- 36 Rose Latte
(36, 'SIZE', 'M,L', 'M'), (36, 'TEMP', 'ICED,LESS_ICE,HOT', 'HOT'), (36, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
(36, 'MILK', 'WHOLE,OAT,ALMOND', 'WHOLE'), (36, 'SHOT', 'STANDARD,EXTRA', 'STANDARD'),
-- 37 to 39 fruity coffee (iced only)
(37, 'SIZE', 'M,L,XL', 'M'), (37, 'TEMP', 'ICED,LESS_ICE', 'ICED'), (37, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
(38, 'SIZE', 'M,L,XL', 'M'), (38, 'TEMP', 'ICED,LESS_ICE', 'ICED'), (38, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
(39, 'SIZE', 'M,L,XL', 'M'), (39, 'TEMP', 'ICED,LESS_ICE', 'ICED'), (39, 'SUGAR', 'NONE,LESS', 'NONE'),
-- 40 Hojicha Latte
(40, 'SIZE', 'M,L', 'M'), (40, 'TEMP', 'ICED,LESS_ICE,HOT', 'HOT'), (40, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
(40, 'MILK', 'WHOLE,SKIM,OAT,ALMOND', 'WHOLE'), (40, 'TOPPING', 'NO_TOPPING,CREAM,CHEESE_FOAM', 'NO_TOPPING'),
-- 41 Peach Oolong Tea (no milk)
(41, 'SIZE', 'M,L,XL', 'M'), (41, 'TEMP', 'ICED,LESS_ICE,HOT', 'ICED'), (41, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
(41, 'TOPPING', 'NO_TOPPING,CHEESE_FOAM', 'NO_TOPPING'),
-- 42 Taro Milk Tea
(42, 'SIZE', 'M,L', 'M'), (42, 'TEMP', 'ICED,LESS_ICE,HOT', 'ICED'), (42, 'SUGAR', 'LESS,STANDARD', 'LESS'),
(42, 'MILK', 'WHOLE,OAT', 'WHOLE'), (42, 'TOPPING', 'NO_TOPPING,CREAM,CHEESE_FOAM', 'NO_TOPPING'),
-- 43 Mango Smoothie, 44 Blueberry Yogurt (cold only)
(43, 'SIZE', 'M,L', 'M'), (43, 'TEMP', 'ICED', 'ICED'), (43, 'SUGAR', 'NONE,LESS,STANDARD', 'LESS'),
(43, 'TOPPING', 'NO_TOPPING,CREAM', 'NO_TOPPING'),
(44, 'SIZE', 'M,L', 'M'), (44, 'TEMP', 'ICED', 'ICED'), (44, 'SUGAR', 'LESS,STANDARD', 'LESS'),
-- 46 Cookie, 47 Bagel, 48 Egg Tart: can be warmed (45 Tiramisu is served cold)
(46, 'HEAT', 'NO_HEAT,WARM', 'NO_HEAT'),
(47, 'HEAT', 'NO_HEAT,WARM', 'WARM'),
(48, 'HEAT', 'NO_HEAT,WARM', 'WARM'),
-- 49 to 51 kids' drinks (52 Apple Juice has no options)
(49, 'MILK', 'WHOLE,OAT,ALMOND', 'WHOLE'), (49, 'TOPPING', 'COCOA,CINNAMON,NO_TOPPING', 'COCOA'),
(50, 'MILK', 'WHOLE,OAT', 'WHOLE'), (50, 'TOPPING', 'NO_TOPPING,CREAM', 'NO_TOPPING'),
(51, 'MILK', 'WHOLE,OAT,ALMOND', 'WHOLE');
