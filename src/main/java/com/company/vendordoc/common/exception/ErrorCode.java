package com.company.vendordoc.common.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * Machine-readable error codes and their corresponding default HTTP status codes.
 */
@Getter
public enum ErrorCode {

    // General & System Errors
    INTERNAL_SERVER_ERROR("INTERNAL_SERVER_ERROR", "An unexpected internal server error occurred", HttpStatus.INTERNAL_SERVER_ERROR),
    INVALID_INPUT("INVALID_INPUT", "The provided request input is invalid", HttpStatus.BAD_REQUEST),
    METHOD_NOT_ALLOWED("METHOD_NOT_ALLOWED", "HTTP method is not supported for this endpoint", HttpStatus.METHOD_NOT_ALLOWED),
    UNSUPPORTED_MEDIA_TYPE("UNSUPPORTED_MEDIA_TYPE", "Content type is not supported", HttpStatus.UNSUPPORTED_MEDIA_TYPE),
    RESOURCE_NOT_FOUND("RESOURCE_NOT_FOUND", "The requested resource was not found", HttpStatus.NOT_FOUND),
    DUPLICATE_RESOURCE("DUPLICATE_RESOURCE", "A resource with the same identifier already exists", HttpStatus.CONFLICT),
    CONCURRENCY_CONFLICT("CONCURRENCY_CONFLICT", "The resource was modified by another transaction", HttpStatus.CONFLICT),

    // Authentication & Authorization
    UNAUTHORIZED("UNAUTHORIZED", "Authentication credentials are missing or invalid", HttpStatus.UNAUTHORIZED),
    FORBIDDEN("FORBIDDEN", "You do not have permission to perform this action", HttpStatus.FORBIDDEN),

    // Invoice Domain Errors
    INVOICE_NOT_FOUND("INVOICE_NOT_FOUND", "Invoice was not found", HttpStatus.NOT_FOUND),
    DUPLICATE_INVOICE("DUPLICATE_INVOICE", "An invoice with the same vendor, number and date already exists", HttpStatus.CONFLICT),
    INVALID_STATE_TRANSITION("INVALID_STATE_TRANSITION", "Invalid state transition requested", HttpStatus.UNPROCESSABLE_ENTITY),
    VALIDATION_FAILED("VALIDATION_FAILED", "Document or entity validation failed", HttpStatus.UNPROCESSABLE_ENTITY),

    // Document & Storage Errors
    INVALID_FILE("INVALID_FILE", "The uploaded file is empty, corrupted, or invalid", HttpStatus.BAD_REQUEST),
    UNSUPPORTED_FILE_TYPE("UNSUPPORTED_FILE_TYPE", "The file type is not supported", HttpStatus.BAD_REQUEST),
    FILE_STORAGE_ERROR("FILE_STORAGE_ERROR", "An error occurred while saving or retrieving the document file", HttpStatus.INTERNAL_SERVER_ERROR),
    FILE_SIZE_LIMIT_EXCEEDED("FILE_SIZE_LIMIT_EXCEEDED", "The file exceeds the maximum allowed upload size", HttpStatus.PAYLOAD_TOO_LARGE),

    // Processing & Extraction Errors
    PROCESSING_FAILED("PROCESSING_FAILED", "Document processing job encountered a failure", HttpStatus.INTERNAL_SERVER_ERROR),
    OCR_EXTRACTION_FAILED("OCR_EXTRACTION_FAILED", "OCR extraction failed to parse document content", HttpStatus.UNPROCESSABLE_ENTITY),

    // Matching & Reconciliation Errors
    PO_NOT_FOUND("PO_NOT_FOUND", "Referenced Purchase Order not found", HttpStatus.NOT_FOUND),
    DO_NOT_FOUND("DO_NOT_FOUND", "Referenced Delivery Order not found", HttpStatus.NOT_FOUND),
    RECONCILIATION_NOT_FOUND("RECONCILIATION_NOT_FOUND", "Reconciliation record was not found", HttpStatus.NOT_FOUND),
    BANK_TRANSACTION_NOT_FOUND("BANK_TRANSACTION_NOT_FOUND", "Bank transaction was not found", HttpStatus.NOT_FOUND);

    private final String code;
    private final String defaultMessage;
    private final HttpStatus httpStatus;

    ErrorCode(String code, String defaultMessage, HttpStatus httpStatus) {
        this.code = code;
        this.defaultMessage = defaultMessage;
        this.httpStatus = httpStatus;
    }
}
