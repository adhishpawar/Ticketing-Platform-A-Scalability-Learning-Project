package com.ticketing.booking.infrastructure;

import java.util.Optional;

import com.ticketing.booking.domain.Booking;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    Optional<Booking> findByReference(String reference);
}
