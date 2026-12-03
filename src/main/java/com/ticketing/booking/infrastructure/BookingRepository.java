package com.ticketing.booking.infrastructure;

import java.util.Optional;

import com.ticketing.booking.domain.Booking;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    Optional<Booking> findByReference(String reference);

    /** A customer's history, newest first; {@code id} breaks ties so pages stay stable. */
    Page<Booking> findByCustomerIdOrderByCreatedAtDescIdDesc(long customerId, Pageable pageable);
}
