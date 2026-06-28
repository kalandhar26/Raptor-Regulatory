package com.raptor.regulatory.domain.enums;

/** Wire format of the raw message payload. */
public enum MessageFormat {
    ISO20022_XML,   // pacs.008, pacs.002 etc.
    FEDWIRE_XML,    // US Fedwire proprietary XML
    BACS_STD18,     // UK BACS Standard 18 fixed-width
    SWIFT_MT,       // SWIFT MT103/202
    JSON            // Normalised internal JSON
}
