package com.raptor.regulatory.domain.event;

import com.raptor.regulatory.domain.enums.AcknowledgementStatus;
import com.raptor.regulatory.domain.enums.RegulatoryBody;
import lombok.*;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

/**
 * ACK event published by RAPTOR to {@code gcc.regulatory.ack.inbound}.
 *
 * <p>GCC's {@code RegulatoryAckConsumer} deserialises this to update the
 * {@code ClearingMessage} status and forward the final result to PLUTUS.</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RaptorAckToGccEvent implements Serializable {

    private static final long serialVersionUID = 1L;

    private UUID               eventId;
    private String             raptorReference;
    private String             gccReference;
    private String             plutusReference;
    private RegulatoryBody     regulatoryBody;
    private AcknowledgementStatus status;
    private String             statusCode;
    private String             statusMessage;

    /** Country-specific settlement reference (UTR, IMAD, NPP EndToEndId, BACS ref). */
    private String             regulatoryReference;

    /** Raw XML snippet from the regulatory body for audit purposes. */
    private String             rawRegulatoryResponse;

    private Instant            regulatoryTimestamp;
    private Instant            processedAt;
    private String             correlationId;

    // Only set when status == ERROR or REJECTED
    private String             errorCode;
    private String             errorDescription;
}
