package com.ticketing.event.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.IntStream;

import com.ticketing.event.BookingClosedException;
import com.ticketing.event.CapacityBelowBookedException;
import com.ticketing.event.EventAlreadyStartedException;
import com.ticketing.event.TicketsUnavailableException;
import com.ticketing.shared.Money;
import org.junit.jupiter.api.Test;

class EventTest {

    static final Instant NOW = Instant.parse("2026-06-01T12:00:00Z");
    static final Instant TOMORROW = NOW.plus(1, ChronoUnit.DAYS);
    static final Venue VENUE = new Venue("Hall", "Leeds", NOW);
    static final Category CATEGORY = new Category("Concerts", NOW);
    static final Performer BAND = new Performer("The Band", NOW);

    static TierSpec tier(String name, String price, int capacity) {
        return new TierSpec(null, name, Money.of(price, "EUR"), capacity);
    }

    static Event event(TierSpec... tiers) {
        return new Event("Gig", null, TOMORROW, VENUE, CATEGORY, List.of(BAND), List.of(tiers), NOW);
    }

    @Test
    void startsWithFullAvailabilitySummedOverTiers() {
        Event event = event(tier("Standing", "20", 100), tier("VIP", "80", 10));

        assertThat(event.ticketsAvailable()).isEqualTo(110);
        assertThat(event.isBookable(NOW)).isTrue();
    }

    @Test
    void priceFromIsTheLowestTierPrice() {
        Event event = event(tier("VIP", "80", 10), tier("Standing", "19.50", 100));

        assertThat(event.priceFrom()).isEqualTo(Money.of("19.50", "EUR"));
    }

    @Test
    void tiersKeepTheRequestedOrder() {
        Event event = event(tier("VIP", "80", 10), tier("Standing", "20", 100));

        assertThat(event.getTiers()).extracting(PriceTier::getName).containsExactly("VIP", "Standing");
        assertThat(event.getTiers()).extracting(PriceTier::getSortOrder).containsExactly(0, 1);
    }

    @Test
    void needsBetweenOneAndFiveTiers() {
        assertThatThrownBy(() -> new Event("Gig", null, TOMORROW, VENUE, CATEGORY, List.of(BAND), List.of(), NOW))
                .isInstanceOf(IllegalArgumentException.class);
        List<TierSpec> six = IntStream.range(0, 6).mapToObj(i -> tier("T" + i, "10", 5)).toList();
        assertThatThrownBy(() -> new Event("Gig", null, TOMORROW, VENUE, CATEGORY, List.of(BAND), six, NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void needsBetweenOneAndTenPerformers() {
        assertThatThrownBy(() -> new Event("Gig", null, TOMORROW, VENUE, CATEGORY, List.of(), List.of(tier("GA", "10", 5)), NOW))
                .isInstanceOf(IllegalArgumentException.class);
        List<Performer> eleven = IntStream.range(0, 11).mapToObj(i -> new Performer("P" + i, NOW)).toList();
        assertThatThrownBy(() -> new Event("Gig", null, TOMORROW, VENUE, CATEGORY, eleven, List.of(tier("GA", "10", 5)), NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void tiersMustShareOneCurrency() {
        TierSpec dollars = new TierSpec(null, "US", Money.of("10", "USD"), 5);

        assertThatThrownBy(() -> event(tier("EU", "10", 5), dollars)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsNonPositiveTierCapacity() {
        assertThatThrownBy(() -> event(tier("GA", "10", 0))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void reserveTakesTicketsFromOneTierUpToItsCapacity() {
        Event event = event(tier("Standing", "20", 5), tier("VIP", "80", 2));
        PriceTier standing = event.getTiers().getFirst();

        standing.reserve(3, NOW);
        standing.reserve(2, NOW);

        assertThat(standing.ticketsAvailable()).isZero();
        assertThat(event.ticketsAvailable()).isEqualTo(2);
        assertThat(event.isBookable(NOW)).isTrue();
    }

    @Test
    void aSoldOutTierDoesNotConsumeAnotherTier() {
        Event event = event(tier("Standing", "20", 1), tier("VIP", "80", 1));
        PriceTier standing = event.getTiers().get(0);
        PriceTier vip = event.getTiers().get(1);
        standing.reserve(1, NOW);

        assertThatThrownBy(() -> standing.reserve(1, NOW)).isInstanceOf(TicketsUnavailableException.class);
        vip.reserve(1, NOW);
        assertThat(event.ticketsAvailable()).isZero();
        assertThat(event.isBookable(NOW)).isFalse();
    }

    @Test
    void reserveRejectsMoreThanAvailable() {
        PriceTier tier = event(tier("GA", "10", 5)).getTiers().getFirst();
        tier.reserve(4, NOW);

        assertThatThrownBy(() -> tier.reserve(2, NOW))
                .isInstanceOf(TicketsUnavailableException.class)
                .satisfies(e -> assertThat(((TicketsUnavailableException) e).properties())
                        .containsEntry("ticketsAvailable", 1));
        assertThat(tier.getTicketsBooked()).isEqualTo(4);
    }

    @Test
    void reserveRejectsStartedEvent() {
        PriceTier tier = event(tier("GA", "10", 5)).getTiers().getFirst();

        assertThatThrownBy(() -> tier.reserve(1, TOMORROW)).isInstanceOf(BookingClosedException.class);
    }

    @Test
    void reserveRejectsNonPositiveQuantity() {
        PriceTier tier = event(tier("GA", "10", 5)).getTiers().getFirst();

        assertThatThrownBy(() -> tier.reserve(0, NOW)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void updateRejectsTierCapacityBelowBooked() {
        Event event = event(tier("GA", "10", 10));
        PriceTier ga = event.getTiers().getFirst();
        ga.reserve(6, NOW);
        // an unsaved tier has no id; a spec without an id would add a tier, so address it by reflection-free id
        TierSpec shrink = new TierSpec(idOf(ga), "GA", Money.of("10", "EUR"), 5);

        assertThatThrownBy(() -> event.update("Gig", null, TOMORROW, VENUE, CATEGORY, List.of(BAND), List.of(shrink), NOW))
                .isInstanceOf(CapacityBelowBookedException.class);
        assertThat(ga.getCapacity()).isEqualTo(10);
    }

    @Test
    void updateRejectsStartedEvent() {
        Event event = event(tier("GA", "10", 10));

        assertThatThrownBy(() -> event.update("Gig", null, TOMORROW, VENUE, CATEGORY, List.of(BAND),
                List.of(tier("GA", "10", 10)), TOMORROW))
                .isInstanceOf(EventAlreadyStartedException.class);
    }

    /** Test-only: gives an in-memory tier an id so a spec can address it, as the database would. */
    private static Long idOf(PriceTier tier) {
        try {
            var field = PriceTier.class.getDeclaredField("id");
            field.setAccessible(true);
            if (field.get(tier) == null) {
                field.set(tier, 1L);
            }
            return (Long) field.get(tier);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
