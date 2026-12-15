-- Stage 2 "dataset B": a multi-venue platform (docs/05-stage-2-plan.md §6). All figures are ASSUMPTIONS.
--
-- Deterministic: pure arithmetic, no random(). Dates are anchored to the current UTC day, so the
-- shape is identical on every run. Run after loadtest/data/reset.sql (identity restarted, so
-- event id = n, venue id = n, performer id = n).
--
--   venues       200, in 25 cities (name 'Venue n', city 'City 1'..'City 25')
--   performers   5,000
--   events       20,000: 100 per venue; for each venue half are past, half upcoming, spread over
--                1..180 days either side of today (never "today": its status would depend on the
--                time of day the seed runs). So 10,000 upcoming events platform-wide.
--   tiers        1..3 per event (1 + event_id % 3): Standing, Seated (x1.5 price, x0.5 capacity),
--                VIP (x4 price, x0.1 capacity, at least 10). Base capacity cycles 50 / 100 / 200;
--                base price 15..35 EUR.
--   performers   1..4 per event (1 + event_id % 4), distinct within an event, billing order 0..3
--   fill         past events 85 %; upcoming falls linearly from 70 % (soonest) to 5 % (180 days out)
--   quantity     per booking cycles 1,2,2,3,1,2,4,2,3,2 (mean 2.2) => about 0.9 M bookings
--   categories   12 ('Category 1'..'Category 12'); event e is in category 1 + e % 12
--   customers    1,000 ('customer<k>@example.com', all with the password given as psql variable pw,
--                hashed with BCrypt here, in the database). Booking n belongs to customer 1 + (n-1) % 1000,
--                so k6 can work out who owns any booking it looks up.
--   reference    10 characters: n written in base 32 with the booking-reference alphabet
--                (0123456789ABCDEFGHJKMNPQRSTVWXYZ), zero-padded. Unique by construction, and k6
--                can recompute any seeded reference from n. (Dataset A's md5 prefix would collide
--                at this size.)

-- Run with:  psql -v pw=<the load-test password> ...  (loadtest/run.sh does)
create extension if not exists pgcrypto;

-- Categories -----------------------------------------------------------------------------------
insert into category (name, created_at)
select 'Category ' || n, now() - interval '400 days'
from generate_series(1, 12) as n
order by n;

-- Customers: one shared password, hashed once (the hash is salted, so computed once and reused) --
with hash as (
    select '{bcrypt}' || crypt(:'pw', gen_salt('bf', 10)) as value
)
insert into customer (email, name, password_hash, created_at)
select 'customer' || n || '@example.com', 'Customer ' || n, hash.value, now() - interval '400 days'
from generate_series(1, 1000) as n, hash
order by n;

-- Venues ---------------------------------------------------------------------------------------
insert into venue (name, city, created_at)
select 'Venue ' || n, 'City ' || (1 + n % 25), now() - interval '400 days'
from generate_series(1, 200) as n
order by n;

-- Performers -----------------------------------------------------------------------------------
insert into performer (name, created_at)
select 'Performer ' || n, now() - interval '400 days'
from generate_series(1, 5000) as n
order by n;

-- Events: 100 per venue. k = position within the venue (0..99); k < 50 past, k >= 50 upcoming ---
with anchor as (
    select date_trunc('day', now() at time zone 'UTC') at time zone 'UTC' as day
),
numbered as (
    select e as event_id,
           1 + (e - 1) % 200 as venue_id,
           (e - 1) / 200 as k
    from generate_series(1, 20000) as e
)
insert into event (venue_id, category_id, name, description, starts_at, created_at, updated_at)
select n.venue_id,
       1 + n.event_id % 12,
       'Event ' || n.event_id,
       'Platform dataset event #' || n.event_id,
       anchor.day
         + (case when n.k < 50 then -1 else 1 end) * (1 + (n.k % 50) * 179 / 49) * interval '1 day'
         + (14 + n.venue_id % 6) * interval '1 hour',
       anchor.day - interval '200 days',
       anchor.day - interval '200 days'
from numbered n, anchor
order by n.event_id;

-- Tiers ----------------------------------------------------------------------------------------
insert into price_tier (event_id, name, price_amount, price_currency, capacity, tickets_booked, sort_order)
select e.id,
       (array['Standing', 'Seated', 'VIP'])[t + 1],
       round((15 + (e.id % 5) * 5) * (array[1.0, 1.5, 4.0])[t + 1], 2),
       'EUR',
       greatest(10, round((array[50, 100, 200])[1 + e.id % 3] * (array[1.0, 0.5, 0.1])[t + 1])::int),
       0,
       t
from event e, generate_series(0, 2) as t
where t < 1 + e.id % 3
order by e.id, t;

-- Performers on each bill ----------------------------------------------------------------------
insert into event_performer (event_id, performer_id, billing_order)
select e.id, 1 + ((e.id * 7 + i * 131) % 5000), i
from event e, generate_series(0, 3) as i
where i < 1 + e.id % 4
order by e.id, i;

-- Bookings -------------------------------------------------------------------------------------
with targets as (
    select e.id,
           t.id as tier_id,
           t.price_amount,
           t.price_currency,
           e.starts_at,
           floor(t.capacity * case
               when e.starts_at < now() then 0.85
               else 0.70 - 0.65 * least(1.0, extract(epoch from (e.starts_at - now())) / (180 * 86400.0))
           end)::int as target_tickets
    from event e
    join price_tier t on t.event_id = e.id
),
candidates as (
    select t.*,
           j,
           (array[1, 2, 2, 3, 1, 2, 4, 2, 3, 2])[1 + j % 10] as quantity
    from targets t, generate_series(1, t.target_tickets) as j
),
cumulative as (
    select c.*, sum(quantity) over (partition by tier_id order by j) as running_tickets
    from candidates c
),
kept as (
    select k.*, row_number() over (order by tier_id, j) as n
    from cumulative k
    where running_tickets <= target_tickets
)
insert into booking (reference, event_id, price_tier_id, customer_id, customer_name, customer_email, quantity,
                     unit_price_amount, unit_price_currency, created_at)
select (select string_agg(substr('0123456789ABCDEFGHJKMNPQRSTVWXYZ', 1 + ((n >> (5 * p)) & 31)::int, 1), '' order by p desc)
        from generate_series(0, 9) as p),
       id,
       tier_id,
       1 + (n - 1) % 1000,
       'Customer ' || (1 + (n - 1) % 1000),
       'customer' || (1 + (n - 1) % 1000) || '@example.com',
       quantity,
       price_amount,
       price_currency,
       least(starts_at, date_trunc('day', now())) - (1 + j % 30) * interval '1 day'
from kept
order by n;

update price_tier t
set tickets_booked = b.total
from (select price_tier_id, sum(quantity)::int as total from booking group by price_tier_id) b
where b.price_tier_id = t.id;
