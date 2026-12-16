-- Empties all application tables before a run. Schema (Flyway) is untouched.
truncate table booking, event_performer, price_tier, event, performer, venue, category, customer restart identity cascade;
