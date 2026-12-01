package com.company.vendordoc.invoice.dto.response;

import com.company.vendordoc.invoice.entity.InvoiceLineItem;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InvoiceLineItemResponse {

    private UUID id;
    private Integer lineNumber;
    private String description;
    private String grade;
    private String specification;
    private BigDecimal quantity;
    private String unit;
    private BigDecimal unitPrice;
    private BigDecimal amount;

    public static InvoiceLineItemResponse fromEntity(InvoiceLineItem item) {
        return InvoiceLineItemResponse.builder()
                .id(item.getId())
                .lineNumber(item.getLineNumber())
                .description(item.getDescription())
                .grade(item.getGrade())
                .specification(item.getSpecification())
                .quantity(item.getQuantity())
                .unit(item.getUnit())
                .unitPrice(item.getUnitPrice())
                .amount(item.getAmount())
                .build();
    }
}
