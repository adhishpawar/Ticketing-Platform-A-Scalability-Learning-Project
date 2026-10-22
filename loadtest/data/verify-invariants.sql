-- Inventory correctness (AC5). Must return 0 violations after every run.
select count(*) as violations
from event e
left join (select event_id, sum(quantity) as total from booking group by event_id) b on b.event_id = e.id
where e.tickets_booked > e.capacity
   or e.tickets_booked <> coalesce(b.total, 0);
