package com.tidemall.payment.infra;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;

/**
 * Serializes recon mismatch details for the {@code jsonb} column used by the
 * native upsert (Hibernate only maps JSON for entity writes, not for native SQL).
 */
final class ReconReportDetailsJson {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    static String write(List<Map<String, Object>> details) {
        try {
            return MAPPER.writeValueAsString(details == null ? List.of() : details);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("cannot serialize recon report details", ex);
        }
    }

    private ReconReportDetailsJson() {
    }
}
