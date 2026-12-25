package com.deepesh.tomatolive;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationState;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = "app.dispatch.worker-enabled=false")
class FlywayMigrationIntegrationTest {

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void appliesMigrationsAndCreatesCoreTables() {
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("7");
        assertThat(jdbcTemplate.queryForList("""
                SELECT column_name FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'orders'
                AND column_name IN ('delivery_latitude', 'delivery_longitude')
                AND is_nullable = 'YES' AND data_type = 'numeric'
                """, String.class)).containsExactlyInAnyOrder("delivery_latitude", "delivery_longitude");
        assertThat(flyway.info().current().getState()).isEqualTo(MigrationState.SUCCESS);

        String[] tables = {
                "users", "restaurants", "orders", "order_items",
                "idempotency_records", "order_status_history", "dispatch_jobs",
                "rider_profiles", "rider_locations", "payment_webhook_events",
                "rider_offers", "order_assignments"
        };
        for (String table : tables) {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM information_schema.columns "
                            + "WHERE table_schema = 'public' AND table_name = ? "
                            + "AND column_name IN ('created_at', 'updated_at')",
                    Integer.class, table);
            assertThat(count).as("created_at and updated_at in %s", table).isEqualTo(2);
        }

        List<String> migrationDescriptions = jdbcTemplate.queryForList(
                "SELECT description FROM flyway_schema_history WHERE version = '1' AND success = true",
                String.class);
        assertThat(migrationDescriptions).containsExactly("create core tables");
    }

    @Test
    void enforcesCriticalDatabaseConstraints() {
        assertThatThrownBy(() -> jdbcTemplate.execute(
                "INSERT INTO idempotency_records "
                        + "(id, customer_id, idempotency_key, request_hash, order_id, response_data) "
                        + "VALUES (gen_random_uuid(), gen_random_uuid(), 'dup', "
                        + "repeat('a', 64), gen_random_uuid(), '{}'::jsonb)"))
                .hasMessageContaining("violates foreign key constraint");

        Integer uniqueConstraints = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM pg_constraint "
                        + "WHERE connamespace = 'public'::regnamespace AND contype = 'u' "
                        + "AND conname IN ('uq_idempotency_customer_key', 'dispatch_jobs_order_id_key', "
                        + "'order_assignments_order_id_key')",
                Integer.class);
        assertThat(uniqueConstraints).isEqualTo(3);

        Integer partialUniqueIndexes = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM pg_indexes WHERE schemaname = 'public' "
                        + "AND indexname = 'uq_rider_offer_one_pending_per_order'",
                Integer.class);
        assertThat(partialUniqueIndexes).isEqualTo(1);

        Integer numericColumns = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM information_schema.columns "
                        + "WHERE table_schema = 'public' AND data_type = 'numeric' "
                        + "AND column_name IN ('total', 'unit_price', 'subtotal')",
                Integer.class);
        assertThat(numericColumns).isEqualTo(3);
    }
}
