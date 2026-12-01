package com.company.vendordoc.bank.entity;

import com.company.vendordoc.common.domain.BaseEntity;
import com.company.vendordoc.invoice.entity.Invoice;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "bank_transactions")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BankTransaction extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "statement_id", nullable = false)
    private BankStatement statement;

    @Column(name = "transaction_date", nullable = false)
    private LocalDate transactionDate;

    @Column(name = "reference", nullable = false, length = 100)
    private String reference;

    @Column(name = "description", nullable = false, length = 500)
    private String description;

    @Column(name = "debit", precision = 15, scale = 2)
    private BigDecimal debit;

    @Column(name = "credit", precision = 15, scale = 2)
    private BigDecimal credit;

    @Column(name = "amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 10)
    @Builder.Default
    private String currency = "SGD";

    @Column(name = "counterparty", nullable = false)
    private String counterparty;

    @Column(name = "status", nullable = false, length = 50)
    @Builder.Default
    private String status = "Unmatched"; // 'Reconciled', 'Partially Matched', 'Unmatched', 'Exception'

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "matched_invoice_id")
    private Invoice matchedInvoice;

    @Column(name = "invoice_reference", length = 100)
    private String invoiceReference;
}
