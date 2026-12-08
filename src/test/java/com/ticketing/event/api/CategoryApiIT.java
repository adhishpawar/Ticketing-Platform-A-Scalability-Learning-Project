package com.ticketing.event.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import com.ticketing.support.ApiIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CategoryApiIT extends ApiIntegrationTest {

    @BeforeEach
    void clean() {
        deleteAllData();
    }

    @Test
    void aCategoryNameCanBeUsedOnlyOnce() {
        assertThat(adminPost("/api/admin/categories", Map.of("name", "Concerts")).status()).isEqualTo(201);

        Response again = adminPost("/api/admin/categories", Map.of("name", "Concerts"));

        assertThat(again.status()).isEqualTo(409);
        assertThat(again.body().get("code").asString()).isEqualTo("CATEGORY_EXISTS");
        assertThat(jdbc.queryForObject("select count(*) from category where name = 'Concerts'", Integer.class)).isEqualTo(1);
    }
}
