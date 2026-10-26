package com.ticketing.event.infrastructure;

import com.ticketing.event.domain.Performer;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PerformerRepository extends JpaRepository<Performer, Long> {
}
