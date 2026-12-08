package com.ticketing.event.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.ticketing.event.EventAlreadyStartedException;
import com.ticketing.event.TierHasBookingsException;
import com.ticketing.event.TierNotFoundException;
import com.ticketing.shared.Money;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

/**
 * An event at a venue, with a bill of performers and one or more price tiers. Capacity, price and
 * the sold counter belong to the tiers.
 */
@Entity
@Table(name = "event")
public class Event {

    /** Application policy (assumptions in docs/05-stage-2-plan.md §3), not database rules. */
    public static final int MAX_TIERS = 5;
    public static final int MAX_PERFORMERS = 10;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(length = 2000)
    private String description;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "venue_id", nullable = false)
    private Venue venue;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @OneToMany(mappedBy = "event", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder asc, id asc")
    private List<PriceTier> tiers = new ArrayList<>();

    @OneToMany(mappedBy = "event", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("billingOrder asc")
    private List<EventPerformer> performers = new ArrayList<>();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Event() {
        // for JPA
    }

    public Event(String name, String description, Instant startsAt, Venue venue, Category category, List<Performer> performers,
                 List<TierSpec> tiers, Instant now) {
        this.name = Objects.requireNonNull(name, "name");
        this.description = description;
        this.startsAt = Objects.requireNonNull(startsAt, "startsAt");
        this.venue = Objects.requireNonNull(venue, "venue");
        this.category = Objects.requireNonNull(category, "category");
        this.createdAt = now;
        this.updatedAt = now;
        replacePerformers(performers);
        replaceTiers(tiers);
    }

    /**
     * Replaces the editable fields. Callers must hold the tier row locks
     * (PriceTierRepository#lockAllByEventId) before loading the event's tiers.
     */
    public void update(String name, String description, Instant startsAt, Venue venue, Category category, List<Performer> performers,
                       List<TierSpec> tiers, Instant now) {
        if (hasStarted(now)) {
            throw new EventAlreadyStartedException(id);
        }
        replaceTiers(tiers);
        replacePerformers(performers);
        this.name = Objects.requireNonNull(name, "name");
        this.description = description;
        this.startsAt = Objects.requireNonNull(startsAt, "startsAt");
        this.venue = Objects.requireNonNull(venue, "venue");
        this.category = Objects.requireNonNull(category, "category");
        this.updatedAt = now;
    }

    /** Tiers with an id are updated in place; tiers without one are added; omitted tiers are removed if unsold. */
    private void replaceTiers(List<TierSpec> specs) {
        if (specs == null || specs.isEmpty() || specs.size() > MAX_TIERS) {
            throw new IllegalArgumentException("an event needs 1 to " + MAX_TIERS + " price tiers");
        }
        String currency = specs.getFirst().price().currency();
        if (specs.stream().anyMatch(spec -> !spec.price().currency().equals(currency))) {
            throw new IllegalArgumentException("all price tiers of an event must use one currency");
        }
        Map<Long, PriceTier> existing = new HashMap<>();
        tiers.forEach(tier -> existing.put(tier.getId(), tier));

        List<PriceTier> result = new ArrayList<>();
        for (int order = 0; order < specs.size(); order++) {
            TierSpec spec = specs.get(order);
            if (spec.id() == null) {
                result.add(new PriceTier(this, spec.name(), spec.price(), spec.capacity(), order));
            } else {
                PriceTier tier = existing.remove(spec.id());
                if (tier == null) {
                    throw new TierNotFoundException(spec.id());
                }
                tier.apply(spec.name(), spec.price(), spec.capacity(), order);
                result.add(tier);
            }
        }
        for (PriceTier omitted : existing.values()) {
            if (omitted.getTicketsBooked() > 0) {
                throw new TierHasBookingsException(omitted.getId(), omitted.getTicketsBooked());
            }
        }
        tiers.retainAll(result);
        for (PriceTier tier : result) {
            if (!tiers.contains(tier)) {
                tiers.add(tier);
            }
        }
        tiers.sort(Comparator.comparingInt(PriceTier::getSortOrder));
    }

    /** The bill order is the list order. Links of unchanged performers are kept, so no row is deleted and re-inserted. */
    private void replacePerformers(List<Performer> bill) {
        if (bill == null || bill.isEmpty() || bill.size() > MAX_PERFORMERS) {
            throw new IllegalArgumentException("an event needs 1 to " + MAX_PERFORMERS + " performers");
        }
        Map<Long, EventPerformer> existing = new HashMap<>();
        performers.forEach(link -> existing.put(link.getPerformer().getId(), link));

        List<EventPerformer> result = new ArrayList<>();
        for (int order = 0; order < bill.size(); order++) {
            Performer performer = bill.get(order);
            EventPerformer link = performer.getId() == null ? null : existing.get(performer.getId());
            if (link == null) {
                link = new EventPerformer(this, performer, order);
            } else {
                link.reorder(order);
            }
            result.add(link);
        }
        performers.retainAll(result);
        for (EventPerformer link : result) {
            if (!performers.contains(link)) {
                performers.add(link);
            }
        }
        performers.sort(Comparator.comparingInt(EventPerformer::getBillingOrder));
    }

    public boolean isBookable(Instant now) {
        return !hasStarted(now) && ticketsAvailable() > 0;
    }

    /** Tickets left across all tiers. */
    public int ticketsAvailable() {
        return PriceTier.totalAvailable(tiers);
    }

    /** The lowest tier price, shown as "from" in listings. */
    public Money priceFrom() {
        return PriceTier.lowestPrice(tiers);
    }

    public boolean hasStarted(Instant now) {
        return !now.isBefore(startsAt);
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public Instant getStartsAt() { return startsAt; }
    public Venue getVenue() { return venue; }
    public Category getCategory() { return category; }
    public List<PriceTier> getTiers() { return List.copyOf(tiers); }
    public List<EventPerformer> getPerformers() { return List.copyOf(performers); }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
