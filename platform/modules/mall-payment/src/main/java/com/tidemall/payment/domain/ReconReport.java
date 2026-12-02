package com.tidemall.payment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "recon_report", schema = "payment")
public class ReconReport {

    @Id
    private UUID id;

    @Column(name = "report_date", nullable = false)
    private LocalDate reportDate;

    @Column(name = "chain_id", nullable = false)
    private long chainId;

    @Column(name = "total_intents", nullable = false)
    private int totalIntents;

    @Column(name = "confirmed_intents", nullable = false)
    private int confirmedIntents;

    @Column(nullable = false)
    private int mismatches;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private List<Map<String, Object>> details = new ArrayList<>();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ReconReport() {
    }

    private ReconReport(LocalDate reportDate, long chainId, int totalIntents, int confirmedIntents,
                        List<Map<String, Object>> details) {
        this.id = UUID.randomUUID();
        this.reportDate = reportDate;
        this.chainId = chainId;
        this.totalIntents = totalIntents;
        this.confirmedIntents = confirmedIntents;
        this.mismatches = details == null ? 0 : details.size();
        this.details = details == null ? new ArrayList<>() : new ArrayList<>(details);
        this.createdAt = Instant.now();
    }

    public static ReconReport create(LocalDate reportDate, long chainId, int totalIntents,
                                     int confirmedIntents, List<Map<String, Object>> details) {
        return new ReconReport(reportDate, chainId, totalIntents, confirmedIntents, details);
    }

    public UUID getId() {
        return id;
    }

    public LocalDate getReportDate() {
        return reportDate;
    }

    public long getChainId() {
        return chainId;
    }

    public int getTotalIntents() {
        return totalIntents;
    }

    public int getConfirmedIntents() {
        return confirmedIntents;
    }

    public int getMismatches() {
        return mismatches;
    }

    public List<Map<String, Object>> getDetails() {
        return List.copyOf(details);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
