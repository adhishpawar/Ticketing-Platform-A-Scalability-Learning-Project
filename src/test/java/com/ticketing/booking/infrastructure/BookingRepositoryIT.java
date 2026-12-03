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
    long tierId;
    static long customerId;

    @BeforeEach
    void setUp() {
        jdbc.update("delete from booking");
        jdbc.update("delete from event_performer");
        jdbc.update("delete from price_tier");
        jdbc.update("delete from event");
        jdbc.update("delete from venue");
        jdbc.update("delete from category");
        jdbc.update("delete from customer");
        customerId = jdbc.queryForObject(
                "insert into customer (email, name, created_at) values ('ada@example.com', 'Ada', now()) returning id", Long.class);
        long categoryId = jdbc.queryForObject(
                "insert into category (name, created_at) values ('Concerts', now()) returning id", Long.class);
        long venueId = jdbc.queryForObject(
                "insert into venue (name, city, created_at) values ('v', 'c', now()) returning id", Long.class);
        eventId = jdbc.queryForObject("""
                insert into event (venue_id, category_id, name, starts_at, created_at, updated_at)
                values (?, ?, 'e', now() + interval '1 day', now(), now()) returning id
                """, Long.class, venueId, categoryId);
        tierId = jdbc.queryForObject("""
                insert into price_tier (event_id, name, price_amount, price_currency, capacity)
                values (?, 'GA', 10, 'EUR', 100) returning id
                """, Long.class, eventId);
    }

    @Test
    void persistsAndFindsByReference() {
        bookings.saveAndFlush(booking("ABCDEFGH01", eventId, tierId, 3));

        Booking found = bookings.findByReference("ABCDEFGH01").orElseThrow();
        assertThat(found.getEventId()).isEqualTo(eventId);
        assertThat(found.getPriceTierId()).isEqualTo(tierId);
        assertThat(found.getContact()).isEqualTo(new CustomerContact("Ada", "ada@example.com"));
        assertThat(found.totalPrice()).isEqualTo(Money.of("37.50", "EUR"));
    }

    @Test
    void referenceIsUnique() {
        bookings.saveAndFlush(booking("ABCDEFGH01", eventId, tierId, 1));

        assertThatThrownBy(() -> bookings.saveAndFlush(booking("ABCDEFGH01", eventId, tierId, 1)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("booking_reference_uk");
    }

    @Test
    void eventMustExist() {
        assertThatThrownBy(() -> bookings.saveAndFlush(booking("ABCDEFGH02", 987654321L, tierId, 1)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("booking_event_fk");
    }

    @Test
    void tierMustExist() {
        assertThatThrownBy(() -> bookings.saveAndFlush(booking("ABCDEFGH04", eventId, 987654321L, 1)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("booking_price_tier_fk");
    }

    @Test
    void customerMustExist() {
        assertThatThrownBy(() -> jdbc.update("""
                insert into booking (reference, event_id, price_tier_id, customer_id, customer_name, customer_email,
                                     quantity, unit_price_amount, unit_price_currency, created_at)
                values ('ABCDEFGH05', ?, ?, 987654321, 'x', 'x@example.com', 1, 1, 'EUR', now())
                """, eventId, tierId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("booking_customer_fk");
    }

    @Test
    void historyListsACustomersBookingsNewestFirstWithStableTies() {
        Instant base = Instant.parse("2026-06-01T12:00:00Z");
        bookings.saveAndFlush(new Booking("HISTORY001", eventId, tierId, customerId, new CustomerContact("Ada", "ada@example.com"),
                1, Money.of("1", "EUR"), base));
        bookings.saveAndFlush(new Booking("HISTORY002", eventId, tierId, customerId, new CustomerContact("Ada", "ada@example.com"),
                1, Money.of("1", "EUR"), base.plusSeconds(60)));
        bookings.saveAndFlush(new Booking("HISTORY003", eventId, tierId, customerId, new CustomerContact("Ada", "ada@example.com"),
                1, Money.of("1", "EUR"), base.plusSeconds(60)));   // same time as 002: id decides

        var page = bookings.findByCustomerIdOrderByCreatedAtDescIdDesc(customerId, org.springframework.data.domain.PageRequest.of(0, 10));

        assertThat(page.getContent()).extracting(Booking::getReference).containsExactly("HISTORY003", "HISTORY002", "HISTORY001");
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
                insert into booking (reference, event_id, price_tier_id, customer_id, quantity, unit_price_amount, unit_price_currency, created_at)
                values ('ABCDEFGH03', ?, ?, ?, 1, 1, 'EUR', now())
                """, eventId, tierId, customerId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void insertRaw(int quantity, String price) {
        jdbc.update("""
                insert into booking (reference, event_id, price_tier_id, customer_id, customer_name, customer_email, quantity,
                                     unit_price_amount, unit_price_currency, created_at)
                values ('ABCDEFGH09', ?, ?, ?, 'x', 'x@example.com', ?, ?::numeric, 'EUR', now())
                """, eventId, tierId, customerId, quantity, price);
    }

    private static Booking booking(String reference, long eventId, long tierId, int quantity) {
        return new Booking(reference, eventId, tierId, customerId, new CustomerContact("Ada", "ada@example.com"), quantity,
                Money.of("12.50", "EUR"), NOW);
    }
}
