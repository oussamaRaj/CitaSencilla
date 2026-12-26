package com.citafacil;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

class BackendApplicationTests extends IntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    // Si las tablas de db/migration no coinciden con las entidades, la aplicación no arranca
    @Test
    void startsOnAnEmptyDatabase() {
        Integer applied = jdbc.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE success", Integer.class);

        assertThat(applied).isPositive();
    }
}
