package com.company.vendordoc.reconciliation;

import com.company.vendordoc.bank.entity.BankStatement;
import com.company.vendordoc.bank.entity.BankTransaction;
import com.company.vendordoc.bank.repository.BankTransactionRepository;
import com.company.vendordoc.invoice.entity.Invoice;
import com.company.vendordoc.invoice.repository.InvoiceRepository;
import com.company.vendordoc.reconciliation.entity.Reconciliation;
import com.company.vendordoc.reconciliation.repository.ReconciliationRepository;
import com.company.vendordoc.reconciliation.service.MatchingNormalizer;
import com.company.vendordoc.reconciliation.service.ReconciliationMatchingService;
import com.company.vendordoc.vendor.entity.Vendor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Reconciliation Matching Engine Tests")
class ReconciliationMatchingServiceTest {

    @Mock
    private InvoiceRepository invoiceRepository;

    @Mock
    private BankTransactionRepository bankTransactionRepository;

    @Mock
    private ReconciliationRepository reconciliationRepository;

    private MatchingNormalizer normalizer;
    private ReconciliationMatchingService matchingService;

    private Vendor vendorAbc;
    private BankStatement statement;

    @BeforeEach
    void setUp() {
        normalizer = new MatchingNormalizer();
        matchingService = new ReconciliationMatchingService(
                normalizer,
                invoiceRepository,
                bankTransactionRepository,
                reconciliationRepository
        );

        vendorAbc = Vendor.builder()
                .name("ABC Limited")
                .registrationNumber("UEN-198802914K")
                .build();
        vendorAbc.setId(UUID.randomUUID());

        statement = BankStatement.builder()
                .statementName("DBS_Sep2026.csv")
                .bankName("DBS Bank Ltd")
                .accountNumber("003-901234-5")
                .build();
        statement.setId(UUID.randomUUID());

        // Default stubbing for saving
        lenient().when(reconciliationRepository.save(any(Reconciliation.class))).thenAnswer(i -> {
            Reconciliation r = i.getArgument(0);
            if (r.getId() == null) r.setId(UUID.randomUUID());
            return r;
        });
        lenient().when(bankTransactionRepository.save(any(BankTransaction.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    @DisplayName("Conceptual Test Scenario: TXN12345 ($50000, ABC LTD, INV1001) matches Invoice INV1001 ($50000, ABC Limited, TXN12345)")
    void testConceptualTestScenario_Matched() {
        // Conceptual Invoice: INV1001, $50000, ABC Limited, Payment Ref TXN12345
        Invoice invoice = Invoice.builder()
                .invoiceNumber("INV1001")
                .invoiceDate(LocalDate.of(2026, 9, 15))
                .dueDate(LocalDate.of(2026, 10, 15))
                .vendor(vendorAbc)
                .poNumber("PO-2026-9001")
                .customerName("ABC Limited")
                .totalAmount(new BigDecimal("50000.00"))
                .currency("SGD")
                .processingStatus("Validated")
                .build();
        invoice.setId(UUID.randomUUID());

        // Conceptual Bank Transaction: TXN12345, $50000, ABC LTD, Invoice Reference: INV1001
        BankTransaction tx = BankTransaction.builder()
                .statement(statement)
                .transactionDate(LocalDate.of(2026, 9, 18))
                .reference("TXN12345")
                .description("FAST GIRO SETTLEMENT FOR INVOICE INV1001 ABC LTD")
                .amount(new BigDecimal("50000.00"))
                .debit(new BigDecimal("50000.00"))
                .currency("SGD")
                .counterparty("ABC LTD")
                .invoiceReference("INV1001")
                .status("Unmatched")
                .build();
        tx.setId(UUID.randomUUID());

        when(invoiceRepository.findAll()).thenReturn(List.of(invoice));
        when(reconciliationRepository.findByInvoiceId(invoice.getId())).thenReturn(Optional.empty());
        when(reconciliationRepository.findByBankTransactionId(tx.getId())).thenReturn(Optional.empty());

        // Execute matching
        Optional<Reconciliation> result = matchingService.matchTransaction(tx);

        // Verify MATCHED outcome
        assertTrue(result.isPresent());
        Reconciliation rec = result.get();
        assertEquals("MATCHED", rec.getMatchStatus());
        assertEquals(100, rec.getMatchScore());
        assertEquals("Pass", rec.getReferenceMatch());
        assertEquals("Pass", rec.getAmountMatch());
        assertEquals("Pass", rec.getVendorMatch());

        // Verify two-way relationship
        assertEquals("Reconciled", tx.getStatus());
        assertEquals(invoice, tx.getMatchedInvoice());
        assertEquals(invoice, rec.getInvoice());
        assertEquals(tx, rec.getBankTransaction());
    }

    @Test
    @DisplayName("Scenario 1: Exact Match on Reference and Amount")
    void testExactMatch() {
        Invoice invoice = Invoice.builder()
                .invoiceNumber("INV-8888")
                .invoiceDate(LocalDate.now())
                .vendor(vendorAbc)
                .poNumber("PO-8888")
                .customerName("ABC Limited")
                .totalAmount(new BigDecimal("12500.00"))
                .currency("SGD")
                .build();
        invoice.setId(UUID.randomUUID());

        BankTransaction tx = BankTransaction.builder()
                .statement(statement)
                .transactionDate(LocalDate.now())
                .reference("REF-8888")
                .invoiceReference("INV-8888")
                .amount(new BigDecimal("12500.00"))
                .currency("SGD")
                .counterparty("ABC Limited")
                .description("Payment for INV-8888")
                .status("Unmatched")
                .build();
        tx.setId(UUID.randomUUID());

        when(invoiceRepository.findAll()).thenReturn(List.of(invoice));

        Optional<Reconciliation> result = matchingService.matchTransaction(tx);
        assertTrue(result.isPresent());
        assertEquals("MATCHED", result.get().getMatchStatus());
        assertEquals("Reconciled", tx.getStatus());
    }

    @Test
    @DisplayName("Scenario 2: Normalized Match (Hyphens and Case Insensitive)")
    void testNormalizedMatch() {
        // Invoice number has hyphen: "INV-1001", Transaction reference has no hyphen: "INV1001"
        Invoice invoice = Invoice.builder()
                .invoiceNumber("INV-1001")
                .invoiceDate(LocalDate.now())
                .vendor(vendorAbc)
                .customerName("ABC Limited")
                .totalAmount(new BigDecimal("50000.00"))
                .currency("SGD")
                .build();
        invoice.setId(UUID.randomUUID());

        BankTransaction tx = BankTransaction.builder()
                .statement(statement)
                .transactionDate(LocalDate.now())
                .reference("TXN-999")
                .invoiceReference("INV1001")
                .amount(new BigDecimal("50000.00"))
                .currency("SGD")
                .counterparty("ABC LTD.")
                .description("Settlement INV1001")
                .status("Unmatched")
                .build();
        tx.setId(UUID.randomUUID());

        when(invoiceRepository.findAll()).thenReturn(List.of(invoice));

        Optional<Reconciliation> result = matchingService.matchTransaction(tx);
        assertTrue(result.isPresent());
        assertEquals("MATCHED", result.get().getMatchStatus());
        assertEquals("Reconciled", tx.getStatus());
    }

    @Test
    @DisplayName("Scenario 3: No Match (Unmatched Record)")
    void testNoMatch() {
        BankTransaction tx = BankTransaction.builder()
                .statement(statement)
                .transactionDate(LocalDate.now())
                .reference("TXN-UNKNOWN-999")
                .amount(new BigDecimal("999.00"))
                .currency("SGD")
                .counterparty("Unknown Vendor")
                .status("Unmatched")
                .build();
        tx.setId(UUID.randomUUID());

        when(invoiceRepository.findAll()).thenReturn(List.of());

        Optional<Reconciliation> result = matchingService.matchTransaction(tx);
        assertFalse(result.isPresent());
        assertEquals("Unmatched", tx.getStatus());
        assertNull(tx.getMatchedInvoice());
    }

    @Test
    @DisplayName("Scenario 4: Different Amount (MISMATCH Exception)")
    void testDifferentAmount_Mismatch() {
        Invoice invoice = Invoice.builder()
                .invoiceNumber("INV1001")
                .invoiceDate(LocalDate.now())
                .vendor(vendorAbc)
                .totalAmount(new BigDecimal("50000.00"))
                .currency("SGD")
                .build();
        invoice.setId(UUID.randomUUID());

        BankTransaction tx = BankTransaction.builder()
                .statement(statement)
                .transactionDate(LocalDate.now())
                .reference("TXN12345")
                .invoiceReference("INV1001")
                .amount(new BigDecimal("45000.00")) // Different amount: 45000 vs 50000
                .currency("SGD")
                .counterparty("ABC Limited")
                .status("Unmatched")
                .build();
        tx.setId(UUID.randomUUID());

        when(invoiceRepository.findAll()).thenReturn(List.of(invoice));

        Optional<Reconciliation> result = matchingService.matchTransaction(tx);
        assertTrue(result.isPresent());
        Reconciliation rec = result.get();
        assertEquals("MISMATCH", rec.getMatchStatus());
        assertEquals(50, rec.getMatchScore());
        assertEquals("Exception", tx.getStatus());
    }

    @Test
    @DisplayName("Scenario 5: Different Invoice Number (Unmatched)")
    void testDifferentInvoiceNumber_Unmatched() {
        Invoice invoice = Invoice.builder()
                .invoiceNumber("INV-8888")
                .invoiceDate(LocalDate.now())
                .vendor(vendorAbc)
                .totalAmount(new BigDecimal("50000.00"))
                .currency("SGD")
                .build();
        invoice.setId(UUID.randomUUID());

        BankTransaction tx = BankTransaction.builder()
                .statement(statement)
                .transactionDate(LocalDate.now())
                .reference("TXN-DIFF-INV")
                .invoiceReference("INV-9999") // Different invoice number
                .amount(new BigDecimal("1234.00"))
                .currency("SGD")
                .counterparty("Different Corp")
                .status("Unmatched")
                .build();
        tx.setId(UUID.randomUUID());

        when(invoiceRepository.findAll()).thenReturn(List.of(invoice));

        Optional<Reconciliation> result = matchingService.matchTransaction(tx);
        assertFalse(result.isPresent());
        assertEquals("Unmatched", tx.getStatus());
    }

    @Test
    @DisplayName("Scenario 6: Ambiguous Match (Multiple matching candidates -> MANUAL REVIEW)")
    void testAmbiguousMatch() {
        Invoice inv1 = Invoice.builder()
                .invoiceNumber("INV-DUP-1")
                .invoiceDate(LocalDate.now())
                .vendor(vendorAbc)
                .totalAmount(new BigDecimal("5000.00"))
                .currency("SGD")
                .build();
        inv1.setId(UUID.randomUUID());

        Invoice inv2 = Invoice.builder()
                .invoiceNumber("INV-DUP-2")
                .invoiceDate(LocalDate.now())
                .vendor(vendorAbc)
                .totalAmount(new BigDecimal("5000.00"))
                .currency("SGD")
                .build();
        inv2.setId(UUID.randomUUID());

        BankTransaction tx = BankTransaction.builder()
                .statement(statement)
                .transactionDate(LocalDate.now())
                .reference("TXN-AMBIGUOUS")
                .amount(new BigDecimal("5000.00"))
                .currency("SGD")
                .counterparty("ABC Limited")
                .description("Payment for services")
                .status("Unmatched")
                .build();
        tx.setId(UUID.randomUUID());

        when(invoiceRepository.findAll()).thenReturn(List.of(inv1, inv2));

        Optional<Reconciliation> result = matchingService.matchTransaction(tx);
        assertTrue(result.isPresent());
        assertEquals("MANUAL REVIEW", result.get().getMatchStatus());
        assertEquals("Exception", tx.getStatus());
    }
}
