package com.raptor.regulatory.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.*;

import java.time.Instant;
import java.util.Map;

/**
 * Per-country throughput stats returned by the stats endpoint.
 */
@Data @NoArgsConstructor @AllArgsConstructor @Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CountryStatsResponse {

    private Instant reportedAt;
    private String  windowDescription;

    /** Key = regulatory body name (RBIIND, NPPAUS, FEDWIRE, BACS). */
    private Map<String, BodyStats> stats;

    @Data @NoArgsConstructor @AllArgsConstructor @Builder
    public static class BodyStats {
        private String regulatoryBody;
        private String countryCode;
        private long   received;
        private long   settled;
        private long   failed;
        private long   pending;
        private long   rejected;
    }
}