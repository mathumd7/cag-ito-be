package com.company.vendordoc.invoice.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateInvoiceRequest {

    private UUID documentId;
    private String originalFilename;

    @NotBlank(message = "Invoice number is mandatory")
    private String invoiceNumber;

    @NotNull(message = "Invoice date is mandatory")
    private LocalDate invoiceDate;

    private LocalDate dueDate;

    @NotBlank(message = "Vendor name is mandatory")
    private String vendorName;

    private String vendorRegNo;
    private String vendorAddress;

    private String poNumber;

    private String doNumber;
    private String customerName;
    private String currency;
    private String paymentTerms;

    @PositiveOrZero
    private BigDecimal discount;

    @PositiveOrZero
    private BigDecimal freight;

    private Double extractionConfidence;
    private BigDecimal subtotal;
    private BigDecimal gst;
    private BigDecimal totalAmount;

    @Valid
    private List<LineItemCreateRequest> lineItems;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LineItemCreateRequest {
        private Integer lineNumber;

        @NotBlank(message = "Line item description is mandatory")
        private String description;

        private String grade;
        private String specification;

        @NotNull(message = "Quantity is mandatory")
        private BigDecimal quantity;

        @NotBlank(message = "Unit is mandatory")
        private String unit;

        @NotNull(message = "Unit price is mandatory")
        private BigDecimal unitPrice;

        private BigDecimal amount;
    }
}
