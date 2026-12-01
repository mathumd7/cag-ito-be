package com.company.vendordoc.reconciliation.entity;

import com.company.vendordoc.bank.entity.BankTransaction;
import com.company.vendordoc.common.domain.BaseEntity;
import com.company.vendordoc.invoice.entity.Invoice;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "reconciliations")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Reconciliation extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false)
    private Invoice invoice;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "transaction_id", nullable = false)
    private BankTransaction bankTransaction;

    @Column(name = "match_status", nullable = false, length = 50)
    @Builder.Default
    private String matchStatus = "MATCHED"; // 'MATCHED', 'PARTIAL MATCH', 'MISMATCH', 'UNMATCHED', 'MANUAL REVIEW'

    @Column(name = "match_score", nullable = false)
    @Builder.Default
    private Integer matchScore = 100;

    @Column(name = "reference_match", nullable = false, length = 20)
    @Builder.Default
    private String referenceMatch = "Pass"; // 'Pass', 'Partial', 'Fail'

    @Column(name = "vendor_match", nullable = false, length = 20)
    @Builder.Default
    private String vendorMatch = "Pass";

    @Column(name = "amount_match", nullable = false, length = 20)
    @Builder.Default
    private String amountMatch = "Pass";

    @Column(name = "currency_match", nullable = false, length = 20)
    @Builder.Default
    private String currencyMatch = "Pass";

    @Column(name = "date_match", nullable = false, length = 20)
    @Builder.Default
    private String dateMatch = "Pass";

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @Column(name = "reconciled_at")
    private Instant reconciledAt;

    @Column(name = "reconciled_by", length = 100)
    private String reconciledBy;
}
