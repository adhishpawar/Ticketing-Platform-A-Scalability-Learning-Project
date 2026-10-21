package com.ticketing.event.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.ticketing.TestcontainersConfiguration;
import com.ticketing.event.domain.Event;
import com.ticketing.shared.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class EventRepositoryIT {

    static final Instant NOW = Instant.parse("2026-06-01T12:00:00Z");

    @Autowired
    EventRepository events;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void clean() {
        jdbc.update("delete from event");
    }

    @Test
    void persistsAndReadsBackAnEvent() {
        Event saved = events.saveAndFlush(event("Jazz night", NOW.plus(3, ChronoUnit.DAYS), 300));

        Event found = events.findById(saved.getId()).orElseThrow();
        assertThat(found.getName()).isEqualTo("Jazz night");
        assertThat(found.getTicketPrice()).isEqualTo(Money.of("25.00", "EUR"));
        assertThat(found.ticketsAvailable()).isEqualTo(300);
    }

    @Test
    void listsOnlyUpcomingEventsSoonestFirst() {
        events.save(event("past", NOW.minus(1, ChronoUnit.DAYS), 100));
        events.save(event("later", NOW.plus(10, ChronoUnit.DAYS), 100));
        events.save(event("sooner", NOW.plus(2, ChronoUnit.DAYS), 100));

        var page = events.findByStartsAtAfterOrderByStartsAtAsc(NOW, PageRequest.of(0, 20));

        assertThat(page.getContent()).extracting(Event::getName).containsExactly("sooner", "later");
        assertThat(page.getTotalElements()).isEqualTo(2);
    }

    @Test
    void rejectsTicketsBookedAboveCapacity() {
        Long id = events.saveAndFlush(event("e", NOW.plus(1, ChronoUnit.DAYS), 10)).getId();

        assertThatThrownBy(() -> jdbc.update("update event set tickets_booked = 11 where id = ?", id))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("event_tickets_within_capacity");
    }

    @Test
    void rejectsNegativeTicketsBooked() {
        Long id = events.saveAndFlush(event("e", NOW.plus(1, ChronoUnit.DAYS), 10)).getId();

        assertThatThrownBy(() -> jdbc.update("update event set tickets_booked = -1 where id = ?", id))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("event_tickets_booked_non_negative");
    }

    @Test
    void rejectsNonPositiveCapacity() {
        assertThatThrownBy(() -> insertRaw(0, "10.00"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("event_capacity_positive");
    }

    @Test
    void rejectsNegativePrice() {
        assertThatThrownBy(() -> insertRaw(10, "-1.00"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("event_ticket_price_non_negative");
    }

    @Test
    void rejectsMissingRequiredColumns() {
        assertThatThrownBy(() -> jdbc.update("insert into event (name) values ('x')"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void insertRaw(int capacity, String price) {
        jdbc.update("""
                insert into event (name, starts_at, capacity, ticket_price_amount, ticket_price_currency, created_at, updated_at)
                values ('x', now(), ?, ?::numeric, 'EUR', now(), now())
                """, capacity, price);
    }

    private static Event event(String name, Instant startsAt, int capacity) {
        return new Event(name, null, startsAt, capacity, Money.of("25", "EUR"), NOW);
    }
}
