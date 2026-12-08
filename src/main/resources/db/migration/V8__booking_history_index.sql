-- A customer's booking history, newest first (GET /api/me/bookings).
create index booking_customer_created_idx on booking (customer_id, created_at desc);
