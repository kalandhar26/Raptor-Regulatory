package com.raptor.regulatory.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.*;

/**
 * Request body for manual message retry operations (ops/admin).
 */
@Data @NoArgsConstructor @AllArgsConstructor @Builder
@Schema(description = "Retry a failed regulatory message")
public class MessageRetryRequest {

    @Size(max = 500)
    @Schema(description = "Reason for retry (for audit log)", example = "Transient network error resolved")
    @Builder.Default
    private String reason = "Manual retry by operator";
}