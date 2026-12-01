package com.company.vendordoc.common.config;

import com.company.vendordoc.bank.entity.BankStatement;
import com.company.vendordoc.bank.entity.BankTransaction;
import com.company.vendordoc.bank.repository.BankStatementRepository;
import com.company.vendordoc.bank.repository.BankTransactionRepository;
import com.company.vendordoc.invoice.entity.Invoice;
import com.company.vendordoc.invoice.entity.InvoiceLineItem;
import com.company.vendordoc.invoice.entity.ValidationResult;
import com.company.vendordoc.invoice.repository.InvoiceRepository;
import com.company.vendordoc.reconciliation.service.ReconciliationMatchingService;
import com.company.vendordoc.vendor.entity.Vendor;
import com.company.vendordoc.vendor.repository.VendorRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Initializes baseline scenario records for Bank Statement and Invoice matching verification.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final VendorRepository vendorRepository;
    private final InvoiceRepository invoiceRepository;
    private final BankStatementRepository bankStatementRepository;
    private final BankTransactionRepository bankTransactionRepository;
    private final ReconciliationMatchingService matchingService;

    @Override
    @Transactional
    public void run(String... args) {
        if (invoiceRepository.count() > 0) {
            log.info("Database already contains records. Skipping test scenario initialization.");
            return;
        }

        log.info("Seeding test scenario: Bank Statement TXN12345 <-> Invoice INV1001 matching pairs...");

        // 1. Vendor: ABC Limited
        Vendor vendorAbc = vendorRepository.save(Vendor.builder()
                .name("ABC Limited")
                .registrationNumber("UEN-198802914K")
                .address("10 Marina Boulevard, #28-01 Marina Bay Financial Centre, Singapore 018983")
                .contactEmail("billing@abclimited.com")
                .phone("+65 6789 1234")
                .bankName("DBS Bank Ltd")
                .bankAccountNumber("003-901234-5")
                .swiftCode("DBSSSGSG")
                .build());

        Vendor vendorDelta = vendorRepository.save(Vendor.builder()
                .name("Delta Tech Ltd")
                .registrationNumber("UEN-200508821M")
                .address("15 Changi Business Park, Singapore")
                .contactEmail("accounts@deltatech.com")
                .build());

        // 2. Conceptual Test Scenario Invoice: INV1001
        // Amount: 50000, Customer: ABC Limited, Payment Reference: TXN12345
        Invoice inv1001 = Invoice.builder()
                .invoiceNumber("INV1001")
                .invoiceDate(LocalDate.of(2026, 9, 15))
                .dueDate(LocalDate.of(2026, 10, 15))
                .vendor(vendorAbc)
                .poNumber("PO-2026-9001")
                .doNumber("DO-2026-9001")
                .customerName("ABC Limited")
                .currency("SGD")
                .paymentTerms("30 days")
                .subtotal(new BigDecimal("50000.00"))
                .discount(BigDecimal.ZERO)
                .freight(BigDecimal.ZERO)
                .gst(BigDecimal.ZERO)
                .totalAmount(new BigDecimal("50000.00"))
                .extractionConfidence(0.98)
                .processingStatus("Validated")
                .approvalStatus("Approved")
                .source("Direct Upload")
                .build();

        inv1001.addLineItem(InvoiceLineItem.builder()
                .lineNumber(1)
                .description("Enterprise Server Hardware & Infrastructure Setup")
                .quantity(new BigDecimal("1.000"))
                .unit("lot")
                .unitPrice(new BigDecimal("50000.00"))
                .amount(new BigDecimal("50000.00"))
                .build());

        inv1001.addValidationResult(ValidationResult.builder()
                .ruleCode("MANDATORY_HEADER_CHECK")
                .fieldName("invoiceNumber")
                .status("PASSED")
                .severity("INFO")
                .message("All header fields verified")
                .build());

        Invoice savedInv1001 = invoiceRepository.save(inv1001);

        // 3. Different Amount Scenario Invoice: INV-DIFF-202 ($15,000)
        Invoice invDiff = Invoice.builder()
                .invoiceNumber("INV-DIFF-202")
                .invoiceDate(LocalDate.of(2026, 9, 18))
                .dueDate(LocalDate.of(2026, 10, 18))
                .vendor(vendorDelta)
                .poNumber("PO-DELTA-202")
                .customerName("Delta Tech Ltd")
                .currency("SGD")
                .subtotal(new BigDecimal("15000.00"))
                .totalAmount(new BigDecimal("15000.00"))
                .extractionConfidence(0.95)
                .processingStatus("Validated")
                .approvalStatus("Approved")
                .source("Manual Upload")
                .build();

        invDiff.addLineItem(InvoiceLineItem.builder()
                .lineNumber(1)
                .description("Cloud Storage Subscription Q3")
                .quantity(new BigDecimal("1.000"))
                .unit("unit")
                .unitPrice(new BigDecimal("15000.00"))
                .amount(new BigDecimal("15000.00"))
                .build());

        invoiceRepository.save(invDiff);

        // 4. Bank Statement: DBS_Corporate_Operating_Sep2026.csv
        BankStatement stmt = BankStatement.builder()
                .statementName("DBS_Corporate_Operating_Sep2026.csv")
                .bankName("DBS Bank Ltd")
                .accountNumber("003-901234-5")
                .statementPeriod("01 Sep 2026 - 30 Sep 2026")
                .transactionCount(3)
                .totalDebit(new BigDecimal("65450.00"))
                .totalCredit(BigDecimal.ZERO)
                .processingStatus("Completed")
                .uploadedDate(Instant.now())
                .fileName("DBS_Corporate_Operating_Sep2026.csv")
                .fileSize("48 KB")
                .build();

        // Transaction 1: Conceptual Test Scenario
        // Reference: TXN12345, Amount: 50000, Customer: ABC LTD, Invoice Reference: INV1001
        BankTransaction tx1 = BankTransaction.builder()
                .statement(stmt)
                .transactionDate(LocalDate.of(2026, 9, 18))
                .reference("TXN12345")
                .description("FAST GIRO SETTLEMENT FOR INVOICE INV1001 ABC LTD")
                .amount(new BigDecimal("50000.00"))
                .debit(new BigDecimal("50000.00"))
                .credit(BigDecimal.ZERO)
                .currency("SGD")
                .counterparty("ABC LTD")
                .invoiceReference("INV1001")
                .status("Unmatched")
                .build();

        // Transaction 2: Different Amount Mismatch
        // Reference: TXN-DIFF-AMT-77, Amount: 12000, Invoice Reference: INV-DIFF-202 (Invoice has 15000)
        BankTransaction tx2 = BankTransaction.builder()
                .statement(stmt)
                .transactionDate(LocalDate.of(2026, 9, 20))
                .reference("TXN-DIFF-AMT-77")
                .description("PARTIAL PAYMENT FOR INV-DIFF-202")
                .amount(new BigDecimal("12000.00"))
                .debit(new BigDecimal("12000.00"))
                .credit(BigDecimal.ZERO)
                .currency("SGD")
                .counterparty("Delta Tech Ltd")
                .invoiceReference("INV-DIFF-202")
                .status("Unmatched")
                .build();

        // Transaction 3: No Match Unmatched
        BankTransaction tx3 = BankTransaction.builder()
                .statement(stmt)
                .transactionDate(LocalDate.of(2026, 9, 21))
                .reference("TXN-UNMATCHED-99")
                .description("PAYNOW SETTLEMENT DIRECT DEBIT DIVERSITY SERVICES")
                .amount(new BigDecimal("3450.00"))
                .debit(new BigDecimal("3450.00"))
                .credit(BigDecimal.ZERO)
                .currency("SGD")
                .counterparty("Diversity Services Pte")
                .status("Unmatched")
                .build();

        stmt.addTransaction(tx1);
        stmt.addTransaction(tx2);
        stmt.addTransaction(tx3);

        BankStatement savedStmt = bankStatementRepository.save(stmt);

        // 5. Execute Deterministic Matching Engine on persisted transactions
        for (BankTransaction tx : savedStmt.getTransactions()) {
            matchingService.matchTransaction(tx);
        }

        log.info("Initialized test scenario successfully.");
    }
}
