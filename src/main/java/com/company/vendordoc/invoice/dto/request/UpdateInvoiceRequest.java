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

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateInvoiceRequest {

    @NotBlank(message = "Invoice number is mandatory")
    private String invoiceNumber;

    @NotNull(message = "Invoice date is mandatory")
    private LocalDate invoiceDate;

    @NotNull(message = "Due date is mandatory")
    private LocalDate dueDate;

    private String poNumber;

    private String doNumber;

    private String customerName;

    private String currency;

    private String paymentTerms;

    private String vendorName;

    private String vendorRegNo;

    private String vendorAddress;

    private VendorUpdateRequest vendor;

    @PositiveOrZero
    private BigDecimal discount;

    @PositiveOrZero
    private BigDecimal freight;

    @Valid
    private List<LineItemUpdateRequest> lineItems;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class VendorUpdateRequest {
        private String name;
        private String registrationNumber;
        private String address;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LineItemUpdateRequest {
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
