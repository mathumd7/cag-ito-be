package com.company.vendordoc.bank.dto;

import com.company.vendordoc.bank.entity.BankTransaction;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BankTransactionResponse {

    private UUID id;
    private UUID statementId;
    private LocalDate date;
    private String reference;
    private String description;
    private BigDecimal debit;
    private BigDecimal credit;
    private BigDecimal amount;
    private String currency;
    private String counterparty;
    private String status; // 'Reconciled', 'Partially Matched', 'Unmatched', 'Exception'
    private UUID matchedInvoiceId;
    private String matchedInvoiceNumber;
    private UUID reconciliationId;

    public static BankTransactionResponse fromEntity(BankTransaction entity) {
        return BankTransactionResponse.builder()
                .id(entity.getId())
                .statementId(entity.getStatement() != null ? entity.getStatement().getId() : null)
                .date(entity.getTransactionDate())
                .reference(entity.getReference())
                .description(entity.getDescription())
                .debit(entity.getDebit())
                .credit(entity.getCredit())
                .amount(entity.getAmount())
                .currency(entity.getCurrency())
                .counterparty(entity.getCounterparty())
                .status(entity.getStatus())
                .matchedInvoiceId(entity.getMatchedInvoice() != null ? entity.getMatchedInvoice().getId() : null)
                .matchedInvoiceNumber(entity.getMatchedInvoice() != null ? entity.getMatchedInvoice().getInvoiceNumber() : null)
                .build();
    }
}
