package com.raptor.regulatory.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.raptor.regulatory.domain.enums.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Data @NoArgsConstructor @AllArgsConstructor @Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class MessageStatusResponse {
    private UUID           id;
    private String         raptorReference;
    private String         gccReference;
    private String         plutusReference;
    private String         externalReference;
    private MessageDirection direction;
    private MessageStatus  status;
    private RegulatoryBody regulatoryBody;
    private String         countryCode;
    private MessageFormat  messageFormat;
    private BigDecimal     amount;
    private String         currency;
    private String         transactionType;
    private AcknowledgementStatus ackStatus;
    private String         ackCode;
    private String         ackMessage;
    private Instant        ackSentAt;
    private Instant        regulatorySettledAt;
    private String         failureReason;
    private int            retryCount;
    private Instant        createdAt;
    private Instant        updatedAt;
    private Instant        completedAt;
}
