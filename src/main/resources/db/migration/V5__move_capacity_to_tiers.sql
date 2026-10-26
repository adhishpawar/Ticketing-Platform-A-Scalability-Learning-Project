-- Capacity, price and the sold counter now live on price_tier (V4); the event keeps none of them.
alter table event
    drop constraint event_tickets_within_capacity,
    drop column capacity,
    drop column tickets_booked,
    drop column ticket_price_amount,
    drop column ticket_price_currency;
