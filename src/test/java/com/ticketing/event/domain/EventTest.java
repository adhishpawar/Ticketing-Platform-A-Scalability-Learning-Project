package com.ticketing.event.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.ticketing.event.BookingClosedException;
import com.ticketing.event.CapacityBelowBookedException;
import com.ticketing.event.EventAlreadyStartedException;
import com.ticketing.event.TicketsUnavailableException;
import com.ticketing.shared.Money;
import org.junit.jupiter.api.Test;

class EventTest {

    static final Instant NOW = Instant.parse("2026-06-01T12:00:00Z");
    static final Instant TOMORROW = NOW.plus(1, ChronoUnit.DAYS);
    static final Money PRICE = Money.of("20", "EUR");

    @Test
    void startsWithFullAvailability() {
        Event event = new Event("Gig", null, TOMORROW, 100, PRICE, NOW);

        assertThat(event.ticketsAvailable()).isEqualTo(100);
        assertThat(event.isBookable(NOW)).isTrue();
    }

    @Test
    void rejectsNonPositiveCapacity() {
        assertThatThrownBy(() -> new Event("Gig", null, TOMORROW, 0, PRICE, NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void reserveTakesTicketsUpToCapacity() {
        Event event = new Event("Gig", null, TOMORROW, 5, PRICE, NOW);

        event.reserve(3, NOW);
        event.reserve(2, NOW);

        assertThat(event.ticketsAvailable()).isZero();
        assertThat(event.isBookable(NOW)).isFalse();
    }

    @Test
    void reserveRejectsMoreThanAvailable() {
        Event event = new Event("Gig", null, TOMORROW, 5, PRICE, NOW);
        event.reserve(4, NOW);

        assertThatThrownBy(() -> event.reserve(2, NOW))
                .isInstanceOf(TicketsUnavailableException.class)
                .satisfies(e -> assertThat(((TicketsUnavailableException) e).properties())
                        .containsEntry("ticketsAvailable", 1));
        assertThat(event.getTicketsBooked()).isEqualTo(4);
    }

    @Test
    void reserveRejectsStartedEvent() {
        Event event = new Event("Gig", null, TOMORROW, 5, PRICE, NOW);

        assertThatThrownBy(() -> event.reserve(1, TOMORROW)).isInstanceOf(BookingClosedException.class);
    }

    @Test
    void reserveRejectsNonPositiveQuantity() {
        Event event = new Event("Gig", null, TOMORROW, 5, PRICE, NOW);

        assertThatThrownBy(() -> event.reserve(0, NOW)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void updateRejectsCapacityBelowBooked() {
        Event event = new Event("Gig", null, TOMORROW, 10, PRICE, NOW);
        event.reserve(6, NOW);

        assertThatThrownBy(() -> event.update("Gig", null, TOMORROW, 5, PRICE, NOW))
                .isInstanceOf(CapacityBelowBookedException.class);
        assertThat(event.getCapacity()).isEqualTo(10);
    }

    @Test
    void updateAllowsCapacityEqualToBooked() {
        Event event = new Event("Gig", null, TOMORROW, 10, PRICE, NOW);
        event.reserve(6, NOW);

        event.update("Gig (moved)", "new room", TOMORROW.plusSeconds(3600), 6, Money.of("22", "EUR"), NOW);

        assertThat(event.getName()).isEqualTo("Gig (moved)");
        assertThat(event.ticketsAvailable()).isZero();
        assertThat(event.getTicketPrice()).isEqualTo(Money.of("22", "EUR"));
    }

    @Test
    void updateRejectsStartedEvent() {
        Event event = new Event("Gig", null, TOMORROW, 10, PRICE, NOW);

        assertThatThrownBy(() -> event.update("Gig", null, TOMORROW, 10, PRICE, TOMORROW))
                .isInstanceOf(EventAlreadyStartedException.class);
    }
}
