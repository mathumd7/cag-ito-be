package com.company.vendordoc.invoice.dto.response;

import com.company.vendordoc.invoice.entity.Invoice;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InvoiceResponse {

    private UUID id;
    private String invoiceNumber;
    private LocalDate invoiceDate;
    private LocalDate dueDate;
    private VendorSummary vendor;
    private String poNumber;
    private String doNumber;
    private String customerName;
    private String currency;
    private String paymentTerms;
    private BigDecimal subtotal;
    private BigDecimal discount;
    private BigDecimal freight;
    private BigDecimal gst;
    private BigDecimal totalAmount;
    private Double confidence;
    private String processingStatus;
    private String approvalStatus;
    private String rejectionReason;
    private String source;
    private UUID documentId;
    private String originalFilename;
    private List<InvoiceLineItemResponse> lineItems;
    private List<ValidationResultResponse> validationResults;
    private Instant createdAt;
    private Instant updatedAt;

    // Two-Way Bank Statement Matching fields
    private UUID matchedTransactionId;
    private String matchedTransactionReference;
    private UUID matchedStatementId;
    private UUID reconciliationId;
    private String reconciliationStatus;

    @com.fasterxml.jackson.annotation.JsonProperty("invoiceId")
    public String getInvoiceId() {
        return id != null ? id.toString() : null;
    }

    @com.fasterxml.jackson.annotation.JsonProperty("purchaseOrderNumber")
    public String getPurchaseOrderNumber() {
        return poNumber;
    }

    @com.fasterxml.jackson.annotation.JsonProperty("deliveryOrderNumber")
    public String getDeliveryOrderNumber() {
        return doNumber;
    }

    @com.fasterxml.jackson.annotation.JsonProperty("extractionConfidence")
    public Double getExtractionConfidence() {
        return confidence;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class VendorSummary {
        private UUID id;
        private String name;
        private String registrationNumber;
        private String address;
        private String email;
        private String phone;
        private String bankName;
        private String bankAccountNumber;
        private String swiftCode;
    }

    public static InvoiceResponse fromEntity(Invoice entity) {
        return InvoiceResponse.builder()
                .id(entity.getId())
                .invoiceNumber(entity.getInvoiceNumber())
                .invoiceDate(entity.getInvoiceDate())
                .dueDate(entity.getDueDate())
                .vendor(VendorSummary.builder()
                        .id(entity.getVendor().getId())
                        .name(entity.getVendor().getName())
                        .registrationNumber(entity.getVendor().getRegistrationNumber())
                        .address(entity.getVendor().getAddress())
                        .email(entity.getVendor().getContactEmail())
                        .phone(entity.getVendor().getPhone())
                        .bankName(entity.getVendor().getBankName())
                        .bankAccountNumber(entity.getVendor().getBankAccountNumber())
                        .swiftCode(entity.getVendor().getSwiftCode())
                        .build())
                .poNumber(entity.getPoNumber())
                .doNumber(entity.getDoNumber())
                .customerName(entity.getCustomerName())
                .currency(entity.getCurrency() != null && !entity.getCurrency().isBlank() ? entity.getCurrency() : "SGD")
                .paymentTerms(entity.getPaymentTerms())
                .subtotal(entity.getSubtotal())
                .discount(entity.getDiscount())
                .freight(entity.getFreight())
                .gst(entity.getGst())
                .totalAmount(entity.getTotalAmount())
                .confidence(entity.getExtractionConfidence())
                .processingStatus(entity.getProcessingStatus())
                .approvalStatus(entity.getApprovalStatus())
                .rejectionReason(entity.getRejectionReason())
                .source(entity.getSource())
                .documentId(entity.getOriginalDocument() != null ? entity.getOriginalDocument().getId() : null)
                .originalFilename(entity.getOriginalDocument() != null ? entity.getOriginalDocument().getOriginalFilename() : null)
                .lineItems(entity.getLineItems() != null ? entity.getLineItems().stream()
                        .map(InvoiceLineItemResponse::fromEntity)
                        .collect(Collectors.toList()) : List.of())
                .validationResults(entity.getValidationResults() != null ? entity.getValidationResults().stream()
                        .map(ValidationResultResponse::fromEntity)
                        .collect(Collectors.toList()) : List.of())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
