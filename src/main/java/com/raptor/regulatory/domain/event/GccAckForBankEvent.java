package com.raptor.regulatory.domain.event;

import com.raptor.regulatory.domain.enums.AcknowledgementStatus;
import lombok.*;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

/**
 * GCC ACK relayed by RAPTOR back to the originating external bank.
 *
 * <p>Flow: ExternalBank → RAPTOR → GCC → PLUTUS → GCC → RAPTOR → ExternalBank
 *
 * <p>Published to a bank-specific reply topic or delivered via callback webhook.</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GccAckForBankEvent implements Serializable {

    private static final long serialVersionUID = 1L;

    private UUID               eventId;
    private String             gccReference;
    private String             raptorReference;
    private String             bankMessageId;
    private AcknowledgementStatus status;
    private String             statusCode;
    private String             statusMessage;

    /** Final settlement reference from the regulatory body (UTR, IMAD, etc.). */
    private String             regulatoryReference;

    private Instant            acknowledgedAt;
    private String             correlationId;
}
