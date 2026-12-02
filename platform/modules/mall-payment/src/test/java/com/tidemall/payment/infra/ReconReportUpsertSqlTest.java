package com.tidemall.payment.infra;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Executes the exact production upsert statement ({@link ReconReportSql}) against
 * PostgreSQL, covering the unique constraint and concurrent re-run behaviour that
 * a mocked unit test cannot exercise. Skipped when Docker is not available.
 */
@Testcontainers(disabledWithoutDocker = true)
class ReconReportUpsertSqlTest {

    /**
     * Mirrors {@code V7__init_payment.sql} for {@code payment.recon_report}; the
     * schema is not migrated here because the module does not own Flyway.
     */
    private static final String DDL = """
            CREATE SCHEMA IF NOT EXISTS payment;
            CREATE TABLE payment.recon_report (
                id                UUID PRIMARY KEY,
                report_date       DATE        NOT NULL,
                chain_id          BIGINT      NOT NULL,
                total_intents     INT         NOT NULL,
                confirmed_intents INT         NOT NULL,
                mismatches        INT         NOT NULL,
                details           JSONB       NOT NULL DEFAULT '[]'::jsonb,
                created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
                CONSTRAINT uq_recon_report UNIQUE (report_date, chain_id)
            )
            """;

    private static final long CHAIN_ID = 97L;

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    private static NamedParameterJdbcTemplate jdbc;

    @BeforeAll
    static void createSchema() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = new NamedParameterJdbcTemplate(dataSource);
        try (Connection connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = connection.createStatement()) {
            statement.execute(DDL);
        } catch (Exception ex) {
            throw new IllegalStateException("cannot create payment.recon_report", ex);
        }
    }

    @Test
    void upsertReplacesExistingRowForSameDateAndChain() {
        LocalDate date = LocalDate.of(2026, 11, 2);
        UUID firstId = UUID.randomUUID();

        assertThat(upsert(firstId, date, 1, 1, 0, "[]")).isEqualTo(1);
        Map<String, Object> inserted = jdbc.queryForMap(
                "select id, created_at from payment.recon_report where report_date = :date",
                Map.of("date", date));

        assertThat(upsert(UUID.randomUUID(), date, 5, 4, 1, "[{\"orderNo\":\"TM1\"}]")).isEqualTo(1);

        assertThat(count(date)).isEqualTo(1);
        Map<String, Object> updated = jdbc.queryForMap("""
                select id, created_at, total_intents, confirmed_intents, mismatches, details::text as details
                  from payment.recon_report
                 where report_date = :date
                """, Map.of("date", date));
        assertThat(updated.get("id")).isEqualTo(firstId);
        assertThat(updated.get("created_at")).isEqualTo(inserted.get("created_at"));
        assertThat(updated.get("total_intents")).isEqualTo(5);
        assertThat(updated.get("confirmed_intents")).isEqualTo(4);
        assertThat(updated.get("mismatches")).isEqualTo(1);
        assertThat((String) updated.get("details")).contains("TM1");
    }

    @Test
    void concurrentUpsertsForSameDayKeepOneRowWithoutUniqueViolation() throws Exception {
        LocalDate date = LocalDate.of(2026, 11, 3);
        int writers = 8;
        ExecutorService pool = Executors.newFixedThreadPool(writers);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < writers; i++) {
                int ordinal = i;
                futures.add(pool.submit(() -> {
                    start.await(10, TimeUnit.SECONDS);
                    return upsert(UUID.randomUUID(), date, 10 + ordinal, 9 + ordinal, 0,
                            "[{\"orderNo\":\"TM" + ordinal + "\"}]");
                }));
            }
            start.countDown();
            for (Future<Integer> future : futures) {
                assertThat(future.get(15, TimeUnit.SECONDS)).isEqualTo(1);
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(count(date)).isEqualTo(1);
        Map<String, Object> row = jdbc.queryForMap("""
                select total_intents, confirmed_intents, details::text as details
                  from payment.recon_report
                 where report_date = :date
                """, Map.of("date", date));
        // last writer wins, but exactly one of the concurrent snapshots is stored
        assertThat((Integer) row.get("total_intents")).isBetween(10, 10 + writers - 1);
        assertThat((String) row.get("details")).startsWith("[{\"orderNo\":\"TM");
    }

    private int count(LocalDate date) {
        Integer count = jdbc.queryForObject(
                "select count(*) from payment.recon_report where report_date = :date",
                Map.of("date", date), Integer.class);
        return count == null ? 0 : count;
    }

    private int upsert(UUID id, LocalDate date, int total, int confirmed, int mismatches, String details) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("reportDate", date)
                .addValue("chainId", CHAIN_ID)
                .addValue("totalIntents", total)
                .addValue("confirmedIntents", confirmed)
                .addValue("mismatches", mismatches)
                .addValue("details", details);
        return jdbc.update(ReconReportSql.UPSERT_BY_DATE_AND_CHAIN, params);
    }
}
