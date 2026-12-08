package com.ticketing.event.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.NoSuchElementException;

import com.ticketing.shared.Money;
import org.junit.jupiter.api.Test;

/** The shared tier rules behind an event's "from" price and availability (used by Event and the list assembler). */
class PriceTierTest {

    static final Instant NOW = Instant.parse("2026-06-01T12:00:00Z");
    static final Venue VENUE = new Venue("Hall", "Leeds", NOW);
    static final Category CATEGORY = new Category("Concerts", NOW);
    static final Performer BAND = new Performer("The Band", NOW);

    static List<PriceTier> tiers(TierSpec... specs) {
        Event event = new Event("Gig", null, NOW.plus(1, ChronoUnit.DAYS), VENUE, CATEGORY, List.of(BAND), List.of(specs), NOW);
        return event.getTiers();
    }

    static TierSpec spec(String name, String price, int capacity) {
        return new TierSpec(null, name, Money.of(price, "EUR"), capacity);
    }

    @Test
    void totalAvailableSumsWhatIsLeftInEveryTier() {
        List<PriceTier> tiers = tiers(spec("Standing", "20", 100), spec("VIP", "80", 10));
        tiers.get(0).reserve(30, NOW);
        tiers.get(1).reserve(10, NOW);

        assertThat(PriceTier.totalAvailable(tiers)).isEqualTo(70);
    }

    @Test
    void totalAvailableOfNoTiersIsZero() {
        assertThat(PriceTier.totalAvailable(List.of())).isZero();
    }

    @Test
    void aSoldOutTierDoesNotMakeTheTotalNegativeOrHideOtherTiers() {
        List<PriceTier> tiers = tiers(spec("Standing", "20", 5), spec("VIP", "80", 3));
        tiers.get(0).reserve(5, NOW);

        assertThat(PriceTier.totalAvailable(tiers)).isEqualTo(3);
    }

    @Test
    void lowestPriceIsTheSmallestAmountWhateverTheOrder() {
        List<PriceTier> tiers = tiers(spec("VIP", "80", 10), spec("Standing", "19.50", 100), spec("Seated", "30", 50));

        assertThat(PriceTier.lowestPrice(tiers)).isEqualTo(Money.of("19.50", "EUR"));
    }

    @Test
    void lowestPriceOfEqualPricesIsThatPrice() {
        List<PriceTier> tiers = tiers(spec("A", "25", 10), spec("B", "25", 10));

        assertThat(PriceTier.lowestPrice(tiers)).isEqualTo(Money.of("25", "EUR"));
    }

    @Test
    void lowestPriceIgnoresAvailability() {
        List<PriceTier> tiers = tiers(spec("Cheap", "10", 2), spec("Dear", "50", 100));
        tiers.get(0).reserve(2, NOW);   // the cheapest tier is sold out; the "from" price is still its price

        assertThat(PriceTier.lowestPrice(tiers)).isEqualTo(Money.of("10", "EUR"));
    }

    @Test
    void lowestPriceOfNoTiersIsAnError() {
        assertThatThrownBy(() -> PriceTier.lowestPrice(List.of())).isInstanceOf(NoSuchElementException.class);
    }
}
