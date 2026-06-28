package com.raptor.regulatory.adapter.npp;

import com.raptor.regulatory.adapter.*;
import com.raptor.regulatory.domain.enums.MessageFormat;
import com.raptor.regulatory.domain.enums.RegulatoryBody;
import com.raptor.regulatory.domain.model.RegulatoryMessage;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * NPP Australia (NPPAUS) Adapter.
 *
 * <p>Handles ISO 20022 pacs.008 messages for Australia's New Payments Platform (NPP).
 * NPP is a real-time payment system; most transactions settle within 30 seconds.
 *
 * <p>Key NPP concepts:
 * <ul>
 *   <li>BSB (Bank-State-Branch): 6-digit Australian routing code (XXX-XXX)</li>
 *   <li>PayID: A proxy address (phone, email, ABN) linked to a bank account</li>
 *   <li>Osko overlay: NPP's overlay service for fast transfers with rich data</li>
 *   <li>EndToEndId: NPP's settlement reference</li>
 *   <li>Max AUD 999,999,999 per transaction; no minimum</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NppAustraliaAdapter extends BaseCountryAdapter {

    private static final BigDecimal NPP_MAX      = new BigDecimal("999999999.00");
    private static final String     BSB_PATTERN  = "^\\d{3}-?\\d{3}$";

    private final MeterRegistry meterRegistry;

    @Override public RegulatoryBody supports() { return RegulatoryBody.NPPAUS; }
    @Override public String countryCode()       { return "AU"; }

    @Override
    public void parsePayload(RegulatoryMessage message) {
        logAdapterStart(message, "NPP");
        String xml = message.getRawInboundPayload();
        if (xml == null || xml.isBlank()) {
            throw new AdapterException("Empty payload", RegulatoryBody.NPPAUS,
                message.getRaptorReference(), "PARSE");
        }
        message.setMessageFormat(MessageFormat.ISO20022_XML);

        // Extract NPP-relevant fields from pacs.008
        String endToEndId = extractXmlElement(xml, "EndToEndId");
        String ccy        = extractXmlAttribute(xml, "TtlIntrBkSttlmAmt", "Ccy");
        String amount     = extractXmlElement(xml, "TtlIntrBkSttlmAmt");

        if (endToEndId != null) message.setExternalReference(endToEndId);
        if (!"AUD".equals(ccy) && ccy != null) message.setCurrency(ccy);
        if (amount != null) {
            try { message.setAmount(new BigDecimal(amount.trim())); }
            catch (NumberFormatException ignored) {}
        }

        log.debug("[NPP] Parsed | endToEndId={} | amount={} AUD", endToEndId, amount);
    }

    @Override
    public void validate(RegulatoryMessage message) {
        // Currency check
        if (!"AUD".equals(message.getCurrency())) {
            throw new AdapterException(
                "NPP only accepts AUD; got " + message.getCurrency(),
                RegulatoryBody.NPPAUS, message.getRaptorReference(), "VALIDATE");
        }
        // Amount limit
        if (message.getAmount().compareTo(NPP_MAX) > 0) {
            throw new AdapterException(
                "Amount exceeds NPP limit AUD 999,999,999; received " + message.getAmount(),
                RegulatoryBody.NPPAUS, message.getRaptorReference(), "VALIDATE");
        }
        // BSB format (stored in senderBankCode / receiverBankCode)
        validateBsb(message.getSenderBankCode(),   "sender",   message);
        validateBsb(message.getReceiverBankCode(), "receiver", message);

        log.debug("[NPP] Validated | raptorRef={} | amount={} AUD",
            message.getRaptorReference(), message.getAmount());
    }

    @Override
    public AdapterResult submit(RegulatoryMessage message) {
        log.info("[NPP] Submitting to NPP | raptorRef={} | amount={} AUD",
            message.getRaptorReference(), message.getAmount());

        // In production: call NPP via SWIFT gpi or direct NPP gateway
        String nppRef = generateDatedReference("NPP", 12);
        String rawAck = buildNppAck(message, nppRef);

        meterRegistry.counter("raptor.npp.submission.success").increment();

        AdapterResult result = AdapterResult.settled(nppRef, "ACSP", rawAck);
        logAdapterComplete(message, "NPP", result);
        return result;
    }

    @Override
    public String generateSettlementReference(RegulatoryMessage message) {
        return generateDatedReference("NPP", 12);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void validateBsb(String bsb, String party, RegulatoryMessage message) {
        if (bsb == null || bsb.isBlank()) return; // BSB optional if BIC provided
        String normalised = bsb.replace("-", "");
        if (!normalised.matches("^\\d{6}$")) {
            throw new AdapterException(
                "Invalid " + party + " BSB: " + bsb + " (expected XXX-XXX or 6 digits)",
                RegulatoryBody.NPPAUS, message.getRaptorReference(), "VALIDATE");
        }
    }

    private String buildNppAck(RegulatoryMessage message, String nppRef) {
        return """
            <?xml version="1.0" encoding="UTF-8"?>
            <Document xmlns="urn:iso:std:iso:20022:tech:xsd:pacs.002.001.10">
              <FIToFIPmtStsRpt>
                <GrpHdr>
                  <MsgId>%s</MsgId>
                  <CreDtTm>%s</CreDtTm>
                </GrpHdr>
                <TxInfAndSts>
                  <OrgnlEndToEndId>%s</OrgnlEndToEndId>
                  <TxSts>ACSP</TxSts>
                  <AccptncDtTm>%s</AccptncDtTm>
                  <StsRsnInf><Rsn><Cd>ACSP</Cd></Rsn></StsRsnInf>
                  <NPPSettlementId>%s</NPPSettlementId>
                  <ServiceLevel>X2P1</ServiceLevel>
                </TxInfAndSts>
              </FIToFIPmtStsRpt>
            </Document>
            """.formatted(
                "NPP-ACK-" + nppRef, Instant.now(),
                message.getPlutusReference(), Instant.now(), nppRef);
    }
}
