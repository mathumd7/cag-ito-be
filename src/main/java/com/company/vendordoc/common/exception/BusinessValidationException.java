package com.company.vendordoc.common.exception;

import com.company.vendordoc.common.response.ApiError;
import lombok.Getter;

import java.util.ArrayList;
import java.util.List;

/**
 * Thrown when business rules or invoice sanity validations fail.
 */
@Getter
public class BusinessValidationException extends BaseException {

    private final List<ApiError.ValidationErrorDetail> validationErrors;

    public BusinessValidationException(String message) {
        super(ErrorCode.VALIDATION_FAILED, message);
        this.validationErrors = new ArrayList<>();
    }

    public BusinessValidationException(String message, List<ApiError.ValidationErrorDetail> validationErrors) {
        super(ErrorCode.VALIDATION_FAILED, message);
        this.validationErrors = validationErrors != null ? validationErrors : new ArrayList<>();
    }

    public BusinessValidationException(ErrorCode errorCode, String message, List<ApiError.ValidationErrorDetail> validationErrors) {
        super(errorCode, message);
        this.validationErrors = validationErrors != null ? validationErrors : new ArrayList<>();
    }
}
