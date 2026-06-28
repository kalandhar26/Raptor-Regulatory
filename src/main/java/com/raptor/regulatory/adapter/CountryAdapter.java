package com.raptor.regulatory.adapter;

import com.raptor.regulatory.domain.enums.RegulatoryBody;
import com.raptor.regulatory.domain.model.RegulatoryMessage;

/**
 * Strategy interface for country-specific regulatory processing.
 *
 * <p>Each regulatory body (RBIIND, NPPAUS, FEDWIRE, BACS) has its own adapter
 * that encapsulates:
 * <ul>
 *   <li>Parsing the wire-format payload (ISO 20022, FEDWIRE XML, BACS STD18)</li>
 *   <li>Validating country-specific business rules</li>
 *   <li>Simulating submission to the regulatory body</li>
 *   <li>Generating a country-specific settlement reference</li>
 * </ul>
 *
 * <p>The {@link com.raptor.regulatory.routing.CountryAdapterRegistry} selects
 * the correct adapter at runtime based on the message's {@link RegulatoryBody}.
 */
public interface CountryAdapter {

    /** Returns the regulatory body this adapter handles. */
    RegulatoryBody supports();

    /**
     * Returns the ISO 3166-1 alpha-2 country code for this adapter.
     * e.g. "IN", "AU", "US", "GB"
     */
    String countryCode();

    /**
     * Parses the raw wire-format payload and populates the message's
     * normalised fields. Throws {@link AdapterException} if parsing fails.
     */
    void parsePayload(RegulatoryMessage message);

    /**
     * Validates country-specific business rules on the parsed message.
     * e.g. IFSC format for RBI, BSB for NPP, ABA routing for FEDWIRE, Sort Code for BACS.
     */
    void validate(RegulatoryMessage message);

    /**
     * Submits the parsed, validated message to the regulatory body system.
     * In production this calls the real API / file transfer system.
     * Returns the regulatory reference number (UTR, IMAD, EndToEndId, etc.).
     */
    AdapterResult submit(RegulatoryMessage message);

    /**
     * Generates the ACK payload to send back to GCC for a successfully settled message.
     */
    String generateSettlementReference(RegulatoryMessage message);
}
