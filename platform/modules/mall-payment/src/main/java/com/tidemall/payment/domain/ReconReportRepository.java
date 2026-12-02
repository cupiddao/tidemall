package com.tidemall.payment.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.Optional;

public interface ReconReportRepository {

    Optional<ReconReport> findByReportDateAndChainId(LocalDate reportDate, long chainId);

    Page<ReconReport> findByReportDateBetween(LocalDate from, LocalDate to, Pageable pageable);

    /**
     * Inserts the report for its {@code (reportDate, chainId)} or replaces the
     * aggregates/details of the existing row. Implementations must be atomic
     * (single statement or row lock) so that concurrent runs for the same day
     * cannot race a read-then-write and violate the unique constraint.
     *
     * @return number of rows written
     */
    int upsert(ReconReport report);
}
