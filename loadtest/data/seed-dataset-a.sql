-- Stage 2 "dataset A": the Stage 1 baseline dataset (seed-stage1.sql) in the Stage 2 schema.
-- Same shape and the same numbers: 1 venue, 360 events x 1 tier, the same capacities, prices,
-- fill levels and booking references. It isolates the effect of the Stage 2 *code* from the
-- effect of a bigger dataset (docs/05-stage-2-plan.md §6 and §7.2, run A1).
--
-- Deterministic: pure arithmetic, no random(). Run after loadtest/data/reset.sql (identity
-- restarted, so event id = tier id = n).

with anchor as (
    select date_trunc('day', now() at time zone 'UTC') at time zone 'UTC' as day
),
original_venue as (
    insert into venue (name, city, created_at) values ('Original venue', 'Unknown', now()) returning id
)
insert into event (venue_id, name, description, starts_at, created_at, updated_at)
select (select id from original_venue),
       'Seed event ' || n,
       'Baseline dataset event #' || n,
       anchor.day + (case when n <= 180 then n - 181 else n - 180 end) * interval '1 day' + interval '20 hours',
       anchor.day - interval '200 days',
       anchor.day - interval '200 days'
from generate_series(1, 360) as n, anchor
order by n;

insert into price_tier (event_id, name, price_amount, price_currency, capacity, tickets_booked, sort_order)
select e.id,
       'General admission',
       15 + (e.id % 5) * 5,
       'EUR',
       (array[200, 400, 800])[1 + e.id % 3],
       0,
       0
from event e
order by e.id;

with anchor as (
    select date_trunc('day', now() at time zone 'UTC') at time zone 'UTC' as day
),
targets as (
    select e.id,
           t.id as tier_id,
           t.price_amount,
           t.price_currency,
           e.starts_at,
           floor(t.capacity * case
               when e.id <= 180 then 0.85
               else 0.70 - (e.id - 181) * (0.65 / 179.0)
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
    select c.*, sum(quantity) over (partition by id order by j) as running_tickets
    from candidates c
),
kept as (
    select k.*, row_number() over (order by id, j) as n
    from cumulative k
    where running_tickets <= target_tickets
)
insert into booking (reference, event_id, price_tier_id, customer_name, customer_email, quantity,
                     unit_price_amount, unit_price_currency, created_at)
select upper(substr(md5('seed-' || n), 1, 10)),
       id,
       tier_id,
       'Seed Customer ' || n,
       'seed' || n || '@example.com',
       quantity,
       price_amount,
       price_currency,
       least(starts_at, anchor.day) - (1 + j % 30) * interval '1 day'
from kept, anchor
order by n;

update price_tier t
set tickets_booked = b.total
from (select price_tier_id, sum(quantity)::int as total from booking group by price_tier_id) b
where b.price_tier_id = t.id;
