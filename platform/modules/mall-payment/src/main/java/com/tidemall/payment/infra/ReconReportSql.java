package com.tidemall.payment.infra;

/**
 * Recon report SQL kept as constants so the JPA repository and the
 * repository-level integration test execute exactly the same statement.
 */
public final class ReconReportSql {

    /**
     * Idempotent write for {@code (report_date, chain_id)}. The unique constraint
     * {@code uq_recon_report} is the arbiter, so concurrent runs (worker + manual
     * trigger) converge on a single row instead of raising a duplicate key error.
     * {@code created_at} intentionally stays at the first insertion time; only the
     * aggregates and the mismatch details are replaced by a re-run.
     */
    public static final String UPSERT_BY_DATE_AND_CHAIN = """
            INSERT INTO payment.recon_report
                (id, report_date, chain_id, total_intents, confirmed_intents, mismatches, details, created_at)
            VALUES
                (:id, :reportDate, :chainId, :totalIntents, :confirmedIntents, :mismatches,
                 CAST(:details AS jsonb), now())
            ON CONFLICT (report_date, chain_id)
            DO UPDATE SET total_intents     = EXCLUDED.total_intents,
                          confirmed_intents = EXCLUDED.confirmed_intents,
                          mismatches        = EXCLUDED.mismatches,
                          details           = EXCLUDED.details
            """;

    private ReconReportSql() {
    }
}
