package com.ticketing;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Stage 1 data must survive the Stage 2 and Stage 3 migrations (docs/05-stage-2-plan.md §4, docs/06-stage-3-plan.md §4): database at V2,
 * seeded the way Stage 1 left it, then migrated to the latest version.
 */
class MigrationIT {

    @Test
    void stage1DataIsBackfilledIntoAVenueAndOneTierPerEvent() throws SQLException {
        try (PostgreSQLContainer postgres = new PostgreSQLContainer(TestcontainersConfiguration.POSTGRES_IMAGE)) {
            postgres.start();
            Flyway atStage1 = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .target("2").load();
            atStage1.migrate();

            try (Connection connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                JdbcTemplate jdbc = new JdbcTemplate(new SingleConnectionDataSource(connection, true));
                seedStage1(jdbc);

                Flyway.configure()
                        .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                        .load().migrate();

                assertThat(jdbc.queryForObject("select count(*) from venue", Integer.class)).isEqualTo(1);
                assertThat(jdbc.queryForObject("select name from venue", String.class)).isEqualTo("Original venue");
                assertThat(jdbc.queryForObject("select count(*) from event where venue_id is null", Integer.class)).isZero();
                assertThat(jdbc.queryForObject("select count(*) from price_tier", Integer.class)).isEqualTo(3);

                List<Map<String, Object>> tiers = jdbc.queryForList("""
                        select e.name event, t.name tier, t.capacity, t.tickets_booked, t.price_amount
                        from price_tier t join event e on e.id = t.event_id order by e.id
                        """);
                assertThat(tiers).extracting(row -> row.get("event")).containsExactly("Sold out", "Half full", "Empty");
                assertThat(tiers).extracting(row -> row.get("tier")).containsOnly("General admission");
                assertThat(tiers).extracting(row -> row.get("capacity")).containsExactly(10, 100, 50);
                assertThat(tiers).extracting(row -> row.get("tickets_booked")).containsExactly(10, 40, 0);

                // The inventory invariant still holds after the move: tier counter == sum of its bookings
                assertThat(jdbc.queryForObject("""
                        select count(*) from price_tier t
                        where t.tickets_booked <> coalesce((select sum(b.quantity) from booking b where b.price_tier_id = t.id), 0)
                        """, Integer.class)).isZero();
                assertThat(jdbc.queryForObject("select count(*) from booking where price_tier_id is null", Integer.class)).isZero();
                assertThat(jdbc.queryForObject("select count(*) from booking", Integer.class)).isEqualTo(3);

                // V6: every event has the backfilled category
                assertThat(jdbc.queryForObject("select name from category", String.class)).isEqualTo("General");
                assertThat(jdbc.queryForObject("select count(*) from event where category_id is null", Integer.class)).isZero();

                // V7: one customer per distinct booking email, no password, every booking linked
                assertThat(jdbc.queryForList("select email from customer order by email", String.class))
                        .containsExactly("a@example.com", "c@example.com");
                assertThat(jdbc.queryForObject("select name from customer where email = 'a@example.com'", String.class))
                        .as("the name on the most recent booking, not the first alphabetically").isEqualTo("z new name");
                assertThat(jdbc.queryForObject(
                        "select created_at < now() - interval '1 day' from customer where email = 'a@example.com'", Boolean.class))
                        .as("known since the first booking").isTrue();
                assertThat(jdbc.queryForObject("select count(*) from customer where password_hash is not null", Integer.class)).isZero();
                assertThat(jdbc.queryForObject("""
                        select count(*) from booking b join customer c on c.id = b.customer_id
                        where c.email = lower(b.customer_email)
                        """, Integer.class)).isEqualTo(3);

                // Old columns are gone
                assertThat(jdbc.queryForObject("""
                        select count(*) from information_schema.columns
                        where table_name = 'event' and column_name in ('capacity', 'tickets_booked', 'ticket_price_amount', 'ticket_price_currency')
                        """, Integer.class)).isZero();
            }
        }
    }

    private static void seedStage1(JdbcTemplate jdbc) {
        event(jdbc, "Sold out", 10, 10, "30.00");
        event(jdbc, "Half full", 100, 40, "20.00");
        event(jdbc, "Empty", 50, 0, "15.00");
        jdbc.update("""
                insert into booking (reference, event_id, customer_name, customer_email, quantity, unit_price_amount, unit_price_currency, created_at)
                select 'REF' || e.id || 'A', e.id, 'a old name', 'a@example.com', 6, e.ticket_price_amount, 'EUR', now() - interval '2 days' from event e where e.name = 'Sold out'
                """);
        jdbc.update("""
                insert into booking (reference, event_id, customer_name, customer_email, quantity, unit_price_amount, unit_price_currency, created_at)
                select 'REF' || e.id || 'B', e.id, 'z new name', 'A@Example.com', 4, e.ticket_price_amount, 'EUR', now() from event e where e.name = 'Sold out'
                """);
        jdbc.update("""
                insert into booking (reference, event_id, customer_name, customer_email, quantity, unit_price_amount, unit_price_currency, created_at)
                select 'REF' || e.id || 'C', e.id, 'c', 'c@example.com', 40, e.ticket_price_amount, 'EUR', now() from event e where e.name = 'Half full'
                """);
    }

    private static void event(JdbcTemplate jdbc, String name, int capacity, int booked, String price) {
        jdbc.update("""
                insert into event (name, starts_at, capacity, tickets_booked, ticket_price_amount, ticket_price_currency, created_at, updated_at)
                values (?, now() + interval '10 days', ?, ?, ?::numeric, 'EUR', now(), now())
                """, name, capacity, booked, price);
    }
}
