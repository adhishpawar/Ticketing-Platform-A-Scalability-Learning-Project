package com.ticketing;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/**
 * Module boundaries (docs/02-stage-1-plan.md §7, AC7): a module's root package is its public
 * contract; its sub-packages are internal to it. No cycles between modules.
 */
class ModuleStructureTest {

    static final ApplicationModules MODULES = ApplicationModules.of(TicketingApplication.class);

    @Test
    void detectsTheExpectedModules() {
        assertThat(MODULES.stream().map(module -> module.getIdentifier().toString()))
                .containsExactlyInAnyOrder("booking", "customer", "event", "shared");
    }

    @Test
    void modulesRespectTheirBoundaries() {
        MODULES.verify();
    }
}
