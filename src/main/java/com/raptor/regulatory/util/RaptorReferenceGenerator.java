package com.raptor.regulatory.util;

import com.raptor.regulatory.domain.enums.RegulatoryBody;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Generates unique RAPTOR message references.
 *
 * <p>Formats:
 * <ul>
 *   <li>Outbound (GCC→Regulatory): {@code RAP-OUT-RBIIND-20240628-XXXXXXXXXX}</li>
 *   <li>Inbound  (Bank→GCC):       {@code RAP-IN-RBIIND-20240628-XXXXXXXXXX}</li>
 * </ul>
 */
@Component
public class RaptorReferenceGenerator {

    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private static final int    SUFFIX   = 10;
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private final SecureRandom rng = new SecureRandom();

    public String generateOutbound(RegulatoryBody body) {
        return "RAP-OUT-" + body.name() + "-" + today() + "-" + random();
    }

    public String generateInbound(RegulatoryBody body) {
        return "RAP-IN-" + body.name() + "-" + today() + "-" + random();
    }

    private String today() { return LocalDate.now().format(FMT); }

    private String random() {
        StringBuilder sb = new StringBuilder(SUFFIX);
        for (int i = 0; i < SUFFIX; i++) sb.append(ALPHABET.charAt(rng.nextInt(ALPHABET.length())));
        return sb.toString();
    }
}
