package com.raptor.regulatory.adapter.bacs;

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
 * BACS UK Adapter.
 *
 * <p>Handles BACS Standard 18 fixed-width records for UK direct credit/debit.
 * BACS is a 3-day payment cycle: Day 1=submission, Day 2=processing, Day 3=settlement.
 *
 * <p>Also supports UK Faster Payments (FPS) which settles within 2 hours.
 *
 * <p>Key BACS concepts:
 * <ul>
 *   <li>Sort code: 6-digit bank routing (XX-XX-XX format)</li>
 *   <li>Account number: 8 digits</li>
 *   <li>Service user number (SUN): authorisation code for BACS submitters</li>
 *   <li>Transaction codes: 99=credit, 17=direct debit, 01=FPS credit</li>
 *   <li>Amount: in pence (no decimal point in STD18)</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BacsUkAdapter extends BaseCountryAdapter {

    private static final int    RECORD_LENGTH = 100;
    private static final BigDecimal FPS_MAX   = new BigDecimal("1000000.00"); // £1M FPS limit

    private final MeterRegistry meterRegistry;

    @Override public RegulatoryBody supports() { return RegulatoryBody.BACS; }
    @Override public String countryCode()       { return "GB"; }

    @Override
    public void parsePayload(RegulatoryMessage message) {
        logAdapterStart(message, "BACS");
        String payload = message.getRawInboundPayload();
        if (payload == null || payload.isBlank()) {
            throw new AdapterException("Empty BACS payload", RegulatoryBody.BACS,
                message.getRaptorReference(), "PARSE");
        }
        message.setMessageFormat(MessageFormat.BACS_STD18);

        String[] lines = payload.split("\n");
        if (lines.length < 3) {
            throw new AdapterException(
                "BACS STD18 requires at least header+debit+credit records; got " + lines.length,
                RegulatoryBody.BACS, message.getRaptorReference(), "PARSE");
        }

        // Parse credit record (line[2], transaction code 99)
        String creditRecord = lines[2];
        if (creditRecord.length() >= RECORD_LENGTH) {
            String txCode     = creditRecord.substring(0, 2).trim();
            String sortCode   = creditRecord.substring(2, 8).trim();
            String accountNum = creditRecord.substring(8, 16).trim();
            String reference  = creditRecord.substring(16, 34).trim();
            String amountPence = creditRecord.substring(34, 45).trim();
            String receiverName = creditRecord.substring(62, 80).trim();

            if (message.getReceiverBankCode() == null) message.setReceiverBankCode(sortCode);
            if (message.getReceiverAccount()  == null) message.setReceiverAccount(accountNum);
            if (message.getReceiverName()     == null || message.getReceiverName().isBlank())
                message.setReceiverName(receiverName.isBlank() ? "UNKNOWN" : receiverName);

            // Convert pence → pounds
            if (!amountPence.isEmpty()) {
                try {
                    BigDecimal pence = new BigDecimal(amountPence);
                    if (message.getAmount() == null)
                        message.setAmount(pence.divide(BigDecimal.valueOf(100)));
                } catch (NumberFormatException ignored) {}
            }

            log.debug("[BACS] Parsed STD18 | txCode={} | sortCode={} | account={} | amount={}p",
                txCode, sortCode, accountNum, amountPence);
        }

        if (message.getCurrency() == null) message.setCurrency("GBP");
    }

    @Override
    public void validate(RegulatoryMessage message) {
        if (!"GBP".equals(message.getCurrency())) {
            throw new AdapterException(
                "BACS only accepts GBP; got " + message.getCurrency(),
                RegulatoryBody.BACS, message.getRaptorReference(), "VALIDATE");
        }

        // Sort code: 6 digits (optionally formatted as XX-XX-XX)
        String sortCode = message.getReceiverBankCode();
        if (sortCode != null) {
            String normalised = sortCode.replace("-", "");
            if (!normalised.matches("^\\d{6}$")) {
                throw new AdapterException(
                    "Invalid BACS sort code: " + sortCode,
                    RegulatoryBody.BACS, message.getRaptorReference(), "VALIDATE");
            }
        }

        // Account number: 8 digits
        String accNum = message.getReceiverAccount();
        if (accNum != null && !accNum.matches("^\\d{8}$")) {
            throw new AdapterException(
                "Invalid BACS account number (must be 8 digits): " + accNum,
                RegulatoryBody.BACS, message.getRaptorReference(), "VALIDATE");
        }

        // FPS limit
        if ("FPS".equals(message.getTransactionType())
                && message.getAmount().compareTo(FPS_MAX) > 0) {
            throw new AdapterException(
                "FPS maximum is £1,000,000; received £" + message.getAmount(),
                RegulatoryBody.BACS, message.getRaptorReference(), "VALIDATE");
        }

        log.debug("[BACS] Validated | raptorRef={}", message.getRaptorReference());
    }

    @Override
    public AdapterResult submit(RegulatoryMessage message) {
        log.info("[BACS] Submitting | raptorRef={} | amount=£{} | type={}",
            message.getRaptorReference(), message.getAmount(), message.getTransactionType());

        // In production: submit via BACS Vocalink API or Faster Payments API
        // BACS is a 3-day cycle; FPS settles within 2 hours
        boolean isFps = "FPS".equals(message.getTransactionType());
        String bacsRef  = generateDatedReference("BACS", 10);
        String rawAck   = buildBacsAck(message, bacsRef, isFps);

        meterRegistry.counter("raptor.bacs.submission.success",
            "type", isFps ? "FPS" : "BACS").increment();

        // BACS 3-day cycle: ACCEPTED (not yet settled); FPS: SETTLED immediately
        AdapterResult result = isFps
            ? AdapterResult.settled(bacsRef, "ACCP", rawAck)
            : AdapterResult.accepted(bacsRef, "ACCP", rawAck);

        logAdapterComplete(message, "BACS", result);
        return result;
    }

    @Override
    public String generateSettlementReference(RegulatoryMessage message) {
        return generateDatedReference("BACS", 10);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private String buildBacsAck(RegulatoryMessage msg, String bacsRef, boolean fps) {
        return "<BacsAcknowledgement>" +
            "<Reference>" + bacsRef + "</Reference>" +
            "<Status>ACCEPTED</Status>" +
            "<ServiceType>" + (fps ? "FPS" : "BACS") + "</ServiceType>" +
            "<SettlementExpected>" + (fps ? "T+0" : "T+3") + "</SettlementExpected>" +
            "<Timestamp>" + Instant.now() + "</Timestamp>" +
            "<GCCReference>" + msg.getGccReference() + "</GCCReference>" +
            "</BacsAcknowledgement>";
    }
}
