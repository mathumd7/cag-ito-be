package com.company.vendordoc.bank.dto;

import com.company.vendordoc.bank.entity.BankStatement;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BankStatementResponse {

    private UUID id;
    private String statementName;
    private String bankName;
    private String accountNumber;
    private String statementPeriod;
    private Integer transactionCount;
    private BigDecimal totalDebit;
    private BigDecimal totalCredit;
    private String processingStatus;
    private Instant uploadedDate;
    private String fileName;
    private String fileSize;
    private List<BankTransactionResponse> transactions;

    public static BankStatementResponse fromEntity(BankStatement entity, boolean includeTransactions) {
        return BankStatementResponse.builder()
                .id(entity.getId())
                .statementName(entity.getStatementName())
                .bankName(entity.getBankName())
                .accountNumber(entity.getAccountNumber())
                .statementPeriod(entity.getStatementPeriod())
                .transactionCount(entity.getTransactionCount())
                .totalDebit(entity.getTotalDebit())
                .totalCredit(entity.getTotalCredit())
                .processingStatus(entity.getProcessingStatus())
                .uploadedDate(entity.getUploadedDate())
                .fileName(entity.getFileName())
                .fileSize(entity.getFileSize())
                .transactions(includeTransactions && entity.getTransactions() != null
                        ? entity.getTransactions().stream().map(BankTransactionResponse::fromEntity).collect(Collectors.toList())
                        : null)
                .build();
    }
}
