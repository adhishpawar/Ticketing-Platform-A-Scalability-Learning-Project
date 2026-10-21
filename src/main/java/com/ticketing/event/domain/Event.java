package com.ticketing.event.domain;

import java.time.Instant;
import java.util.Objects;

import com.ticketing.event.BookingClosedException;
import com.ticketing.event.CapacityBelowBookedException;
import com.ticketing.event.EventAlreadyStartedException;
import com.ticketing.event.TicketsUnavailableException;
import com.ticketing.shared.Money;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "event")
public class Event {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(length = 2000)
    private String description;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(nullable = false)
    private int capacity;

    @Column(name = "tickets_booked", nullable = false)
    private int ticketsBooked;

    @Embedded
    @AttributeOverride(name = "amount", column = @Column(name = "ticket_price_amount", nullable = false, precision = 10, scale = 2))
    @AttributeOverride(name = "currency", column = @Column(name = "ticket_price_currency", nullable = false, length = 3))
    private Money ticketPrice;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Event() {
        // for JPA
    }

    public Event(String name, String description, Instant startsAt, int capacity, Money ticketPrice, Instant now) {
        requirePositiveCapacity(capacity);
        this.name = Objects.requireNonNull(name, "name");
        this.description = description;
        this.startsAt = Objects.requireNonNull(startsAt, "startsAt");
        this.capacity = capacity;
        this.ticketPrice = Objects.requireNonNull(ticketPrice, "ticketPrice");
        this.ticketsBooked = 0;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** Replaces the editable fields. Callers must hold the row lock (EventRepository#findByIdForUpdate). */
    public void update(String name, String description, Instant startsAt, int capacity, Money ticketPrice, Instant now) {
        if (hasStarted(now)) {
            throw new EventAlreadyStartedException(id);
        }
        requirePositiveCapacity(capacity);
        if (capacity < ticketsBooked) {
            throw new CapacityBelowBookedException(capacity, ticketsBooked);
        }
        this.name = Objects.requireNonNull(name, "name");
        this.description = description;
        this.startsAt = Objects.requireNonNull(startsAt, "startsAt");
        this.capacity = capacity;
        this.ticketPrice = Objects.requireNonNull(ticketPrice, "ticketPrice");
        this.updatedAt = now;
    }

    /** Takes {@code quantity} tickets. Callers must hold the row lock (EventRepository#findByIdForUpdate). */
    public void reserve(int quantity, Instant now) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        if (hasStarted(now)) {
            throw new BookingClosedException(id);
        }
        if (quantity > ticketsAvailable()) {
            throw new TicketsUnavailableException(quantity, ticketsAvailable());
        }
        this.ticketsBooked += quantity;
        this.updatedAt = now;
    }

    public boolean isBookable(Instant now) {
        return !hasStarted(now) && ticketsAvailable() > 0;
    }

    public int ticketsAvailable() {
        return capacity - ticketsBooked;
    }

    public boolean hasStarted(Instant now) {
        return !now.isBefore(startsAt);
    }

    private static void requirePositiveCapacity(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be positive");
        }
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public Instant getStartsAt() { return startsAt; }
    public int getCapacity() { return capacity; }
    public int getTicketsBooked() { return ticketsBooked; }
    public Money getTicketPrice() { return ticketPrice; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
