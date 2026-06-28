package com.raptor.regulatory.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Data @NoArgsConstructor @AllArgsConstructor @Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiErrorResponse {
    private int                       status;
    private String                    errorCode;
    private String                    message;
    private String                    raptorReference;
    private String                    path;
    private Map<String, List<String>> fieldErrors;
    @Builder.Default
    private Instant                   timestamp = Instant.now();
}
