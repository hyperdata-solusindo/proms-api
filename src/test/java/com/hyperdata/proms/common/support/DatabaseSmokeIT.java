package com.hyperdata.proms.common.support;

import static org.assertj.core.api.Assertions.assertThat;

import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class DatabaseSmokeIT extends AbstractIntegrationTest {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("Given Testcontainers PostgreSQL and Liquibase, when context loads, then database is reachable and migrated")
    void shouldConnectToTestcontainersDatabaseAndRunLiquibase() {
        assertThat(dataSource).isNotNull();
        Integer liquibaseCount = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM databasechangelog",
            Integer.class);
        assertThat(liquibaseCount).isNotNull().isPositive();
    }
}
