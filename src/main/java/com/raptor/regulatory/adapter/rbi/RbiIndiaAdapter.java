package com.raptor.regulatory.adapter.rbi;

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
 * RBI India (RBIIND) Adapter.
 *
 * <p>Handles ISO 20022 pacs.008 messages dispatched to India's NEFT/RTGS/IMPS network.
 *
 * <p>Processing:
 * <ol>
 *   <li>Parse ISO 20022 pacs.008 XML → extract key fields</li>
 *   <li>Validate IFSC code format (ABCD0123456)</li>
 *   <li>Validate INR amount within NEFT/RTGS limits</li>
 *   <li>Submit to RBI SFMS (Structured Financial Messaging System) — simulated here</li>
 *   <li>Generate UTR (Unique Transaction Reference) — format: BANKYYYYMMDDSSSSSSSSS</li>
 * </ol>
 *
 * <p>RTGS: min ₹2,00,000; NEFT: no minimum; IMPS: max ₹5,00,000
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RbiIndiaAdapter extends BaseCountryAdapter {

    private static final BigDecimal RTGS_MIN     = new BigDecimal("200000.00");
    private static final BigDecimal IMPS_MAX      = new BigDecimal("500000.00");
    private static final String     IFSC_PATTERN  = "^[A-Z]{4}0[A-Z0-9]{6}$";
    private static final ZoneId     IST           = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter UTR_DT =
        DateTimeFormatter.ofPattern("yyyyMMdd").withZone(IST);

    private final MeterRegistry meterRegistry;

    @Override public RegulatoryBody supports() { return RegulatoryBody.RBIIND; }
    @Override public String countryCode()       { return "IN"; }

    @Override
    public void parsePayload(RegulatoryMessage message) {
        logAdapterStart(message, "RBI");
        String xml = message.getRawInboundPayload();
        if (xml == null || xml.isBlank()) {
            throw new AdapterException("Empty payload", RegulatoryBody.RBIIND,
                message.getRaptorReference(), "PARSE");
        }
        message.setMessageFormat(MessageFormat.ISO20022_XML);

        // Extract key ISO 20022 fields from pacs.008
        String msgId  = extractXmlElement(xml, "MsgId");
        String amount = extractXmlAttribute(xml, "TtlIntrBkSttlmAmt", "Ccy") != null
            ? extractXmlElement(xml, "TtlIntrBkSttlmAmt") : null;
        String ccy    = extractXmlAttribute(xml, "TtlIntrBkSttlmAmt", "Ccy");

        // Party details from Dbtr/Cdtr blocks
        String dbtrNm  = extractXmlElement(xml, "Nm");      // first occurrence = Dbtr
        String dbtrAcc = extractXmlElement(xml, "Id");
        String senderBic  = extractXmlElement(xml, "BICFI");

        // Apply enriched fields already on the message where available
        if (message.getSenderBic() == null && senderBic != null) message.setSenderBic(senderBic);
        if (amount != null && message.getAmount() == null) {
            try { message.setAmount(new BigDecimal(amount.trim())); }
            catch (NumberFormatException ignored) {}
        }
        if (ccy != null && message.getCurrency() == null) message.setCurrency(ccy);

        log.debug("[RBI] Parsed pacs.008 | msgId={} | amount={} INR", msgId, amount);
    }

    @Override
    public void validate(RegulatoryMessage message) {
        // 1. IFSC format
        if (message.getSenderIfsc() != null
                && !message.getSenderIfsc().matches(IFSC_PATTERN)) {
            throw new AdapterException(
                "Invalid sender IFSC: " + message.getSenderIfsc(),
                RegulatoryBody.RBIIND, message.getRaptorReference(), "VALIDATE");
        }
        if (message.getReceiverIfsc() != null
                && !message.getReceiverIfsc().matches(IFSC_PATTERN)) {
            throw new AdapterException(
                "Invalid receiver IFSC: " + message.getReceiverIfsc(),
                RegulatoryBody.RBIIND, message.getRaptorReference(), "VALIDATE");
        }

        // 2. Currency
        if (!"INR".equals(message.getCurrency())) {
            throw new AdapterException(
                "RBI only accepts INR, got: " + message.getCurrency(),
                RegulatoryBody.RBIIND, message.getRaptorReference(), "VALIDATE");
        }

        // 3. Transaction-type specific limits
        String txType = message.getTransactionType();
        BigDecimal amount = message.getAmount();
        if ("RTGS".equals(txType) && amount.compareTo(RTGS_MIN) < 0) {
            throw new AdapterException(
                "RTGS minimum is ₹2,00,000; received ₹" + amount,
                RegulatoryBody.RBIIND, message.getRaptorReference(), "VALIDATE");
        }
        if ("IMPS".equals(txType) && amount.compareTo(IMPS_MAX) > 0) {
            throw new AdapterException(
                "IMPS maximum is ₹5,00,000; received ₹" + amount,
                RegulatoryBody.RBIIND, message.getRaptorReference(), "VALIDATE");
        }

        log.debug("[RBI] Validated | raptorRef={} | type={} | amount={}",
            message.getRaptorReference(), txType, amount);
    }

    @Override
    public AdapterResult submit(RegulatoryMessage message) {
        log.info("[RBI] Submitting to SFMS | raptorRef={} | type={} | amount={} INR",
            message.getRaptorReference(), message.getTransactionType(), message.getAmount());

        // In production: call RBI SFMS via HTTPS with mutual TLS
        // Here: simulate processing with a realistic UTR
        String utr = generateUtr(message);

        // Simulate RBI SFMS pacs.002 ACK response
        String rawAck = buildPacs002Ack(message, utr, "ACCP");

        meterRegistry.counter("raptor.rbi.submission.success",
            "type", message.getTransactionType()).increment();

        AdapterResult result = AdapterResult.settled(utr, "ACCP", rawAck);
        logAdapterComplete(message, "RBI", result);
        return result;
    }

    @Override
    public String generateSettlementReference(RegulatoryMessage message) {
        return generateUtr(message);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    /**
     * UTR format: BANKYYYYMMDDNNNNNNNNN
     * BANK = 4-char IFSC prefix of receiver bank
     * N = 9-digit sequence number (simulated here with random)
     */
    private String generateUtr(RegulatoryMessage message) {
        String bankPrefix = message.getReceiverIfsc() != null && message.getReceiverIfsc().length() >= 4
            ? message.getReceiverIfsc().substring(0, 4)
            : "HDFC";
        String date = UTR_DT.format(Instant.now());
        String seq  = String.format("%09d", (int)(Math.random() * 999999999));
        return bankPrefix + date + seq;
    }

    private String buildPacs002Ack(RegulatoryMessage message, String utr, String txSts) {
        return """
            <?xml version="1.0" encoding="UTF-8"?>
            <Document xmlns="urn:iso:std:iso:20022:tech:xsd:pacs.002.001.10">
              <FIToFIPmtStsRpt>
                <GrpHdr>
                  <MsgId>%s</MsgId>
                  <CreDtTm>%s</CreDtTm>
                </GrpHdr>
                <TxInfAndSts>
                  <OrgnlInstrId>%s</OrgnlInstrId>
                  <OrgnlEndToEndId>%s</OrgnlEndToEndId>
                  <TxSts>%s</TxSts>
                  <AccptncDtTm>%s</AccptncDtTm>
                  <StsRsnInf>
                    <Rsn><Cd>%s</Cd></Rsn>
                  </StsRsnInf>
                  <UTR>%s</UTR>
                </TxInfAndSts>
              </FIToFIPmtStsRpt>
            </Document>
            """.formatted(
                "RBI-ACK-" + utr, Instant.now(),
                message.getGccReference(), message.getPlutusReference(),
                txSts, Instant.now(), txSts, utr);
    }
}
