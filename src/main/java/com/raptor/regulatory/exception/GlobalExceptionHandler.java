package com.raptor.regulatory.exception;

import com.raptor.regulatory.dto.response.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import com.raptor.regulatory.adapter.AdapterException;

import java.util.*;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(RaptorException.class)
    public ResponseEntity<ApiErrorResponse> handleRaptorException(
            RaptorException ex, HttpServletRequest req) {
        log.warn("RAPTOR domain exception | code={} | ref={} | msg={}",
            ex.getErrorCode(), ex.getRaptorReference(), ex.getMessage());
        return ResponseEntity.status(ex.getHttpStatus()).body(
            ApiErrorResponse.builder()
                .status(ex.getHttpStatus()).errorCode(ex.getErrorCode())
                .message(ex.getMessage()).raptorReference(ex.getRaptorReference())
                .path(req.getRequestURI()).build());
    }

    @ExceptionHandler(AdapterException.class)
    public ResponseEntity<ApiErrorResponse> handleAdapterException(
            AdapterException ex, HttpServletRequest req) {
        log.error("Country adapter failure | body={} | stage={} | ref={} | msg={}",
            ex.getRegulatoryBody(), ex.getStage(), ex.getRaptorReference(), ex.getMessage());
        return ResponseEntity.status(422).body(
            ApiErrorResponse.builder()
                .status(422).errorCode("ADAPTER_ERROR")
                .message(ex.getMessage()).raptorReference(ex.getRaptorReference())
                .path(req.getRequestURI()).build());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidation(
            MethodArgumentNotValidException ex, HttpServletRequest req) {
        Map<String, List<String>> fieldErrors = new HashMap<>();
        for (FieldError fe : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.computeIfAbsent(fe.getField(), k -> new ArrayList<>())
                       .add(fe.getDefaultMessage());
        }
        return ResponseEntity.badRequest().body(
            ApiErrorResponse.builder()
                .status(400).errorCode("VALIDATION_ERROR")
                .message("Validation failed").fieldErrors(fieldErrors)
                .path(req.getRequestURI()).build());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpected(
            Exception ex, HttpServletRequest req) {
        log.error("Unexpected error | path={} | error={}", req.getRequestURI(), ex.getMessage(), ex);
        return ResponseEntity.internalServerError().body(
            ApiErrorResponse.builder()
                .status(500).errorCode("INTERNAL_ERROR")
                .message("An unexpected error occurred.")
                .path(req.getRequestURI()).build());
    }
}
