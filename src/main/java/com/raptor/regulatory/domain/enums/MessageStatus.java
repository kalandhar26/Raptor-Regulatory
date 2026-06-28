package com.raptor.regulatory.domain.enums;

/**
 * Full lifecycle of a regulatory message inside RAPTOR.
 *
 * <p>Two flows share this lifecycle:
 * <ul>
 *   <li>GCC→RAPTOR→RegulatoryBody (outbound)</li>
 *   <li>ExternalBank→RAPTOR→GCC  (inbound)</li>
 * </ul>
 */
public enum MessageStatus {
    // ── Inbound from GCC (outbound flow) ─────────────────────────────────────
    RECEIVED_FROM_GCC,       // Message received on country queue from GCC
    PARSING,                 // Parsing wire format (ISO 20022 / FEDWIRE XML / STD18)
    PARSED,                  // Successfully parsed into RAPTOR domain model
    VALIDATING,              // Country-specific validation rules
    VALIDATED,               // Passed validation
    PROCESSING,              // Country adapter processing (sending to regulatory body)
    SUBMITTED,               // Sent to regulatory body system
    ACK_PENDING,             // Awaiting ACK from regulatory body
    SETTLED,                 // Final settlement confirmed by regulatory body
    REJECTED_BY_REGULATORY,  // Regulatory body rejected the message
    RETURNED,                // Regulatory body returned the message

    // ── Inbound from External Bank (inbound flow) ─────────────────────────────
    RECEIVED_FROM_BANK,      // Message received from external bank
    NORMALISING,             // Converting bank format → GCC format
    NORMALISED,              // Normalisation complete
    FORWARDED_TO_GCC,        // Forwarded to GCC
    GCC_ACK_RECEIVED,        // GCC acknowledged receipt

    // ── Terminal / Error ──────────────────────────────────────────────────────
    FAILED,
    COMPENSATING,
    COMPENSATED,
    TIMEOUT
}
