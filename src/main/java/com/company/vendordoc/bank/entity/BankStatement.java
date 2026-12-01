package com.company.vendordoc.bank.entity;

import com.company.vendordoc.common.domain.BaseEntity;
import com.company.vendordoc.document.entity.Document;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "bank_statements")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BankStatement extends BaseEntity {

    @Column(name = "statement_name", nullable = false)
    private String statementName;

    @Column(name = "bank_name", nullable = false, length = 150)
    private String bankName;

    @Column(name = "account_number", nullable = false, length = 100)
    private String accountNumber;

    @Column(name = "statement_period", length = 100)
    private String statementPeriod;

    @Column(name = "transaction_count", nullable = false)
    @Builder.Default
    private Integer transactionCount = 0;

    @Column(name = "total_debit", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal totalDebit = BigDecimal.ZERO;

    @Column(name = "total_credit", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal totalCredit = BigDecimal.ZERO;

    @Column(name = "processing_status", nullable = false, length = 50)
    @Builder.Default
    private String processingStatus = "Completed";

    @Column(name = "uploaded_date", nullable = false)
    @Builder.Default
    private Instant uploadedDate = Instant.now();

    @Column(name = "file_name", nullable = false)
    private String fileName;

    @Column(name = "file_size", length = 50)
    private String fileSize;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_id")
    private Document originalDocument;

    @OneToMany(mappedBy = "statement", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    private List<BankTransaction> transactions = new ArrayList<>();

    public void addTransaction(BankTransaction tx) {
        transactions.add(tx);
        tx.setStatement(this);
    }
}
