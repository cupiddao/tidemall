package com.tidemall.payment.infra;

import com.tidemall.payment.domain.ReconReport;
import com.tidemall.payment.domain.ReconReportRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface JpaReconReportRepository extends JpaRepository<ReconReport, UUID>, ReconReportRepository {

    @Override
    Optional<ReconReport> findByReportDateAndChainId(LocalDate reportDate, long chainId);

    @Override
    Page<ReconReport> findByReportDateBetween(LocalDate from, LocalDate to, Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = ReconReportSql.UPSERT_BY_DATE_AND_CHAIN, nativeQuery = true)
    int upsertRow(@Param("id") UUID id,
                  @Param("reportDate") LocalDate reportDate,
                  @Param("chainId") long chainId,
                  @Param("totalIntents") int totalIntents,
                  @Param("confirmedIntents") int confirmedIntents,
                  @Param("mismatches") int mismatches,
                  @Param("details") String details);

    /**
     * Single-statement {@code INSERT ... ON CONFLICT}: the database unique key
     * {@code (report_date, chain_id)} decides insert vs. update, so two runs for the
     * same day serialize on the row lock instead of racing a check-then-insert.
     */
    @Override
    default int upsert(ReconReport report) {
        return upsertRow(report.getId(), report.getReportDate(), report.getChainId(),
                report.getTotalIntents(), report.getConfirmedIntents(), report.getMismatches(),
                ReconReportDetailsJson.write(report.getDetails()));
    }
}
