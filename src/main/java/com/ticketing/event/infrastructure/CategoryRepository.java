package com.ticketing.event.infrastructure;

import com.ticketing.event.domain.Category;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<Category, Long> {
}
