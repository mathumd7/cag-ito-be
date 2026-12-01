package com.company.vendordoc.common.exception;

/**
 * Thrown when a requested resource (Invoice, Vendor, Document, etc.) is not found.
 */
public class ResourceNotFoundException extends BaseException {

    public ResourceNotFoundException(String message) {
        super(ErrorCode.RESOURCE_NOT_FOUND, message);
    }

    public ResourceNotFoundException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }

    public static ResourceNotFoundException forInvoice(Object id) {
        return new ResourceNotFoundException(ErrorCode.INVOICE_NOT_FOUND, "Invoice not found with id: " + id);
    }

    public static ResourceNotFoundException forResource(String resourceName, Object id) {
        return new ResourceNotFoundException(ErrorCode.RESOURCE_NOT_FOUND, resourceName + " not found with id: " + id);
    }
}
