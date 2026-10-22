package com.ticketing;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(properties = {"app.admin.username=admin", "app.admin.password=test"})
@Import(TestcontainersConfiguration.class)
class TicketingApplicationIT {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void startsAndAppliesAllMigrationsSuccessfully() {
        List<Boolean> results = jdbc.queryForList(
                "select success from flyway_schema_history where version is not null order by installed_rank",
                Boolean.class);

        assertThat(results).isNotEmpty().allMatch(Boolean.TRUE::equals);
        assertThat(jdbc.queryForObject("select current_setting('server_version_num')::int / 10000", Integer.class))
                .isEqualTo(18);
    }
}
