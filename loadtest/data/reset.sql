-- Empties all application tables before a run. Schema (Flyway) is untouched.
truncate table booking, event restart identity cascade;
