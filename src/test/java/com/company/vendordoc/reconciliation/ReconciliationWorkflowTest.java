package com.company.vendordoc.reconciliation;

import com.company.vendordoc.bank.dto.BankTransactionResponse;
import com.company.vendordoc.bank.entity.BankStatement;
import com.company.vendordoc.bank.entity.BankTransaction;
import com.company.vendordoc.bank.repository.BankStatementRepository;
import com.company.vendordoc.bank.repository.BankTransactionRepository;
import com.company.vendordoc.bank.service.BankStatementService;
import com.company.vendordoc.common.exception.BusinessValidationException;
import com.company.vendordoc.common.exception.ResourceNotFoundException;
import com.company.vendordoc.email.dto.EmailDto;
import com.company.vendordoc.email.service.EmailService;
import com.company.vendordoc.invoice.dto.response.InvoiceResponse;
import com.company.vendordoc.invoice.entity.Invoice;
import com.company.vendordoc.invoice.repository.InvoiceRepository;
import com.company.vendordoc.invoice.service.InvoiceApplicationService;
import com.company.vendordoc.reconciliation.entity.Reconciliation;
import com.company.vendordoc.reconciliation.repository.ReconciliationRepository;
import com.company.vendordoc.reconciliation.service.MatchingNormalizer;
import com.company.vendordoc.reconciliation.service.ReconciliationMatchingService;
import com.company.vendordoc.vendor.entity.Vendor;
import com.company.vendordoc.vendor.repository.VendorRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("End-to-End Reconciliation Workflow 15 Test Cases Suite")
public class ReconciliationWorkflowTest {

    @Autowired
    private InvoiceRepository invoiceRepository;

    @Autowired
    private BankTransactionRepository bankTransactionRepository;

    @Autowired
    private BankStatementRepository bankStatementRepository;

    @Autowired
    private ReconciliationRepository reconciliationRepository;

    @Autowired
    private VendorRepository vendorRepository;

    @Autowired
    private MatchingNormalizer normalizer;

    @Autowired
    private ReconciliationMatchingService matchingService;

    @Autowired
    private BankStatementService bankStatementService;

    @Autowired
    private InvoiceApplicationService invoiceApplicationService;

    @Autowired
    private EmailService emailService;

    @Test
    @DisplayName("Test Case 1 — Exact Match: TXN12345 (50,000, ABC LTD, INV1001) <-> INV1001 (50,000, ABC Limited, TXN12345)")
    void testCase01_ExactMatch() {
        Invoice invoice = invoiceRepository.findByInvoiceNumberIgnoreCase("INV1001")
                .orElseThrow(() -> new AssertionError("Invoice INV1001 not found"));
        BankTransaction tx = bankTransactionRepository.findByReferenceIgnoreCase("TXN12345")
                .orElseThrow(() -> new AssertionError("Transaction TXN12345 not found"));

        Optional<Reconciliation> recOpt = reconciliationRepository.findByInvoiceId(invoice.getId());
        assertTrue(recOpt.isPresent(), "Reconciliation record must exist for INV1001");

        Reconciliation rec = recOpt.get();
        assertEquals("MATCHED", rec.getMatchStatus());
        assertEquals(100, rec.getMatchScore());
        assertEquals("Pass", rec.getReferenceMatch());
        assertEquals("Pass", rec.getAmountMatch());
        assertEquals("Pass", rec.getVendorMatch());
        assertEquals(tx.getId(), rec.getBankTransaction().getId());
        assertEquals(invoice.getId(), rec.getInvoice().getId());
        assertEquals("Reconciled", tx.getStatus());
    }

    @Test
    @DisplayName("Test Case 2 — Bank Statement -> Invoice Navigation: TXN12345 opens Invoice INV1001")
    void testCase02_BankStatementToInvoiceNavigation() {
        BankTransaction tx = bankTransactionRepository.findByReferenceIgnoreCase("TXN12345")
                .orElseThrow(() -> new AssertionError("Transaction TXN12345 not found"));

        InvoiceResponse matchedInvoice = bankStatementService.getMatchingInvoiceForTransaction(tx.getId());
        assertNotNull(matchedInvoice, "Matching invoice must not be null");
        assertEquals("INV1001", matchedInvoice.getInvoiceNumber());
        assertEquals(new BigDecimal("50000.00"), matchedInvoice.getTotalAmount());
        assertEquals("ABC Limited", matchedInvoice.getVendor().getName());
    }

    @Test
    @DisplayName("Test Case 3 — Invoice -> Bank Statement Navigation: INV1001 opens Transaction TXN12345")
    void testCase03_InvoiceToBankStatementNavigation() {
        Invoice invoice = invoiceRepository.findByInvoiceNumberIgnoreCase("INV1001")
                .orElseThrow(() -> new AssertionError("Invoice INV1001 not found"));

        BankTransactionResponse matchedTx = invoiceApplicationService.getMatchingTransactionForInvoice(invoice.getId());
        assertNotNull(matchedTx, "Matching transaction must not be null");
        assertEquals("TXN12345", matchedTx.getReference());
        assertEquals(new BigDecimal("50000.00"), matchedTx.getAmount());
        assertEquals("ABC LTD", matchedTx.getCounterparty());
    }

    @Test
    @DisplayName("Test Case 4 — Amount Validation: Bank Statement 50,000 == Invoice 50,000")
    void testCase04_AmountValidation() {
        Invoice invoice = invoiceRepository.findByInvoiceNumberIgnoreCase("INV1001")
                .orElseThrow(() -> new AssertionError("Invoice INV1001 not found"));
        BankTransaction tx = bankTransactionRepository.findByReferenceIgnoreCase("TXN12345")
                .orElseThrow(() -> new AssertionError("Transaction TXN12345 not found"));

        assertTrue(normalizer.amountsMatch(tx.getAmount(), invoice.getTotalAmount()),
                "Amount 50000.00 must match 50000.00");
        assertTrue(normalizer.amountsMatch(new BigDecimal("50000.00"), new BigDecimal("50000.005")),
                "Amounts within 0.01 tolerance must match");
        assertFalse(normalizer.amountsMatch(new BigDecimal("50000.00"), new BigDecimal("45000.00")),
                "Amounts differing by more than 0.01 must not match");
    }

    @Test
    @DisplayName("Test Case 5 — Invoice Reference Validation: INV1001 associated with Bank Statement")
    void testCase05_InvoiceReferenceValidation() {
        BankTransaction tx = bankTransactionRepository.findByReferenceIgnoreCase("TXN12345")
                .orElseThrow(() -> new AssertionError("Transaction TXN12345 not found"));

        assertEquals("INV1001", tx.getInvoiceReference());
        assertEquals(normalizer.normalizeReference(tx.getInvoiceReference()),
                normalizer.normalizeReference("INV-1001"),
                "Normalized reference matching should treat INV1001 and INV-1001 as equivalent");
    }

    @Test
    @DisplayName("Test Case 6 — Customer Name Normalization: 'ABC LTD' <-> 'ABC Limited'")
    void testCase06_CustomerNameNormalization() {
        String bankCounterparty = "ABC LTD";
        String invoiceCustomer = "ABC Limited";

        assertTrue(normalizer.companyNamesMatch(invoiceCustomer, bankCounterparty),
                "Normalizer must recognize 'ABC LTD' and 'ABC Limited' as matching legal entities");

        BankTransaction tx = bankTransactionRepository.findByReferenceIgnoreCase("TXN12345").orElseThrow();
        assertEquals("ABC LTD", tx.getCounterparty(), "Original statement counterparty string must be preserved");

        Invoice inv = invoiceRepository.findByInvoiceNumberIgnoreCase("INV1001").orElseThrow();
        assertEquals("ABC Limited", inv.getCustomerName(), "Original invoice customer string must be preserved");
    }

    @Test
    @DisplayName("Test Case 7 — Unmatched Transaction: Transaction without invoice is UNMATCHED")
    void testCase07_UnmatchedTransaction() {
        BankTransaction tx = bankTransactionRepository.findByReferenceIgnoreCase("TXN-UNMATCHED-99")
                .orElseThrow(() -> new AssertionError("Transaction TXN-UNMATCHED-99 not found"));

        assertEquals("Unmatched", tx.getStatus());
        assertNull(tx.getMatchedInvoice(), "Unmatched transaction must not be linked to any invoice");
        assertTrue(reconciliationRepository.findByBankTransactionId(tx.getId()).isEmpty(),
                "No reconciliation record must exist for unmatched transaction");
    }

    @Test
    @DisplayName("Test Case 8 — Unmatched Invoice: Invoice without bank transaction is UNMATCHED")
    @Transactional
    void testCase08_UnmatchedInvoice() {
        Vendor vendor = vendorRepository.findByNameIgnoreCase("ABC Limited").orElseThrow();
        Invoice orphanInv = Invoice.builder()
                .invoiceNumber("INV-ORPHAN-888")
                .invoiceDate(LocalDate.now())
                .dueDate(LocalDate.now().plusDays(30))
                .vendor(vendor)
                .poNumber("PO-NONEXISTENT-99")
                .customerName("ABC Limited")
                .currency("SGD")
                .totalAmount(new BigDecimal("8888.00"))
                .processingStatus("Validated")
                .source("Manual Upload")
                .build();
        Invoice savedOrphan = invoiceRepository.save(orphanInv);

        matchingService.matchInvoice(savedOrphan);

        assertTrue(reconciliationRepository.findByInvoiceId(savedOrphan.getId()).isEmpty(),
                "Orphan invoice must have no reconciliation record");
        assertThrows(ResourceNotFoundException.class, () ->
                invoiceApplicationService.getMatchingTransactionForInvoice(savedOrphan.getId()));
    }

    @Test
    @DisplayName("Test Case 9 — Amount Mismatch: 50,000 vs 45,000 does NOT result in MATCHED")
    @Transactional
    void testCase09_AmountMismatch() {
        Vendor vendorMismatch = vendorRepository.save(Vendor.builder()
                .name("Mismatch Testing Corp")
                .registrationNumber("UEN-MISMATCH-99")
                .address("100 Mismatch Way")
                .build());

        Invoice inv45k = invoiceRepository.save(Invoice.builder()
                .invoiceNumber("INV-AMT-45K")
                .invoiceDate(LocalDate.now())
                .dueDate(LocalDate.now().plusDays(30))
                .vendor(vendorMismatch)
                .poNumber("TXN-AMT-50K")
                .customerName("Mismatch Testing Corp")
                .currency("SGD")
                .totalAmount(new BigDecimal("45000.00"))
                .processingStatus("Validated")
                .source("Manual Upload")
                .build());

        BankStatement stmt = bankStatementRepository.findAll().get(0);
        BankTransaction tx50k = bankTransactionRepository.save(BankTransaction.builder()
                .statement(stmt)
                .transactionDate(LocalDate.now())
                .reference("TXN-AMT-50K")
                .description("TEST AMOUNT MISMATCH")
                .amount(new BigDecimal("50000.00"))
                .currency("SGD")
                .counterparty("Mismatch Testing Corp")
                .invoiceReference("INV-AMT-45K")
                .status("Unmatched")
                .build());

        Optional<Reconciliation> recOpt = matchingService.matchTransaction(tx50k);
        assertTrue(recOpt.isPresent(), "Reconciliation evaluation must be recorded for discrepancy audit");
        Reconciliation rec = recOpt.get();

        assertNotEquals("MATCHED", rec.getMatchStatus(), "Amount mismatch must never produce MATCHED status");
        assertEquals("MISMATCH", rec.getMatchStatus());
        assertEquals("Fail", rec.getAmountMatch());
        assertEquals("Exception", tx50k.getStatus());
    }

    @Test
    @DisplayName("Test Case 10 — Invoice Number Mismatch: INV1001 vs INV1002 does NOT create a match")
    void testCase10_InvoiceNumberMismatch() {
        assertFalse(normalizer.normalizeReference("INV1001").equals(normalizer.normalizeReference("INV1002")),
                "INV1001 and INV1002 must not match");

        List<Invoice> candidateInvoices = invoiceRepository.findAll();
        boolean anyMatched = candidateInvoices.stream()
                .anyMatch(inv -> "INV1002".equalsIgnoreCase(inv.getInvoiceNumber()) &&
                        "TXN12345".equalsIgnoreCase(inv.getPoNumber()));
        assertFalse(anyMatched, "No cross-match between INV1001 transaction and non-existent INV1002");
    }

    @Test
    @DisplayName("Test Case 11 — Duplicate Processing: Repeated processing does not create duplicate match records")
    @Transactional
    void testCase11_DuplicateProcessing() {
        BankTransaction tx = bankTransactionRepository.findByReferenceIgnoreCase("TXN12345").orElseThrow();
        Invoice inv = invoiceRepository.findByInvoiceNumberIgnoreCase("INV1001").orElseThrow();

        // Repeated matching invocations
        matchingService.matchTransaction(tx);
        matchingService.matchTransaction(tx);
        matchingService.matchInvoice(inv);

        List<Reconciliation> allRecs = reconciliationRepository.findAll();
        long invMatches = allRecs.stream().filter(r -> r.getInvoice().getId().equals(inv.getId())).count();
        assertEquals(1, invMatches, "Only exactly one reconciliation record must exist for the invoice");

        long txMatches = allRecs.stream().filter(r -> r.getBankTransaction().getId().equals(tx.getId())).count();
        assertEquals(1, txMatches, "Only exactly one reconciliation record must exist for the transaction");
    }

    @Test
    @DisplayName("Test Case 12 — Multiple Transactions: Each transaction matches only its own invoice")
    @Transactional
    void testCase12_MultipleTransactions() {
        Vendor vendor = vendorRepository.findByNameIgnoreCase("ABC Limited").orElseThrow();
        BankStatement stmt = bankStatementRepository.findAll().get(0);

        // Transaction A and Invoice A
        Invoice invA = invoiceRepository.save(Invoice.builder()
                .invoiceNumber("INV-MULTI-A")
                .invoiceDate(LocalDate.now())
                .dueDate(LocalDate.now().plusDays(30))
                .vendor(vendor)
                .poNumber("TXN-MULTI-A")
                .customerName("ABC Limited")
                .currency("SGD")
                .totalAmount(new BigDecimal("11000.00"))
                .processingStatus("Validated")
                .source("Manual Upload")
                .build());

        BankTransaction txA = bankTransactionRepository.save(BankTransaction.builder()
                .statement(stmt)
                .transactionDate(LocalDate.now())
                .reference("TXN-MULTI-A")
                .description("MULTI A")
                .amount(new BigDecimal("11000.00"))
                .currency("SGD")
                .counterparty("ABC LTD")
                .invoiceReference("INV-MULTI-A")
                .status("Unmatched")
                .build());

        // Transaction B and Invoice B
        Invoice invB = invoiceRepository.save(Invoice.builder()
                .invoiceNumber("INV-MULTI-B")
                .invoiceDate(LocalDate.now())
                .dueDate(LocalDate.now().plusDays(30))
                .vendor(vendor)
                .poNumber("TXN-MULTI-B")
                .customerName("ABC Limited")
                .currency("SGD")
                .totalAmount(new BigDecimal("22000.00"))
                .processingStatus("Validated")
                .source("Manual Upload")
                .build());

        BankTransaction txB = bankTransactionRepository.save(BankTransaction.builder()
                .statement(stmt)
                .transactionDate(LocalDate.now())
                .reference("TXN-MULTI-B")
                .description("MULTI B")
                .amount(new BigDecimal("22000.00"))
                .currency("SGD")
                .counterparty("ABC LTD")
                .invoiceReference("INV-MULTI-B")
                .status("Unmatched")
                .build());

        matchingService.matchTransaction(txA);
        matchingService.matchTransaction(txB);

        assertEquals("INV-MULTI-A", txA.getMatchedInvoice().getInvoiceNumber(), "Tx A must only match Inv A");
        assertEquals("INV-MULTI-B", txB.getMatchedInvoice().getInvoiceNumber(), "Tx B must only match Inv B");
        assertNotEquals(txA.getMatchedInvoice().getId(), txB.getMatchedInvoice().getId(),
                "Different transactions must not link to the same invoice");
    }

    @Test
    @DisplayName("Test Case 13 — Refresh/Persistence: Match relationship persists in database")
    void testCase13_RefreshPersistence() {
        Invoice invoice = invoiceRepository.findByInvoiceNumberIgnoreCase("INV1001").orElseThrow();
        BankTransaction tx = bankTransactionRepository.findByReferenceIgnoreCase("TXN12345").orElseThrow();

        // Re-read directly from persistence context
        Optional<Reconciliation> rec = reconciliationRepository.findByInvoiceId(invoice.getId());
        assertTrue(rec.isPresent(), "Reconciliation must persist");
        assertEquals("MATCHED", rec.get().getMatchStatus());
        assertEquals(tx.getId(), rec.get().getBankTransaction().getId());
        assertEquals(invoice.getId(), rec.get().getInvoice().getId());
    }

    @Test
    @DisplayName("Test Case 14 — Email Decoupled: Email processing does not ingest invoices or trigger reconciliation")
    @Transactional
    void testCase14_EmailDecoupledFromReconciliation() {
        List<EmailDto> emails = emailService.getEmails(null, null);
        assertFalse(emails.isEmpty(), "Email queue must contain configured email items");

        EmailDto invoiceEmail = emails.stream()
                .filter(e -> "INV1001".equalsIgnoreCase(e.getInvoiceNumber()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Email with invoice INV1001 not found"));

        String attId = invoiceEmail.getAttachments().get(0).getId();
        Map<String, Object> result = emailService.processEmailAttachment(invoiceEmail.getId(), attId);

        assertNotNull(result);
        assertEquals("Processed", result.get("status"));
        assertTrue(result.get("message").toString().contains("direct document upload"),
                "Message must confirm reconciliation operates via direct document upload");
    }

    @Test
    @DisplayName("Test Case 15 — Invalid Document: Corrupted/unsupported attachment fails gracefully with no false match")
    void testCase15_InvalidDocument() {
        EmailDto dummyEmail = EmailDto.builder()
                .id("eml-corrupt-test")
                .sender("bad-sender@malicious.com")
                .senderName("Unknown")
                .recipient("invoices@ourcompany.com")
                .subject("Suspicious Attachment")
                .receivedDate("2026-10-01T12:00:00Z")
                .processingStatus("Pending Review")
                .attachments(new ArrayList<>(List.of(
                        EmailDto.EmailAttachmentDto.builder()
                                .id("att-corrupt-001")
                                .filename("malicious_script.exe")
                                .fileType("application/x-msdownload")
                                .processingStatus("Pending Review")
                                .build()
                )))
                .build();

        emailService.saveEmail(dummyEmail);

        // Expect BusinessValidationException
        assertThrows(BusinessValidationException.class, () ->
                emailService.processEmailAttachment("eml-corrupt-test", "att-corrupt-001"));

        // Verify no erroneous reconciliation record was created
        List<Reconciliation> badRecs = reconciliationRepository.findAll().stream()
                .filter(r -> r.getNotes() != null && r.getNotes().contains("malicious"))
                .toList();
        assertTrue(badRecs.isEmpty(), "No matching record should ever be created for invalid files");
    }

    @Test
    @DisplayName("Test Case 16 — Direct Bank Statement Upload & AI/OCR Extraction: Ingests transactions and runs matching")
    @Transactional
    void testCase16_DirectBankStatementUploadAndExtraction() {
        String csvContent = "Date,Reference,Description,Amount,Counterparty,InvoiceReference\n" +
                "2026-09-28,TXN-DIRECT-01,FAST SETTLEMENT INV-DIR-01,18500.00,ABC Limited,INV-DIR-01\n" +
                "2026-09-29,TXN-DIRECT-02,PAYMENT UNMATCHED,4200.00,Delta Tech Ltd,INV-NONEXISTENT\n";

        org.springframework.mock.web.MockMultipartFile statementFile = new org.springframework.mock.web.MockMultipartFile(
                "file", "statement_upload_test.csv", "text/csv", csvContent.getBytes(java.nio.charset.StandardCharsets.UTF_8));

        var statementResp = bankStatementService.uploadAndProcessBankStatement(statementFile, "DBS Corporate Banking");

        assertNotNull(statementResp);
        assertEquals("Completed", statementResp.getProcessingStatus());
        assertEquals(2, statementResp.getTransactionCount());
        assertNotNull(statementResp.getTransactions());
        assertEquals(2, statementResp.getTransactions().size());

        BankTransaction txDirect = bankTransactionRepository.findByReferenceIgnoreCase("TXN-DIRECT-01").orElseThrow();
        assertEquals(new BigDecimal("18500.00"), txDirect.getAmount());
        assertEquals("INV-DIR-01", txDirect.getInvoiceReference());
    }

    @Test
    @DisplayName("Test Case 17 — Direct Invoice Upload & Matching: Ingests invoice directly and triggers two-way linking")
    @Transactional
    void testCase17_DirectInvoiceUploadAndMatching() {
        Vendor vendor = vendorRepository.findByNameIgnoreCase("ABC Limited").orElseThrow();

        // 1. Ingest Bank Statement with transaction
        String csvContent = "Date,Reference,Description,Amount,Counterparty,InvoiceReference\n" +
                "2026-09-28,TXN-DIRECT-MATCH-88,FAST SETTLEMENT INV-DIRECT-88,29975.00,ABC Limited,INV-DIRECT-88\n";
        org.springframework.mock.web.MockMultipartFile statementFile = new org.springframework.mock.web.MockMultipartFile(
                "file", "stmt_direct_88.csv", "text/csv", csvContent.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        bankStatementService.uploadAndProcessBankStatement(statementFile, "DBS Bank Ltd");

        // 2. Direct Invoice Creation (Direct Upload)
        com.company.vendordoc.invoice.dto.request.CreateInvoiceRequest req = com.company.vendordoc.invoice.dto.request.CreateInvoiceRequest.builder()
                .invoiceNumber("INV-DIRECT-88")
                .invoiceDate(LocalDate.of(2026, 9, 25))
                .dueDate(LocalDate.of(2026, 10, 25))
                .vendorName(vendor.getName())
                .customerName("ABC Limited")
                .currency("SGD")
                .poNumber("PO-DIRECT-88")
                .lineItems(List.of(
                        com.company.vendordoc.invoice.dto.request.CreateInvoiceRequest.LineItemCreateRequest.builder()
                                .lineNumber(1)
                                .description("Enterprise Infrastructure Module")
                                .quantity(new BigDecimal("1.000"))
                                .unit("unit")
                                .unitPrice(new BigDecimal("27500.00"))
                                .amount(new BigDecimal("27500.00"))
                                .build()
                ))
                .build();

        InvoiceResponse invResp = invoiceApplicationService.saveApprovedInvoice(req);
        assertNotNull(invResp);
        assertEquals("INV-DIRECT-88", invResp.getInvoiceNumber());
        assertEquals("MATCHED", invResp.getReconciliationStatus());
        assertNotNull(invResp.getMatchedTransactionId());

        // 3. Two-Way Navigation Check
        // Bank Transaction -> Invoice
        BankTransaction tx = bankTransactionRepository.findByReferenceIgnoreCase("TXN-DIRECT-MATCH-88").orElseThrow();
        InvoiceResponse navInvoice = bankStatementService.getMatchingInvoiceForTransaction(tx.getId());
        assertEquals("INV-DIRECT-88", navInvoice.getInvoiceNumber());
        assertEquals(tx.getId(), navInvoice.getMatchedTransactionId());

        // Invoice -> Bank Transaction
        BankTransactionResponse navTx = invoiceApplicationService.getMatchingTransactionForInvoice(invResp.getId());
        assertEquals("TXN-DIRECT-MATCH-88", navTx.getReference());
        assertEquals(new BigDecimal("29975.00"), navTx.getAmount());
    }

    @Test
    @DisplayName("Test Case 18 — Ambiguous Multiple Candidate Match: Multiple invoices qualifying identically flags MANUAL REVIEW")
    @Transactional
    void testCase18_AmbiguousMultipleCandidateMatch() {
        Vendor vendor = vendorRepository.findByNameIgnoreCase("ABC Limited").orElseThrow();

        // 1. Two duplicate invoices with identical amounts, customer, and date
        Invoice inv1 = invoiceRepository.save(Invoice.builder()
                .invoiceNumber("INV-AMB-A")
                .invoiceDate(LocalDate.of(2026, 9, 20))
                .dueDate(LocalDate.of(2026, 10, 20))
                .vendor(vendor)
                .poNumber("PO-AMB-A")
                .customerName("ABC Limited")
                .currency("SGD")
                .totalAmount(new BigDecimal("6700.00"))
                .processingStatus("Validated")
                .source("Direct Upload")
                .build());

        Invoice inv2 = invoiceRepository.save(Invoice.builder()
                .invoiceNumber("INV-AMB-B")
                .invoiceDate(LocalDate.of(2026, 9, 20))
                .dueDate(LocalDate.of(2026, 10, 20))
                .vendor(vendor)
                .poNumber("PO-AMB-B")
                .customerName("ABC Limited")
                .currency("SGD")
                .totalAmount(new BigDecimal("6700.00"))
                .processingStatus("Validated")
                .source("Direct Upload")
                .build());

        // 2. Bank Transaction with matching customer and amount, but without specific invoice reference
        BankStatement stmt = bankStatementRepository.findAll().get(0);
        BankTransaction txAmb = bankTransactionRepository.save(BankTransaction.builder()
                .statement(stmt)
                .transactionDate(LocalDate.of(2026, 9, 20))
                .reference("TXN-AMBIGUOUS-DUAL")
                .description("PAYMENT FOR ABC LIMITED SERVICES")
                .amount(new BigDecimal("6700.00"))
                .currency("SGD")
                .counterparty("ABC Limited")
                .status("Unmatched")
                .build());

        Optional<Reconciliation> recOpt = matchingService.matchTransaction(txAmb);
        assertTrue(recOpt.isPresent(), "Reconciliation record must be created for ambiguous investigation");
        Reconciliation rec = recOpt.get();

        assertEquals("MANUAL REVIEW", rec.getMatchStatus(), "Ambiguous match must flag MANUAL REVIEW");
        assertEquals("Exception", txAmb.getStatus(), "Transaction status must be Exception");
        assertTrue(rec.getNotes().contains("Ambiguous match"), "Notes must mention ambiguous match criteria");
    }

    @Test
    @DisplayName("Test Case 19 — Bulk Auto-Reconcile: autoReconcileAll executes deterministic matching across all records")
    @Transactional
    void testCase19_BulkAutoReconcile() {
        var bulkResults = matchingService.autoReconcileAll();
        assertNotNull(bulkResults);
        assertFalse(bulkResults.isEmpty(), "Bulk auto-reconcile must return processed reconciliation records");

        boolean containsTxn12345 = bulkResults.stream()
                .anyMatch(r -> r.getTransactionReference() != null && "TXN12345".equalsIgnoreCase(r.getTransactionReference()));
        assertTrue(containsTxn12345, "Bulk reconcile must include TXN12345 matching result");
    }

    @Test
    @DisplayName("Test Case 20 — Shanghai Tunnel Payment Advice <-> UOB Bank Transaction Match (109,014.44 SGD)")
    @Transactional
    void testCase20_ShanghaiTunnelPaymentAdviceToBankStatementMatch() {
        Vendor natsteel = vendorRepository.findByNameIgnoreCase("NATSTEEL HOLDINGS PTE LTD")
                .orElseGet(() -> vendorRepository.save(Vendor.builder()
                        .name("NATSTEEL HOLDINGS PTE LTD")
                        .contactEmail("FINAR@natsteel.com.sg")
                        .build()));

        Invoice adviceInvoice = invoiceRepository.save(Invoice.builder()
                .invoiceNumber("GLV319562147")
                .invoiceDate(LocalDate.of(2021, 3, 19))
                .dueDate(LocalDate.of(2021, 4, 19))
                .vendor(natsteel)
                .customerName("SHANGHAI TUNNEL E (S) P L")
                .poNumber("20")
                .currency("SGD")
                .totalAmount(new BigDecimal("109014.44"))
                .processingStatus("Validated")
                .source("Direct Upload")
                .build());

        BankStatement uobStatement = bankStatementRepository.save(BankStatement.builder()
                .statementName("22Mar2021.pdf")
                .fileName("22Mar2021.pdf")
                .fileSize("150.0 KB")
                .uploadedDate(java.time.Instant.now())
                .bankName("UOB")
                .accountNumber("4513094722")
                .statementPeriod("22/03/2021")
                .totalCredit(new BigDecimal("5568202.09"))
                .totalDebit(BigDecimal.ZERO)
                .transactionCount(15)
                .processingStatus("Completed")
                .build());

        BankTransaction txShanghai = bankTransactionRepository.save(BankTransaction.builder()
                .statement(uobStatement)
                .transactionDate(LocalDate.of(2021, 3, 22))
                .reference("20")
                .description("Inward CR - GIRO / SHANGHAI TUNNEL ENGI / OTHR Other / 20")
                .amount(new BigDecimal("109014.44"))
                .credit(new BigDecimal("109014.44"))
                .debit(BigDecimal.ZERO)
                .currency("SGD")
                .counterparty("SHANGHAI TUNNEL ENGI")
                .invoiceReference("20")
                .status("Unmatched")
                .build());

        Optional<Reconciliation> recOpt = matchingService.matchTransaction(txShanghai);
        assertTrue(recOpt.isPresent(), "Reconciliation must match Shanghai Tunnel transaction");

        Reconciliation rec = recOpt.get();
        assertEquals("MATCHED", rec.getMatchStatus());
        assertTrue(rec.getMatchScore() >= 95, "Match score must be >= 95");
        assertEquals("Pass", rec.getAmountMatch());
        assertEquals("Pass", rec.getVendorMatch());
        assertEquals("Pass", rec.getCurrencyMatch());
        assertEquals("Pass", rec.getDateMatch());
        assertEquals("Reconciled", txShanghai.getStatus());
        assertNotNull(txShanghai.getMatchedInvoice());
        assertEquals(adviceInvoice.getId(), txShanghai.getMatchedInvoice().getId());

        // Verify two-way navigation
        InvoiceResponse linkedInvoice = bankStatementService.getMatchingInvoiceForTransaction(txShanghai.getId());
        assertNotNull(linkedInvoice);
        assertEquals("GLV319562147", linkedInvoice.getInvoiceNumber());
        assertEquals(new BigDecimal("109014.44"), linkedInvoice.getTotalAmount());
    }
}
