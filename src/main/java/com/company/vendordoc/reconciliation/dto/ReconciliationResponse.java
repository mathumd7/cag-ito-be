package com.company.vendordoc.reconciliation.dto;

import com.company.vendordoc.reconciliation.entity.Reconciliation;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReconciliationResponse {

    private UUID id;
    private String invoiceId;
    private String invoiceNumber;
    private String vendorName;
    private String invoiceDate;
    private BigDecimal invoiceAmount;
    private String currency;

    private String transactionId;
    private String transactionDate;
    private String transactionReference;
    private String transactionDescription;
    private BigDecimal transactionAmount;
    private String counterparty;

    private String matchStatus; // 'MATCHED', 'PARTIAL MATCH', 'MISMATCH', 'UNMATCHED', 'MANUAL REVIEW'
    private Integer matchScore;
    private CriteriaMatches criteriaMatches;
    private String notes;
    private Instant reconciledAt;
    private String reconciledBy;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CriteriaMatches {
        private String referenceMatch;
        private String vendorMatch;
        private String amountMatch;
        private String currencyMatch;
        private String dateMatch;
    }

    public static ReconciliationResponse fromEntity(Reconciliation entity) {
        return ReconciliationResponse.builder()
                .id(entity.getId())
                .invoiceId(entity.getInvoice() != null ? entity.getInvoice().getId().toString() : null)
                .invoiceNumber(entity.getInvoice() != null ? entity.getInvoice().getInvoiceNumber() : null)
                .vendorName(entity.getInvoice() != null && entity.getInvoice().getVendor() != null ? entity.getInvoice().getVendor().getName() : null)
                .invoiceDate(entity.getInvoice() != null && entity.getInvoice().getInvoiceDate() != null ? entity.getInvoice().getInvoiceDate().toString() : null)
                .invoiceAmount(entity.getInvoice() != null ? entity.getInvoice().getTotalAmount() : null)
                .currency(entity.getInvoice() != null ? entity.getInvoice().getCurrency() : "SGD")
                .transactionId(entity.getBankTransaction() != null ? entity.getBankTransaction().getId().toString() : null)
                .transactionDate(entity.getBankTransaction() != null && entity.getBankTransaction().getTransactionDate() != null ? entity.getBankTransaction().getTransactionDate().toString() : null)
                .transactionReference(entity.getBankTransaction() != null ? entity.getBankTransaction().getReference() : null)
                .transactionDescription(entity.getBankTransaction() != null ? entity.getBankTransaction().getDescription() : null)
                .transactionAmount(entity.getBankTransaction() != null ? entity.getBankTransaction().getAmount() : null)
                .counterparty(entity.getBankTransaction() != null ? entity.getBankTransaction().getCounterparty() : null)
                .matchStatus(entity.getMatchStatus())
                .matchScore(entity.getMatchScore())
                .criteriaMatches(CriteriaMatches.builder()
                        .referenceMatch(entity.getReferenceMatch())
                        .vendorMatch(entity.getVendorMatch())
                        .amountMatch(entity.getAmountMatch())
                        .currencyMatch(entity.getCurrencyMatch())
                        .dateMatch(entity.getDateMatch())
                        .build())
                .notes(entity.getNotes())
                .reconciledAt(entity.getReconciledAt())
                .reconciledBy(entity.getReconciledBy())
                .build();
    }
}
