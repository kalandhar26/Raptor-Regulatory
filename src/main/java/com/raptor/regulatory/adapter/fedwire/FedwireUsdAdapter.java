package com.raptor.regulatory.adapter.fedwire;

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
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * FEDWIRE USA Adapter.
 *
 * <p>Handles proprietary FEDWIRE XML messages for the US Federal Reserve
 * Fedwire Funds Service — high-value, same-day USD settlements.
 *
 * <p>Key FEDWIRE concepts:
 * <ul>
 *   <li>ABA routing number: 9-digit bank routing code (validated by Luhn-like check)</li>
 *   <li>IMAD: Input Message Accountability Data — Fedwire's unique transaction ref</li>
 *   <li>OMAD: Output Message Accountability Data — returned by Fed when settled</li>
 *   <li>TypeCode 1000: customer funds transfer; 1500: bank-to-bank</li>
 *   <li>Business hours: 21:00 ET Sunday – 18:30 ET Friday</li>
 *   <li>Minimum: $1 USD; no maximum (but high-value = CHIPS for >$1B)</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FedwireUsdAdapter extends BaseCountryAdapter {

    private static final ZoneId ET = ZoneId.of("America/New_York");
    private static final DateTimeFormatter IMAD_FMT =
        DateTimeFormatter.ofPattern("MMddyyyy").withZone(ET);

    private final MeterRegistry meterRegistry;

    @Override public RegulatoryBody supports() { return RegulatoryBody.FEDWIRE; }
    @Override public String countryCode()       { return "US"; }

    @Override
    public void parsePayload(RegulatoryMessage message) {
        logAdapterStart(message, "FEDWIRE");
        String xml = message.getRawInboundPayload();
        if (xml == null || xml.isBlank()) {
            throw new AdapterException("Empty FEDWIRE XML", RegulatoryBody.FEDWIRE,
                message.getRaptorReference(), "PARSE");
        }
        message.setMessageFormat(MessageFormat.FEDWIRE_XML);

        // Extract from FEDWIRE XML
        String typeCode      = extractXmlElement(xml, "TypeCode");
        String amountStr     = extractXmlElement(xml, "Amount");
        String senderAba     = extractXmlElement(xml, "RoutingNumber");
        String gccRef        = extractXmlElement(xml, "GCCReference");
        String plutusRef     = extractXmlElement(xml, "SourceReference");

        if (amountStr != null) {
            try {
                // FEDWIRE amounts in cents → convert to dollars
                BigDecimal cents = new BigDecimal(amountStr.trim());
                message.setAmount(cents.divide(BigDecimal.valueOf(100)));
            } catch (NumberFormatException ignored) {}
        }
        if (senderAba != null) message.setSenderBankCode(senderAba);
        if (gccRef != null && message.getGccReference() == null)
            message.setGccReference(gccRef);

        log.debug("[FEDWIRE] Parsed | typeCode={} | amount={} USD (from {} cents)",
            typeCode, message.getAmount(), amountStr);
    }

    @Override
    public void validate(RegulatoryMessage message) {
        if (!"USD".equals(message.getCurrency())) {
            throw new AdapterException(
                "FEDWIRE only accepts USD; got " + message.getCurrency(),
                RegulatoryBody.FEDWIRE, message.getRaptorReference(), "VALIDATE");
        }
        if (message.getAmount() == null || message.getAmount().compareTo(BigDecimal.ONE) < 0) {
            throw new AdapterException(
                "FEDWIRE minimum is $1 USD",
                RegulatoryBody.FEDWIRE, message.getRaptorReference(), "VALIDATE");
        }
        // Validate ABA routing number (9 digits)
        String aba = message.getSenderBankCode();
        if (aba != null && !aba.matches("^\\d{9}$")) {
            throw new AdapterException(
                "Invalid ABA routing number: " + aba + " (must be 9 digits)",
                RegulatoryBody.FEDWIRE, message.getRaptorReference(), "VALIDATE");
        }

        log.debug("[FEDWIRE] Validated | raptorRef={}", message.getRaptorReference());
    }

    @Override
    public AdapterResult submit(RegulatoryMessage message) {
        log.info("[FEDWIRE] Submitting to Fedwire | raptorRef={} | amount={} USD",
            message.getRaptorReference(), message.getAmount());

        // In production: submit via Fedwire API (FedLine Advantage / FedLine Web)
        String imad = generateImad();
        String omad = generateOmad();
        String rawAck = buildFedwireSettlementMsg(message, imad, omad);

        meterRegistry.counter("raptor.fedwire.submission.success").increment();

        AdapterResult result = AdapterResult.settled(imad, "FFDA", rawAck);
        logAdapterComplete(message, "FEDWIRE", result);
        return result;
    }

    @Override
    public String generateSettlementReference(RegulatoryMessage message) {
        return generateImad();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    /** IMAD format: MMDDYYYYFEDSSSSSSSSSss */
    private String generateImad() {
        return IMAD_FMT.format(Instant.now())
            + "FED" + generateReference("", 9);
    }

    private String generateOmad() {
        return IMAD_FMT.format(Instant.now())
            + "FEDOUT" + generateReference("", 6);
    }

    private String buildFedwireSettlementMsg(RegulatoryMessage msg, String imad, String omad) {
        return """
            <FedwireSettlementConfirmation>
              <IMAD>%s</IMAD>
              <OMAD>%s</OMAD>
              <Status>SETTLED</Status>
              <SettlementDate>%s</SettlementDate>
              <Amount>%s</Amount>
              <Currency>USD</Currency>
              <GCCReference>%s</GCCReference>
            </FedwireSettlementConfirmation>
            """.formatted(imad, omad, Instant.now(),
                msg.getAmount().toPlainString(), msg.getGccReference());
    }
}
