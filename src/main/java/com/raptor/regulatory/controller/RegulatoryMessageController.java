package com.raptor.regulatory.controller;

import com.raptor.regulatory.domain.enums.MessageDirection;
import com.raptor.regulatory.domain.enums.MessageStatus;
import com.raptor.regulatory.domain.enums.RegulatoryBody;
import com.raptor.regulatory.dto.request.ExternalBankPaymentRequest;
import com.raptor.regulatory.dto.request.MessageRetryRequest;
import com.raptor.regulatory.dto.response.CountryStatsResponse;
import com.raptor.regulatory.dto.response.ExternalBankPaymentResponse;
import com.raptor.regulatory.dto.response.MessageStatusResponse;
import com.raptor.regulatory.service.RegulatoryMessageCommandService;
import com.raptor.regulatory.service.RegulatoryMessageQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * RAPTOR Regulatory Message REST API.
 *
 * <p>Exposes:
 * <ul>
 *   <li><b>Bank→GCC submissions</b>   — {@code POST /api/v1/messages/bank}</li>
 *   <li><b>Status queries</b>          — {@code GET /api/v1/messages/{ref}}, by GCC ref, external ref, UUID</li>
 *   <li><b>List / filter</b>           — {@code GET /api/v1/messages?status=&regulatoryBody=&countryCode=&direction=}</li>
 *   <li><b>Ops commands</b>            — retry ({@code POST /{ref}/retry}), cancel ({@code DELETE /{ref}})</li>
 *   <li><b>Stats</b>                   — {@code GET /api/v1/messages/stats}</li>
 * </ul>
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/messages")
@RequiredArgsConstructor
@Tag(name = "Regulatory Messages", description = "RAPTOR message management API")
public class RegulatoryMessageController {

    private static final String IDEMPOTENCY_HEADER = "X-Idempotency-Key";

    private final RegulatoryMessageCommandService commandService;
    private final RegulatoryMessageQueryService   queryService;

    // ── Commands ──────────────────────────────────────────────────────────────

    @PostMapping("/bank")
    @Operation(
        summary     = "Submit an inbound payment from an external bank",
        description = "REST entry point for the Bank→GCC flow. RAPTOR normalises the "
                    + "payment and forwards it to GCC for clearing. Requires X-Idempotency-Key header."
    )
    public ResponseEntity<ExternalBankPaymentResponse> submitBankPayment(
            @RequestHeader(value = IDEMPOTENCY_HEADER, required = true) String idempotencyKey,
            @Valid @RequestBody ExternalBankPaymentRequest request) {

        log.info("POST /api/v1/messages/bank | idem={} | bank={} | country={}",
            idempotencyKey, request.getOriginatingBank(), request.getOriginatingCountry());

        return ResponseEntity.status(HttpStatus.ACCEPTED)
            .body(commandService.acceptBankPayment(request, idempotencyKey));
    }

    @PostMapping("/{raptorReference}/retry")
    @Operation(summary = "Retry a failed or timed-out message")
    public ResponseEntity<Void> retryMessage(
            @PathVariable @Parameter(description = "e.g. RAP-OUT-RBIIND-20240628-ABCDE12345")
            String raptorReference,
            @RequestBody(required = false) MessageRetryRequest body) {

        String reason = (body != null && body.getReason() != null)
            ? body.getReason() : "Manual retry by operator";

        log.info("POST /api/v1/messages/{}/retry | reason={}", raptorReference, reason);
        commandService.retryMessage(raptorReference, reason);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{raptorReference}")
    @Operation(summary = "Cancel a message that has not yet been dispatched")
    public ResponseEntity<Void> cancelMessage(
            @PathVariable String raptorReference,
            @RequestParam(defaultValue = "Cancelled by ops") String reason) {

        log.info("DELETE /api/v1/messages/{} | reason={}", raptorReference, reason);
        commandService.cancelMessage(raptorReference, reason);
        return ResponseEntity.noContent().build();
    }

    // ── Queries ───────────────────────────────────────────────────────────────

    @GetMapping("/{raptorReference}")
    @Operation(summary = "Get message by RAPTOR reference")
    public ResponseEntity<MessageStatusResponse> getByRaptorRef(
            @PathVariable String raptorReference) {
        return ResponseEntity.ok(queryService.getByRaptorReference(raptorReference));
    }

    @GetMapping("/gcc/{gccReference}")
    @Operation(summary = "Get message by GCC reference")
    public ResponseEntity<MessageStatusResponse> getByGccRef(@PathVariable String gccReference) {
        return ResponseEntity.ok(queryService.getByGccReference(gccReference));
    }

    @GetMapping("/external/{externalReference}")
    @Operation(summary = "Get message by external reference (UTR, IMAD, NPP EndToEndId, etc.)")
    public ResponseEntity<MessageStatusResponse> getByExternalRef(
            @PathVariable String externalReference) {
        return ResponseEntity.ok(queryService.getByExternalReference(externalReference));
    }

    @GetMapping("/id/{id}")
    @Operation(summary = "Get message by internal UUID")
    public ResponseEntity<MessageStatusResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(queryService.getById(id));
    }

    @GetMapping
    @Operation(summary = "List messages with optional filters (paginated)")
    public ResponseEntity<Page<MessageStatusResponse>> list(
            @RequestParam(required = false) MessageStatus    status,
            @RequestParam(required = false) RegulatoryBody   regulatoryBody,
            @RequestParam(required = false) String           countryCode,
            @RequestParam(required = false) MessageDirection direction,
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "20") int size) {

        if (size > 100) size = 100;
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<MessageStatusResponse> results;
        if (regulatoryBody != null) {
            results = queryService.getByRegulatoryBody(regulatoryBody, pageable);
        } else if (countryCode != null) {
            results = queryService.getByCountryCode(countryCode, pageable);
        } else if (direction != null) {
            results = queryService.getByDirection(direction, pageable);
        } else {
            MessageStatus effectiveStatus = status != null ? status : MessageStatus.RECEIVED_FROM_GCC;
            results = queryService.getByStatus(effectiveStatus, pageable);
        }

        return ResponseEntity.ok(results);
    }

    @GetMapping("/stats")
    @Operation(summary = "Per-country throughput stats (last 24 hours)")
    public ResponseEntity<CountryStatsResponse> stats() {
        return ResponseEntity.ok(queryService.getStats());
    }
}
