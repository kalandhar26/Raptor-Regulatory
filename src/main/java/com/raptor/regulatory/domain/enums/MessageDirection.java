package com.raptor.regulatory.domain.enums;

/** Whether this message originated from GCC (outbound) or an external bank (inbound). */
public enum MessageDirection {
    GCC_TO_REGULATORY,    // GCC → RAPTOR → Regulatory body
    BANK_TO_GCC           // External bank → RAPTOR → GCC
}
