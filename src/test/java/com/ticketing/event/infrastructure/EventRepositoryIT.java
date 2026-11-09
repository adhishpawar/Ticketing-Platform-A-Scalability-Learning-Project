package com.ticketing.event.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import com.ticketing.TestcontainersConfiguration;
import com.ticketing.event.domain.Event;
import com.ticketing.event.domain.EventPerformer;
import com.ticketing.event.domain.PerformerOnBill;
import com.ticketing.event.domain.PriceTier;
import com.ticketing.event.domain.Performer;
import com.ticketing.event.domain.TierSpec;
import com.ticketing.event.domain.Venue;
import com.ticketing.shared.Money;
import jakarta.persistence.EntityManager;
import org.hibernate.Hibernate;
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
    VenueRepository venues;

    @Autowired
    PerformerRepository performers;

    @Autowired
    PriceTierRepository tiers;

    @Autowired
    EventPerformerRepository eventPerformers;

    @Autowired
    EntityManager em;

    @Autowired
    JdbcTemplate jdbc;

    Venue venue;
    Performer headliner;
    Performer support;

    @BeforeEach
    void clean() {
        jdbc.update("delete from event_performer");
        jdbc.update("delete from price_tier");
        jdbc.update("delete from event");
        jdbc.update("delete from performer");
        jdbc.update("delete from venue");
        venue = venues.save(new Venue("Hall", "Leeds", NOW));
        headliner = performers.save(new Performer("Headliner", NOW));
        support = performers.save(new Performer("Support", NOW));
    }

    @Test
    void persistsAndReadsBackAnEventWithVenuePerformersAndTiers() {
        Long id = events.saveAndFlush(event("Jazz night", NOW.plus(3, ChronoUnit.DAYS), 300)).getId();
        em.clear();

        Event found = events.findById(id).orElseThrow();
        assertThat(found.getName()).isEqualTo("Jazz night");
        assertThat(found.getVenue().getCity()).isEqualTo("Leeds");
        assertThat(found.getPerformers()).extracting(EventPerformer::getPerformer).extracting(Performer::getName)
                .containsExactly("Headliner", "Support");
        assertThat(found.getTiers()).hasSize(2);
        assertThat(found.ticketsAvailable()).isEqualTo(310);
        assertThat(found.priceFrom()).isEqualTo(Money.of("25.00", "EUR"));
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
    void listsAVenuesUpcomingEventsOnly() {
        Venue other = venues.save(new Venue("Arena", "Bristol", NOW));
        events.save(event("here", NOW.plus(2, ChronoUnit.DAYS), 100));
        events.save(new Event("elsewhere", null, NOW.plus(2, ChronoUnit.DAYS), other, List.of(headliner),
                List.of(new TierSpec(null, "GA", Money.of("10", "EUR"), 50)), NOW));

        var page = events.findByVenueIdAndStartsAtAfterOrderByStartsAtAsc(venue.getId(), NOW, PageRequest.of(0, 20));

        assertThat(page.getContent()).extracting(Event::getName).containsExactly("here");
    }

    @Test
    void upcomingWithVenueListsSoonestFirstWithTheVenueAlreadyLoaded() {
        events.save(event("past", NOW.minus(1, ChronoUnit.DAYS), 100));
        events.save(event("later", NOW.plus(10, ChronoUnit.DAYS), 100));
        events.save(event("sooner", NOW.plus(2, ChronoUnit.DAYS), 100));
        events.flush();
        em.clear();

        var page = events.findUpcomingWithVenue(NOW, PageRequest.of(0, 20));

        assertThat(page.getContent()).extracting(Event::getName).containsExactly("sooner", "later");
        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getContent()).allSatisfy(e -> {
            assertThat(Hibernate.isInitialized(e.getVenue())).as("venue loaded with the page").isTrue();
            assertThat(e.getVenue().getCity()).isEqualTo("Leeds");
        });
    }

    @Test
    void upcomingWithVenueCountsAllEventsNotJustThePage() {
        for (int day = 1; day <= 5; day++) {
            events.save(event("e" + day, NOW.plus(day, ChronoUnit.DAYS), 100));
        }
        events.flush();
        em.clear();

        var second = events.findUpcomingWithVenue(NOW, PageRequest.of(1, 2));

        assertThat(second.getContent()).extracting(Event::getName).containsExactly("e3", "e4");
        assertThat(second.getTotalElements()).isEqualTo(5);
        assertThat(second.getTotalPages()).isEqualTo(3);
    }

    @Test
    void upcomingAtVenueWithVenueKeepsToThatVenue() {
        Venue other = venues.save(new Venue("Arena", "Bristol", NOW));
        events.save(event("here", NOW.plus(2, ChronoUnit.DAYS), 100));
        events.save(new Event("elsewhere", null, NOW.plus(2, ChronoUnit.DAYS), other, List.of(headliner),
                List.of(new TierSpec(null, "GA", Money.of("10", "EUR"), 50)), NOW));
        events.save(event("past here", NOW.minus(1, ChronoUnit.DAYS), 100));
        events.flush();
        em.clear();

        var page = events.findUpcomingAtVenueWithVenue(venue.getId(), NOW, PageRequest.of(0, 20));

        assertThat(page.getContent()).extracting(Event::getName).containsExactly("here");
        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(Hibernate.isInitialized(page.getContent().getFirst().getVenue())).isTrue();
    }

    @Test
    void findsTheTiersOfSeveralEventsInOneQueryOrderedByEventThenTierOrder() {
        Event a = events.save(event("a", NOW.plus(1, ChronoUnit.DAYS), 300));
        Event b = events.save(event("b", NOW.plus(2, ChronoUnit.DAYS), 100));
        events.save(event("not requested", NOW.plus(3, ChronoUnit.DAYS), 100));
        events.flush();
        em.clear();

        List<PriceTier> found = tiers.findByEventIds(List.of(b.getId(), a.getId()));

        assertThat(found).extracting(t -> t.getEvent().getId())
                .containsExactly(a.getId(), a.getId(), b.getId(), b.getId());
        assertThat(found).extracting(PriceTier::getName)
                .containsExactly("General admission", "VIP", "General admission", "VIP");
        assertThat(found).extracting(PriceTier::getCapacity).containsExactly(300, 10, 100, 10);
    }

    @Test
    void findsTheBillsOfSeveralEventsInOneQueryWithNamesInBillingOrder() {
        Event a = events.save(event("a", NOW.plus(1, ChronoUnit.DAYS), 100));   // Headliner, Support
        Event b = events.save(new Event("b", null, NOW.plus(2, ChronoUnit.DAYS), venue, List.of(support),
                List.of(new TierSpec(null, "GA", Money.of("10", "EUR"), 50)), NOW));   // Support only
        events.save(event("not requested", NOW.plus(3, ChronoUnit.DAYS), 100));
        events.flush();
        em.clear();

        List<PerformerOnBill> bills = eventPerformers.findBillsByEventIds(List.of(b.getId(), a.getId()));

        assertThat(bills).containsExactly(
                new PerformerOnBill(a.getId(), "Headliner"),
                new PerformerOnBill(a.getId(), "Support"),
                new PerformerOnBill(b.getId(), "Support"));
    }

    @Test
    void rejectsTierTicketsBookedAboveCapacity() {
        Long tierId = savedTierId();

        assertThatThrownBy(() -> jdbc.update("update price_tier set tickets_booked = capacity + 1 where id = ?", tierId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("price_tier_tickets_within_capacity");
    }

    @Test
    void rejectsNegativeTierTicketsBooked() {
        Long tierId = savedTierId();

        assertThatThrownBy(() -> jdbc.update("update price_tier set tickets_booked = -1 where id = ?", tierId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("price_tier_tickets_booked_non_negative");
    }

    @Test
    void rejectsNonPositiveTierCapacity() {
        Long eventId = events.saveAndFlush(event("e", NOW.plus(1, ChronoUnit.DAYS), 10)).getId();

        assertThatThrownBy(() -> insertTier(eventId, 0, "10.00"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("price_tier_capacity_positive");
    }

    @Test
    void rejectsNegativeTierPrice() {
        Long eventId = events.saveAndFlush(event("e", NOW.plus(1, ChronoUnit.DAYS), 10)).getId();

        assertThatThrownBy(() -> insertTier(eventId, 10, "-1.00"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("price_tier_price_non_negative");
    }

    @Test
    void tierMustBelongToAnExistingEvent() {
        assertThatThrownBy(() -> insertTier(987654321L, 10, "10.00"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("price_tier_event_fk");
    }

    @Test
    void aPerformerCanAppearOnABillOnlyOnce() {
        Long eventId = events.saveAndFlush(event("e", NOW.plus(1, ChronoUnit.DAYS), 10)).getId();

        assertThatThrownBy(() -> jdbc.update(
                "insert into event_performer (event_id, performer_id, billing_order) values (?, ?, 5)",
                eventId, headliner.getId()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("event_performer_pkey");
    }

    @Test
    void eventNeedsAVenue() {
        assertThatThrownBy(() -> jdbc.update("""
                insert into event (name, starts_at, created_at, updated_at) values ('x', now(), now(), now())
                """)).isInstanceOf(DataIntegrityViolationException.class);
    }

    private Long savedTierId() {
        Long eventId = events.saveAndFlush(event("e", NOW.plus(1, ChronoUnit.DAYS), 10)).getId();
        return jdbc.queryForObject("select id from price_tier where event_id = ? limit 1", Long.class, eventId);
    }

    private void insertTier(Long eventId, int capacity, String price) {
        jdbc.update("""
                insert into price_tier (event_id, name, price_amount, price_currency, capacity)
                values (?, 'x', ?::numeric, 'EUR', ?)
                """, eventId, price, capacity);
    }

    /** Two tiers: general admission (capacity given, 25.00) and VIP (10, 80.00); two performers. */
    private Event event(String name, Instant startsAt, int generalCapacity) {
        return new Event(name, null, startsAt, venue, List.of(headliner, support), List.of(
                new TierSpec(null, "General admission", Money.of("25", "EUR"), generalCapacity),
                new TierSpec(null, "VIP", Money.of("80", "EUR"), 10)), NOW);
    }
}
