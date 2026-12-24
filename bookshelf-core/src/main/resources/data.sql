insert into book (isbn, title, author, price_cents, stock) values
  ('978-0001', 'The Patient Cache',      'Mira Holt',   2999, 12),
  ('978-0002', 'Notes on Latency',       'Mira Holt',   1999,  4),
  ('978-0003', 'Keys and Values',        'Jonas Pryce', 3499, 30),
  ('978-0004', 'The Expiry Date',        'Jonas Pryce', 2499,  0),
  ('978-0005', 'Stale but Not Forgotten','Ada Lindqvist', 1599, 8);

-- 1,000 generated titles so that load tests have a long tail
insert into book (isbn, title, author, price_cents, stock)
select '979-' || lpad(cast(x as varchar), 4, '0'), 'Generated Title ' || x, 'Author ' || mod(x, 50), 1000 + x, mod(x, 20)
from system_range(1, 1000);
