package com.raptor.regulatory.adapter;

import com.raptor.regulatory.domain.model.RegulatoryMessage;
import lombok.extern.slf4j.Slf4j;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Abstract base class for all country adapters.
 * Provides shared XML parsing helpers, reference generation, and logging.
 */
@Slf4j
public abstract class BaseCountryAdapter implements CountryAdapter {

    protected static final DateTimeFormatter DATE_FMT =
        DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private static final SecureRandom RNG = new SecureRandom();

    /**
     * Extracts the text content of a named XML element.
     * e.g. extractXmlElement(xml, "MsgId") → "GCC-20240628-ABC123"
     */
    protected String extractXmlElement(String xml, String elementName) {
        if (xml == null) return null;
        String open  = "<" + elementName + ">";
        String close = "</" + elementName + ">";
        int start = xml.indexOf(open);
        int end   = xml.indexOf(close);
        if (start == -1 || end == -1) return null;
        return xml.substring(start + open.length(), end).trim();
    }

    /**
     * Extracts an XML attribute value.
     * e.g. extractXmlAttribute(xml, "TtlIntrBkSttlmAmt", "Ccy") → "INR"
     */
    protected String extractXmlAttribute(String xml, String elementName, String attribute) {
        if (xml == null) return null;
        String search = "<" + elementName + " " + attribute + "=\"";
        int start = xml.indexOf(search);
        if (start == -1) return null;
        start += search.length();
        int end = xml.indexOf("\"", start);
        if (end == -1) return null;
        return xml.substring(start, end);
    }

    /** Generates a random alphanumeric reference with the given prefix. */
    protected String generateReference(String prefix, int length) {
        StringBuilder sb = new StringBuilder(prefix);
        for (int i = 0; i < length; i++) {
            sb.append(ALPHABET.charAt(RNG.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }

    /** Generates a date-stamped reference. */
    protected String generateDatedReference(String prefix, int randomLength) {
        return prefix + LocalDate.now().format(DATE_FMT)
             + "-" + generateReference("", randomLength);
    }

    protected void logAdapterStart(RegulatoryMessage message, String adapterName) {
        log.info("[{}] Processing | raptorRef={} | gccRef={} | amount={} {}",
            adapterName, message.getRaptorReference(), message.getGccReference(),
            message.getAmount(), message.getCurrency());
    }

    protected void logAdapterComplete(RegulatoryMessage message, String adapterName,
                                      AdapterResult result) {
        log.info("[{}] Complete | raptorRef={} | status={} | regulatoryRef={}",
            adapterName, message.getRaptorReference(),
            result.getStatus(), result.getRegulatoryReference());
    }
}
