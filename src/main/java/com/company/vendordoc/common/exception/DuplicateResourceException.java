package com.company.vendordoc.common.exception;

/**
 * Thrown when attempting to create or process a resource that already exists.
 */
public class DuplicateResourceException extends BaseException {

    public DuplicateResourceException(String message) {
        super(ErrorCode.DUPLICATE_RESOURCE, message);
    }

    public DuplicateResourceException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }

    public static DuplicateResourceException forInvoice(String invoiceNumber, String vendorName) {
        return new DuplicateResourceException(
                ErrorCode.DUPLICATE_INVOICE,
                String.format("Duplicate invoice detected: Invoice '%s' from vendor '%s' already exists.", invoiceNumber, vendorName)
        );
    }
}
