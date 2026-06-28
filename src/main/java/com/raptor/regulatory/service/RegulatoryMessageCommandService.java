package com.raptor.regulatory.service;

import com.raptor.regulatory.dto.request.ExternalBankPaymentRequest;
import com.raptor.regulatory.dto.response.ExternalBankPaymentResponse;

/**
 * Command side of CQRS — all state-changing operations on regulatory messages.
 *
 * <p>Two command entry points exist:
 * <ul>
 *   <li>Kafka consumers (primary): call the processor directly for throughput</li>
 *   <li>REST API (ops/banks):      call this service for validation, idempotency, and response mapping</li>
 * </ul>
 */
public interface RegulatoryMessageCommandService {

    /**
     * Accepts an inbound bank payment submitted via REST API.
     *
     * <p>Validates the request, performs idempotency check, persists the message,
     * resolves the target regulatory body from country code, and triggers async
     * forwarding to GCC.
     *
     * @param request        the validated inbound bank payment request
     * @param idempotencyKey unique key supplied via {@code X-Idempotency-Key} header
     * @return acceptance response with RAPTOR reference for tracking
     */
    ExternalBankPaymentResponse acceptBankPayment(ExternalBankPaymentRequest request,
                                                   String idempotencyKey);

    /**
     * Retries a failed message — resets status and re-triggers processing.
     *
     * @param raptorReference the RAPTOR reference of the failed message
     * @param reason          operator-supplied retry reason (for audit log)
     */
    void retryMessage(String raptorReference, String reason);

    /**
     * Manually cancels a message that has not yet been dispatched.
     *
     * @param raptorReference the RAPTOR reference of the message
     * @param reason          cancellation reason (for audit log)
     */
    void cancelMessage(String raptorReference, String reason);
}