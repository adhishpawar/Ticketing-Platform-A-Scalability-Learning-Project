package com.ticketing.booking.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import com.ticketing.TestcontainersConfiguration;
import com.ticketing.booking.domain.Booking;
import com.ticketing.booking.domain.CustomerContact;
import com.ticketing.shared.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class BookingRepositoryIT {

    static final Instant NOW = Instant.parse("2026-06-01T12:00:00Z");

    @Autowired
    BookingRepository bookings;

    @Autowired
    JdbcTemplate jdbc;

    long eventId;

    @BeforeEach
    void setUp() {
        jdbc.update("delete from booking");
        jdbc.update("delete from event");
        eventId = jdbc.queryForObject("""
                insert into event (name, starts_at, capacity, ticket_price_amount, ticket_price_currency, created_at, updated_at)
                values ('e', now() + interval '1 day', 100, 10, 'EUR', now(), now()) returning id
                """, Long.class);
    }

    @Test
    void persistsAndFindsByReference() {
        bookings.saveAndFlush(booking("ABCDEFGH01", eventId, 3));

        Booking found = bookings.findByReference("ABCDEFGH01").orElseThrow();
        assertThat(found.getEventId()).isEqualTo(eventId);
        assertThat(found.getContact()).isEqualTo(new CustomerContact("Ada", "ada@example.com"));
        assertThat(found.totalPrice()).isEqualTo(Money.of("37.50", "EUR"));
    }

    @Test
    void referenceIsUnique() {
        bookings.saveAndFlush(booking("ABCDEFGH01", eventId, 1));

        assertThatThrownBy(() -> bookings.saveAndFlush(booking("ABCDEFGH01", eventId, 1)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("booking_reference_uk");
    }

    @Test
    void eventMustExist() {
        assertThatThrownBy(() -> bookings.saveAndFlush(booking("ABCDEFGH02", 987654321L, 1)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("booking_event_fk");
    }

    @Test
    void quantityMustBePositive() {
        assertThatThrownBy(() -> insertRaw(0, "10.00"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("booking_quantity_positive");
    }

    @Test
    void unitPriceMustNotBeNegative() {
        assertThatThrownBy(() -> insertRaw(1, "-0.01"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("booking_unit_price_non_negative");
    }

    @Test
    void contactDetailsAreRequired() {
        assertThatThrownBy(() -> jdbc.update("""
                insert into booking (reference, event_id, quantity, unit_price_amount, unit_price_currency, created_at)
                values ('ABCDEFGH03', ?, 1, 1, 'EUR', now())
                """, eventId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void insertRaw(int quantity, String price) {
        jdbc.update("""
                insert into booking (reference, event_id, customer_name, customer_email, quantity,
                                     unit_price_amount, unit_price_currency, created_at)
                values ('ABCDEFGH09', ?, 'x', 'x@example.com', ?, ?::numeric, 'EUR', now())
                """, eventId, quantity, price);
    }

    private static Booking booking(String reference, long eventId, int quantity) {
        return new Booking(reference, eventId, new CustomerContact("Ada", "ada@example.com"), quantity,
                Money.of("12.50", "EUR"), NOW);
    }
}
