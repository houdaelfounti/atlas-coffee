-- 8 drinks. Latte has M and L variants.
-- id=1 (Latte M) has only 3 cups -> concurrency test target.
-- id=6 (Cold Brew M) is sold out (stock 0).
-- id=8 (Caramel Macchiato M) is off sale.
INSERT INTO t_drink (id, name, description, category, size, price, stock, on_sale) VALUES
(1, 'Latte',              'Smooth espresso with steamed milk',        'Classic',   'M', 28.00,  3, TRUE),
(2, 'Latte',              'Smooth espresso with steamed milk',        'Classic',   'L', 32.00, 50, TRUE),
(3, 'Americano',          'Rich espresso diluted with hot water',     'Classic',   'M', 22.00, 60, TRUE),
(4, 'Cappuccino',         'Espresso with foamed milk',                'Classic',   'M', 26.00, 40, TRUE),
(5, 'Mocha',              'Espresso, chocolate and steamed milk',     'Classic',   'M', 30.00, 45, TRUE),
(6, 'Cold Brew',          'Slow-steeped cold coffee',                 'Cold',      'M', 25.00,  0, TRUE),
(7, 'Matcha Latte',       'Premium matcha with steamed milk',         'Tea',       'M', 30.00, 35, TRUE),
(8, 'Caramel Macchiato',  'Espresso with caramel and milk foam',      'Classic',   'M', 29.00, 30, FALSE);
