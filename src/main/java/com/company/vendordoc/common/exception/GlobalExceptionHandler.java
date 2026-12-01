package com.company.vendordoc.common.exception;

import com.company.vendordoc.common.logging.CorrelationContext;
import com.company.vendordoc.common.response.ApiError;
import com.company.vendordoc.common.response.ApiResponse;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Enterprise global REST exception handler.
 * Translates domain and system exceptions into standardized ApiResponse<ApiError> envelopes.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BaseException.class)
    public ResponseEntity<ApiResponse<Void>> handleBaseException(BaseException ex) {
        String traceId = CorrelationContext.getCorrelationId();
        log.warn("Application exception [{}]: {} (traceId: {})", ex.getErrorCode().getCode(), ex.getMessage(), traceId);

        List<ApiError.ValidationErrorDetail> details = null;
        if (ex instanceof BusinessValidationException bve && !bve.getValidationErrors().isEmpty()) {
            details = bve.getValidationErrors();
        }

        ApiError error = ApiError.builder()
                .code(ex.getErrorCode().getCode())
                .message(ex.getMessage())
                .details(details)
                .traceId(traceId)
                .build();

        return ResponseEntity.status(ex.getHttpStatus()).body(ApiResponse.error(error));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodArgumentNotValid(MethodArgumentNotValidException ex) {
        String traceId = CorrelationContext.getCorrelationId();
        log.warn("Request body validation failed (traceId: {})", traceId);

        List<ApiError.ValidationErrorDetail> validationErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(fieldError -> ApiError.ValidationErrorDetail.builder()
                        .field(fieldError.getField())
                        .rejectedValue(fieldError.getRejectedValue())
                        .message(fieldError.getDefaultMessage())
                        .build())
                .collect(Collectors.toList());

        ApiError error = ApiError.builder()
                .code(ErrorCode.INVALID_INPUT.getCode())
                .message("Validation failed for request payload")
                .details(validationErrors)
                .traceId(traceId)
                .build();

        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ApiResponse.error(error));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleConstraintViolation(ConstraintViolationException ex) {
        String traceId = CorrelationContext.getCorrelationId();
        log.warn("Constraint violation: {} (traceId: {})", ex.getMessage(), traceId);

        List<ApiError.ValidationErrorDetail> details = ex.getConstraintViolations().stream()
                .map(cv -> ApiError.ValidationErrorDetail.builder()
                        .field(cv.getPropertyPath().toString())
                        .rejectedValue(cv.getInvalidValue())
                        .message(cv.getMessage())
                        .build())
                .collect(Collectors.toList());

        ApiError error = ApiError.builder()
                .code(ErrorCode.INVALID_INPUT.getCode())
                .message("Request parameter validation failed")
                .details(details)
                .traceId(traceId)
                .build();

        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ApiResponse.error(error));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleHttpMessageNotReadable(HttpMessageNotReadableException ex) {
        String traceId = CorrelationContext.getCorrelationId();
        log.warn("Malformed HTTP message payload: {} (traceId: {})", ex.getMessage(), traceId);

        ApiError error = ApiError.builder()
                .code(ErrorCode.INVALID_INPUT.getCode())
                .message("Malformed JSON request body or incompatible data types")
                .traceId(traceId)
                .build();

        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ApiResponse.error(error));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Void>> handleMissingParams(MissingServletRequestParameterException ex) {
        String traceId = CorrelationContext.getCorrelationId();
        ApiError error = ApiError.builder()
                .code(ErrorCode.INVALID_INPUT.getCode())
                .message(String.format("Required request parameter '%s' is missing", ex.getParameterName()))
                .traceId(traceId)
                .build();

        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ApiResponse.error(error));
    }

    @ExceptionHandler(org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodArgumentTypeMismatch(org.springframework.web.method.annotation.MethodArgumentTypeMismatchException ex) {
        String traceId = CorrelationContext.getCorrelationId();
        String paramName = ex.getName();
        String message = String.format("Parameter '%s' has invalid value: '%s'", paramName, ex.getValue());
        log.warn("Method argument type mismatch: {} (traceId: {})", message, traceId);

        ApiError error = ApiError.builder()
                .code(ErrorCode.INVALID_INPUT.getCode())
                .message(message)
                .traceId(traceId)
                .build();

        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ApiResponse.error(error));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleMaxUploadSizeExceeded(MaxUploadSizeExceededException ex) {
        String traceId = CorrelationContext.getCorrelationId();
        log.warn("Uploaded file exceeds configured maximum limit (traceId: {})", traceId);

        ApiError error = ApiError.builder()
                .code(ErrorCode.FILE_SIZE_LIMIT_EXCEEDED.getCode())
                .message("Uploaded file size exceeds maximum permitted threshold")
                .traceId(traceId)
                .build();

        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(ApiResponse.error(error));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        String traceId = CorrelationContext.getCorrelationId();
        ApiError error = ApiError.builder()
                .code(ErrorCode.METHOD_NOT_ALLOWED.getCode())
                .message(String.format("HTTP method '%s' is not supported for this endpoint", ex.getMethod()))
                .traceId(traceId)
                .build();

        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(ApiResponse.error(error));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException ex) {
        String traceId = CorrelationContext.getCorrelationId();
        ApiError error = ApiError.builder()
                .code(ErrorCode.UNSUPPORTED_MEDIA_TYPE.getCode())
                .message(String.format("Media type '%s' is not supported", ex.getContentType()))
                .traceId(traceId)
                .build();

        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE).body(ApiResponse.error(error));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNoResourceFound(NoResourceFoundException ex) {
        String traceId = CorrelationContext.getCorrelationId();
        ApiError error = ApiError.builder()
                .code(ErrorCode.RESOURCE_NOT_FOUND.getCode())
                .message(String.format("Endpoint path '%s' does not exist", ex.getResourcePath()))
                .traceId(traceId)
                .build();

        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(error));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleGenericException(Exception ex) {
        String traceId = CorrelationContext.getCorrelationId();
        log.error("Unhandled unexpected system error (traceId: {})", traceId, ex);

        ApiError error = ApiError.builder()
                .code(ErrorCode.INTERNAL_SERVER_ERROR.getCode())
                .message("An unexpected internal error occurred. Please contact system support with the provided trace ID.")
                .traceId(traceId)
                .build();

        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(ApiResponse.error(error));
    }
}
