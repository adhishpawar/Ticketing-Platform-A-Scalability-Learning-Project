-- Inventory correctness (AC5), per price tier since Stage 2. Must return 0 violations after every run.
select count(*) as violations
from price_tier t
left join (select price_tier_id, sum(quantity) as total from booking group by price_tier_id) b on b.price_tier_id = t.id
where t.tickets_booked > t.capacity
   or t.tickets_booked <> coalesce(b.total, 0);
