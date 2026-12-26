package com.jukebox.live.migration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration test for Flyway migrations V1-V7 against PostgreSQL.
 *
 * This test uses Testcontainers to create a disposable PostgreSQL instance,
 * runs all Flyway migrations, and verifies the resulting schema matches
 * the JPA entity mappings.
 *
 * CRITICAL: This test MUST ONLY use the Testcontainers container.
 * It must NEVER connect to local jukebox_live_dev, Neon, or any hosted database.
 */
@Testcontainers
public class PostgresMigrationIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("jukebox_test")
            .withUsername("testuser")
            .withPassword("testpass");

    private JdbcTemplate jdbcTemplate;
    private Flyway flyway;

    @BeforeEach
    public void setUp() {
        // Verify we are using Testcontainers PostgreSQL, not local or hosted
        String jdbcUrl = postgres.getJdbcUrl();
        assertThat(jdbcUrl).contains("localhost");
        assertThat(jdbcUrl).doesNotContain("jukebox_live_dev");
        assertThat(jdbcUrl).doesNotContain("neon");
        assertThat(jdbcUrl).doesNotContain(":5432/"); // Not default PostgreSQL port
        assertThat(jdbcUrl).contains("/jukebox_test"); // Our test database name

        // Create datasource from Testcontainers container using JDBC URL
        org.apache.commons.dbcp2.BasicDataSource dataSource = new org.apache.commons.dbcp2.BasicDataSource();
        dataSource.setUrl(postgres.getJdbcUrl());
        dataSource.setUsername(postgres.getUsername());
        dataSource.setPassword(postgres.getPassword());
        dataSource.setDriverClassName("org.postgresql.Driver");
        jdbcTemplate = new JdbcTemplate(dataSource);

        // Configure Flyway to use the Testcontainers datasource
        flyway = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration")
                .baselineOnMigrate(true)
                .cleanDisabled(false)
                .load();
    }

    @AfterEach
    public void tearDown() {
        // Clean up Flyway schema
        if (flyway != null) {
            flyway.clean();
        }
    }

    @Test
    public void testFlywayMigrations_V1ThroughV7_CompleteSuccessfully() {
        // Run all migrations
        flyway.migrate();

        // Verify migrations were applied by checking schema history
        List<String> migrationVersions = jdbcTemplate.queryForList(
                "SELECT version FROM flyway_schema_history ORDER BY installed_rank",
                String.class
        );

        // Verify all 7 migrations (V1 through V7) were applied
        assertThat(migrationVersions).hasSize(7);
        assertThat(migrationVersions).containsExactly("1", "2", "3", "4", "5", "6", "7");

        // Verify Flyway schema history table exists
        List<String> tables = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'",
                String.class
        );
        assertThat(tables).contains("flyway_schema_history");
    }

    @Test
    public void testCreditTransactions_VersionColumn_ExistsAndNotNull() {
        flyway.migrate();

        // Verify version column exists by querying information_schema
        String columnExists = jdbcTemplate.queryForObject(
                "SELECT column_name FROM information_schema.columns " +
                "WHERE table_name = 'credit_transactions' AND column_name = 'version'",
                String.class
        );
        assertThat(columnExists).isEqualTo("version");

        // Verify version column is NOT NULL
        String nullable = jdbcTemplate.queryForObject(
                "SELECT is_nullable FROM information_schema.columns " +
                "WHERE table_name = 'credit_transactions' AND column_name = 'version'",
                String.class
        );
        assertThat(nullable).isEqualTo("NO");

        // Verify version column is BIGINT
        String columnType = jdbcTemplate.queryForObject(
                "SELECT data_type FROM information_schema.columns " +
                "WHERE table_name = 'credit_transactions' AND column_name = 'version'",
                String.class
        );
        assertThat(columnType).isEqualTo("bigint");
    }

    @Test
    public void testUsers_CreditsColumn_IsNotNull() {
        flyway.migrate();

        // Verify credits column is NOT NULL
        String nullable = jdbcTemplate.queryForObject(
                "SELECT is_nullable FROM information_schema.columns " +
                "WHERE table_name = 'users' AND column_name = 'credits'",
                String.class
        );
        assertThat(nullable).isEqualTo("NO");
    }

    @Test
    public void testParties_HostUserIdColumn_IsNotNull() {
        flyway.migrate();

        // Verify host_user_id column is NOT NULL
        String nullable = jdbcTemplate.queryForObject(
                "SELECT is_nullable FROM information_schema.columns " +
                "WHERE table_name = 'parties' AND column_name = 'host_user_id'",
                String.class
        );
        assertThat(nullable).isEqualTo("NO");
    }

    @Test
    public void testParties_PartyIpColumn_IsVarchar45() {
        flyway.migrate();

        // Verify party_ip column is VARCHAR(45)
        String columnType = jdbcTemplate.queryForObject(
                "SELECT data_type FROM information_schema.columns " +
                "WHERE table_name = 'parties' AND column_name = 'party_ip'",
                String.class
        );
        assertThat(columnType).isEqualTo("character varying");

        Integer characterMaximumLength = jdbcTemplate.queryForObject(
                "SELECT character_maximum_length FROM information_schema.columns " +
                "WHERE table_name = 'parties' AND column_name = 'party_ip'",
                Integer.class
        );
        assertThat(characterMaximumLength).isEqualTo(45);
    }

    @Test
    public void testPartyGuests_JoinedIpColumn_IsVarchar45() {
        flyway.migrate();

        // Verify joined_ip column is VARCHAR(45)
        String columnType = jdbcTemplate.queryForObject(
                "SELECT data_type FROM information_schema.columns " +
                "WHERE table_name = 'party_guests' AND column_name = 'joined_ip'",
                String.class
        );
        assertThat(columnType).isEqualTo("character varying");

        Integer characterMaximumLength = jdbcTemplate.queryForObject(
                "SELECT character_maximum_length FROM information_schema.columns " +
                "WHERE table_name = 'party_guests' AND column_name = 'joined_ip'",
                Integer.class
        );
        assertThat(characterMaximumLength).isEqualTo(45);
    }

    @Test
    public void testCreditTransactions_Description_SupportsLongText() {
        flyway.migrate();

        // Verify description column is TEXT (unlimited length)
        String columnType = jdbcTemplate.queryForObject(
                "SELECT data_type FROM information_schema.columns " +
                "WHERE table_name = 'credit_transactions' AND column_name = 'description'",
                String.class
        );
        assertThat(columnType).isEqualTo("text");

        // Insert a description longer than 255 characters
        String longDescription = "Queued: " + "A".repeat(300);
        jdbcTemplate.update(
                "INSERT INTO credit_transactions (id, user_id, party_id, amount, type, description, created_at) " +
                "VALUES (gen_random_uuid(), NULL, NULL, -1, 'SPEND', ?, NOW())",
                longDescription
        );

        // Verify the description was stored completely
        String retrievedDescription = jdbcTemplate.queryForObject(
                "SELECT description FROM credit_transactions WHERE type = 'SPEND'",
                String.class
        );
        assertThat(retrievedDescription).isEqualTo(longDescription);
        assertThat(retrievedDescription.length()).isGreaterThan(255);
    }

    @Test
    public void testAllExpectedTablesExist() {
        flyway.migrate();

        List<String> tables = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public' ORDER BY table_name",
                String.class
        );

        assertThat(tables).containsExactlyInAnyOrder(
                "credit_transactions",
                "parties",
                "party_guests",
                "queue",
                "tracks",
                "users",
                "flyway_schema_history"
        );
    }

    @Test
    public void testForeignKeysExist() {
        flyway.migrate();

        // Verify parties.host_user_id references users(id)
        Integer fkCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.table_constraints tc " +
                "JOIN information_schema.key_column_usage kcu ON tc.constraint_name = kcu.constraint_name " +
                "WHERE tc.table_name = 'parties' AND kcu.column_name = 'host_user_id' AND tc.constraint_type = 'FOREIGN KEY'",
                Integer.class
        );
        assertThat(fkCount).isEqualTo(1);

        // Verify credit_transactions.user_id references users(id)
        fkCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.table_constraints tc " +
                "JOIN information_schema.key_column_usage kcu ON tc.constraint_name = kcu.constraint_name " +
                "WHERE tc.table_name = 'credit_transactions' AND kcu.column_name = 'user_id' AND tc.constraint_type = 'FOREIGN KEY'",
                Integer.class
        );
        assertThat(fkCount).isEqualTo(1);
    }
}
