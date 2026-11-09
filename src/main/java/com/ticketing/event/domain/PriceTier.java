package com.ticketing.event.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.Objects;

import com.ticketing.event.BookingClosedException;
import com.ticketing.event.CapacityBelowBookedException;
import com.ticketing.event.TicketsUnavailableException;
import com.ticketing.shared.Money;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** One kind of ticket for an event, with its own price and capacity. Inventory is counted here. */
@Entity
@Table(name = "price_tier")
public class PriceTier {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @Column(nullable = false, length = 100)
    private String name;

    @Embedded
    @AttributeOverride(name = "amount", column = @Column(name = "price_amount", nullable = false, precision = 10, scale = 2))
    @AttributeOverride(name = "currency", column = @Column(name = "price_currency", nullable = false, length = 3))
    private Money price;

    @Column(nullable = false)
    private int capacity;

    @Column(name = "tickets_booked", nullable = false)
    private int ticketsBooked;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    protected PriceTier() {
        // for JPA
    }

    PriceTier(Event event, String name, Money price, int capacity, int sortOrder) {
        this.event = Objects.requireNonNull(event, "event");
        this.ticketsBooked = 0;
        apply(name, price, capacity, sortOrder);
    }

    /** Replaces the editable fields. Callers must hold the row lock (PriceTierRepository). */
    void apply(String name, Money price, int capacity, int sortOrder) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be positive");
        }
        if (capacity < ticketsBooked) {
            throw new CapacityBelowBookedException(capacity, ticketsBooked);
        }
        this.name = Objects.requireNonNull(name, "name");
        this.price = Objects.requireNonNull(price, "price");
        this.capacity = capacity;
        this.sortOrder = sortOrder;
    }

    /** Takes {@code quantity} tickets. Callers must hold the row lock (PriceTierRepository). */
    public void reserve(int quantity, Instant now) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        if (event.hasStarted(now)) {
            throw new BookingClosedException(event.getId());
        }
        if (quantity > ticketsAvailable()) {
            throw new TicketsUnavailableException(quantity, ticketsAvailable());
        }
        this.ticketsBooked += quantity;
    }

    public int ticketsAvailable() {
        return capacity - ticketsBooked;
    }

    /**
     * Tickets left across the given tiers. The one definition of an event's availability: used by
     * {@link Event} and by the list assembler, which has the page's tiers but not the events' own lists.
     */
    public static int totalAvailable(Collection<PriceTier> tiers) {
        return tiers.stream().mapToInt(PriceTier::ticketsAvailable).sum();
    }

    /**
     * The lowest price among the given tiers, shown as "from" in listings. Compared by amount: an
     * event's tiers share one currency (enforced by {@link Event}).
     *
     * @throws java.util.NoSuchElementException if there are no tiers
     */
    public static Money lowestPrice(Collection<PriceTier> tiers) {
        return tiers.stream().map(PriceTier::getPrice)
                .min((a, b) -> a.amount().compareTo(b.amount()))
                .orElseThrow();
    }

    public Long getId() { return id; }
    public Event getEvent() { return event; }
    public String getName() { return name; }
    public Money getPrice() { return price; }
    public int getCapacity() { return capacity; }
    public int getTicketsBooked() { return ticketsBooked; }
    public int getSortOrder() { return sortOrder; }
}
