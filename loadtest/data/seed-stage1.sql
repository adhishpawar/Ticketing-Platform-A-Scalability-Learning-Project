-- Stage 1 baseline dataset: about a year of one venue's operation (docs/02-stage-1-plan.md §11).
--
-- Deterministic: pure arithmetic, no random(). Dates are anchored to the current UTC day, so
-- the shape is identical on every run even though calendar dates shift.
--
--   events    360: n = 1..180 in the past (one per day), n = 181..360 upcoming (one per day)
--   capacity  cycles 200 / 400 / 800
--   price     15, 20, 25, 30, 35 EUR (cycles)
--   fill      past events 85 %; upcoming falls linearly from 70 % (tomorrow) to 5 % (180 days out)
--   quantity  per booking cycles 1,2,2,3,1,2,4,2,3,2 (mean 2.2)
--   reference upper(substr(md5('seed-' || n), 1, 10)): hex is a subset of the reference alphabet,
--             so k6 can recompute any seeded reference from n

with anchor as (
    select date_trunc('day', now() at time zone 'UTC') at time zone 'UTC' as day
)
insert into event (name, description, starts_at, capacity, tickets_booked,
                   ticket_price_amount, ticket_price_currency, created_at, updated_at)
select 'Seed event ' || n,
       'Baseline dataset event #' || n,
       -- past: day-180 .. yesterday; upcoming: tomorrow .. day+180 (never "today", whose
       -- past/upcoming status would depend on the time of day the seed runs)
       anchor.day + (case when n <= 180 then n - 181 else n - 180 end) * interval '1 day' + interval '20 hours',
       (array[200, 400, 800])[1 + n % 3],
       0,
       15 + (n % 5) * 5,
       'EUR',
       anchor.day - interval '200 days',
       anchor.day - interval '200 days'
from generate_series(1, 360) as n, anchor
order by n;

with anchor as (
    select date_trunc('day', now() at time zone 'UTC') at time zone 'UTC' as day
),
targets as (
    select e.id,
           e.ticket_price_amount,
           e.ticket_price_currency,
           e.starts_at,
           floor(e.capacity * case
               when e.id <= 180 then 0.85
               else 0.70 - (e.id - 181) * (0.65 / 179.0)
           end)::int as target_tickets
    from event e
),
candidates as (
    select t.*,
           j,
           (array[1, 2, 2, 3, 1, 2, 4, 2, 3, 2])[1 + j % 10] as quantity
    from targets t, generate_series(1, t.target_tickets) as j
),
cumulative as (
    select c.*, sum(quantity) over (partition by id order by j) as running_tickets
    from candidates c
),
kept as (
    select k.*, row_number() over (order by id, j) as n
    from cumulative k
    where running_tickets <= target_tickets
)
insert into booking (reference, event_id, customer_name, customer_email, quantity,
                     unit_price_amount, unit_price_currency, created_at)
select upper(substr(md5('seed-' || n), 1, 10)),
       id,
       'Seed Customer ' || n,
       'seed' || n || '@example.com',
       quantity,
       ticket_price_amount,
       ticket_price_currency,
       least(starts_at, anchor.day) - (1 + j % 30) * interval '1 day'
from kept, anchor
order by n;

update event e
set tickets_booked = b.total
from (select event_id, sum(quantity)::int as total from booking group by event_id) b
where b.event_id = e.id;
