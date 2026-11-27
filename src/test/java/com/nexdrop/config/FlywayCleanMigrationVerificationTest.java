package com.nexdrop.config;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.output.MigrateResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Validates V1 through V5 Flyway migration integrity against a clean live MySQL
 * database.
 * Executes on MySQL 8.4 LTS to verify DDL syntax, foreign keys, and checksum
 * validation.
 */
@EnabledIfEnvironmentVariable(named = "SPRING_DATASOURCE_URL", matches = ".*mysql.*")
public class FlywayCleanMigrationVerificationTest {

        private static final String CLEAN_DB_URL = "jdbc:mysql://127.0.0.1:3307/nexdrop_clean_test?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";
        private static final String USER = System.getenv().getOrDefault("SPRING_DATASOURCE_USERNAME", "nexdrop_app");
        private static final String PASS = System.getenv("SPRING_DATASOURCE_PASSWORD");

        @Test
        @DisplayName("Verify Flyway V1 through V5 migrations cleanly apply and pass validation on fresh MySQL database")
        void testFlywayCleanMigrationAndValidation() {
                // 1. Configure Flyway for the clean test database
                Flyway flyway = Flyway.configure()
                                .dataSource(CLEAN_DB_URL, USER, PASS)
                                .locations("classpath:db/migration")
                                .cleanDisabled(false)
                                .validateOnMigrate(true)
                                .load();

                // 2. Clean to ensure empty database
                flyway.clean();

                // 3. Execute migrations from scratch
                MigrateResult result = flyway.migrate();
                assertThat(result.success).isTrue();
                assertThat(result.migrationsExecuted).isGreaterThanOrEqualTo(10);

                // 4. Validate migration checksums and integrity
                flyway.validate();

                // 5. Verify all migrations are recorded and applied
                MigrationInfo[] migrations = flyway.info().all();
                assertThat(migrations.length).isGreaterThanOrEqualTo(10);
                for (MigrationInfo info : migrations) {
                        assertThat(info.getState().isApplied()).isTrue();
                }

                // 6. Verify table columns created by V5 on MySQL
                DriverManagerDataSource ds = new DriverManagerDataSource(CLEAN_DB_URL, USER, PASS);
                JdbcTemplate jdbc = new JdbcTemplate(ds);

                Integer initialRevealConsumedCol = jdbc.queryForObject(
                                "SELECT COUNT(*) FROM information_schema.COLUMNS " +
                                                "WHERE TABLE_SCHEMA = 'nexdrop_clean_test' AND TABLE_NAME = 'parcels' AND COLUMN_NAME = 'initial_reveal_consumed'",
                                Integer.class);
                assertThat(initialRevealConsumedCol).isEqualTo(1);

                Integer initialRevealedAtCol = jdbc.queryForObject(
                                "SELECT COUNT(*) FROM information_schema.COLUMNS " +
                                                "WHERE TABLE_SCHEMA = 'nexdrop_clean_test' AND TABLE_NAME = 'parcels' AND COLUMN_NAME = 'initial_revealed_at'",
                                Integer.class);
                assertThat(initialRevealedAtCol).isEqualTo(1);

                Integer initialRevealedStaffCol = jdbc.queryForObject(
                                "SELECT COUNT(*) FROM information_schema.COLUMNS " +
                                                "WHERE TABLE_SCHEMA = 'nexdrop_clean_test' AND TABLE_NAME = 'parcels' AND COLUMN_NAME = 'initial_revealed_by_staff_id'",
                                Integer.class);
                assertThat(initialRevealedStaffCol).isEqualTo(1);

                Integer fkCount = jdbc.queryForObject(
                                "SELECT COUNT(*) FROM information_schema.TABLE_CONSTRAINTS " +
                                                "WHERE CONSTRAINT_SCHEMA = 'nexdrop_clean_test' AND TABLE_NAME = 'parcels' AND CONSTRAINT_NAME = 'fk_parcels_initial_revealed_staff'",
                                Integer.class);
                assertThat(fkCount).isEqualTo(1);
        }
}
