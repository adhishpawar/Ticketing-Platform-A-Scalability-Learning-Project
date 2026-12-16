-- Stage 3 "dataset C": search, filtering and history at scale (docs/06-stage-3-plan.md §6).
-- All figures are ASSUMPTIONS.
--
-- Deterministic: pure arithmetic, no random(). Dates are anchored to the current UTC day. Run after
-- loadtest/data/reset.sql. Parameters (psql variables):
--
--   pw         the password every customer signs in with (hashed with BCrypt here)
--   scale      fraction of the full size: 1 = about 10 M bookings, 0.1 = about 1 M (a test of the seed)
--   customers  number of customers: 500000 at scale 1, 50000 at scale 0.1
--
--   psql -v pw=... -v scale=1 -v customers=500000 < seed-stage3.sql
--
-- Shape (same venues, performers and events as dataset B, plus the Stage 3 additions):
--   venues       200, in 40 cities ('City 1'..'City 40')
--   categories   12; event e is in category 1 + e % 12
--   events       20,000: 100 per venue; half past (1..1095 days ago, i.e. three years), half upcoming
--                (1..180 days ahead, so 10,000 upcoming platform-wide, as in dataset B)
--   tiers        1..3 per event; base capacity cycles 600 / 1200 / 2400 (times scale); Seated x1.5
--                price and x0.5 capacity, VIP x4 price and x0.1 capacity
--   fill         past events 85 %; upcoming falls linearly from 70 % (soonest) to 5 % (180 days out)
--   bookings     per tier: floor(target tickets / 2.2) - 10, quantities cycling 1,2,2,3,1,2,4,2,3,2
--                (any 10 in a row sum to 22, so a tier never exceeds its target and never its capacity)
--   customers    'customer<k>@example.com', one shared password
--   ownership    booking n belongs to customer owner(n), a skewed formula k6 recomputes exactly:
--                  h = (n * 48271) mod 2147483647          (integers only, so SQL and JS agree)
--                  if h mod 100 < 60:  owner = 1 + ((h div 100) mod (customers div 20))   hot 5 %
--                  else:               owner = 1 + ((h div 100) mod customers)
--                60 % of bookings go to the 5 % "hot" customers (plus their share of the rest)
--   created_at   1..60 days before the event (or before today for upcoming events), minute-spread,
--                so a realistic share of bookings falls in the last 30 days (the popularity window)
--   reference    10 characters: n in base 32 with the booking-reference alphabet, zero-padded

create extension if not exists pgcrypto;

-- Categories -----------------------------------------------------------------------------------
insert into category (name, created_at)
select 'Category ' || n, now() - interval '1200 days'
from generate_series(1, 12) as n
order by n;

-- Customers: one shared password, hashed once ---------------------------------------------------
with hash as (
    select '{bcrypt}' || crypt(:'pw', gen_salt('bf', 10)) as value
)
insert into customer (email, name, password_hash, created_at)
select 'customer' || n || '@example.com', 'Customer ' || n, hash.value, now() - interval '1200 days'
from generate_series(1, :customers) as n, hash
order by n;

-- Venues, performers ---------------------------------------------------------------------------
insert into venue (name, city, created_at)
select 'Venue ' || n, 'City ' || (1 + n % 40), now() - interval '1200 days'
from generate_series(1, 200) as n
order by n;

insert into performer (name, created_at)
select 'Performer ' || n, now() - interval '1200 days'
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
         + (case when n.k < 50 then -1 else 1 end)
           * (1 + (n.k % 50) * (case when n.k < 50 then 1094 else 179 end) / 49) * interval '1 day'
         + (14 + n.venue_id % 6) * interval '1 hour',
       anchor.day - interval '1200 days',
       anchor.day - interval '1200 days'
from numbered n, anchor
order by n.event_id;

-- Tiers ----------------------------------------------------------------------------------------
insert into price_tier (event_id, name, price_amount, price_currency, capacity, tickets_booked, sort_order)
select e.id,
       (array['Standing', 'Seated', 'VIP'])[t + 1],
       round((15 + (e.id % 5) * 5) * (array[1.0, 1.5, 4.0])[t + 1], 2),
       'EUR',
       greatest(10, round((array[600, 1200, 2400])[1 + e.id % 3] * (array[1.0, 0.5, 0.1])[t + 1] * :scale)::int),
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
create function pg_temp.reference(n bigint) returns text language sql immutable as $$
    select substr(a, 1 + ((n >> 45) & 31)::int, 1) || substr(a, 1 + ((n >> 40) & 31)::int, 1)
        || substr(a, 1 + ((n >> 35) & 31)::int, 1) || substr(a, 1 + ((n >> 30) & 31)::int, 1)
        || substr(a, 1 + ((n >> 25) & 31)::int, 1) || substr(a, 1 + ((n >> 20) & 31)::int, 1)
        || substr(a, 1 + ((n >> 15) & 31)::int, 1) || substr(a, 1 + ((n >> 10) & 31)::int, 1)
        || substr(a, 1 + ((n >> 5) & 31)::int, 1) || substr(a, 1 + (n & 31)::int, 1)
    from (select '0123456789ABCDEFGHJKMNPQRSTVWXYZ'::text as a) alphabet
$$;

with anchor as (
    select date_trunc('day', now() at time zone 'UTC') at time zone 'UTC' as day
),
targets as (
    select t.id as tier_id,
           t.event_id,
           t.price_amount,
           t.price_currency,
           e.starts_at,
           floor(t.capacity * case
               when e.starts_at < anchor.day then 0.85
               else 0.70 - 0.65 * least(1.0, extract(epoch from (e.starts_at - anchor.day)) / (180 * 86400.0))
           end)::int as target_tickets
    from price_tier t
    join event e on e.id = t.event_id
    cross join anchor
),
sized as (
    select targets.*, greatest(0, floor(target_tickets / 2.2)::int - 10) as bookings
    from targets
),
placed as (
    -- Bookings before this tier's, so booking numbers run 1..N without a global sort.
    select sized.*,
           coalesce(sum(bookings) over (order by tier_id rows between unbounded preceding and 1 preceding), 0) as before
    from sized
),
numbered as (
    select p.*, j, p.before + j as n,
           (array[1, 2, 2, 3, 1, 2, 4, 2, 3, 2])[1 + j % 10] as quantity,
           ((p.before + j) * 48271) % 2147483647 as h
    from placed p, generate_series(1, p.bookings) as j
),
owned as (
    select numbered.*,
           1 + case when h % 100 < 60 then (h / 100) % (:customers / 20) else (h / 100) % :customers end as owner
    from numbered
)
insert into booking (reference, event_id, price_tier_id, customer_id, customer_name, customer_email, quantity,
                     unit_price_amount, unit_price_currency, created_at)
select pg_temp.reference(n),
       event_id,
       tier_id,
       owner,
       'Customer ' || owner,
       'customer' || owner || '@example.com',
       quantity,
       price_amount,
       price_currency,
       least(starts_at, (select day from (select date_trunc('day', now() at time zone 'UTC') at time zone 'UTC' as day) a)) - (1 + j % 60) * interval '1 day' - (n % 1440) * interval '1 minute'
from owned;

update price_tier t
set tickets_booked = b.total
from (select price_tier_id, sum(quantity)::int as total from booking group by price_tier_id) b
where b.price_tier_id = t.id;
