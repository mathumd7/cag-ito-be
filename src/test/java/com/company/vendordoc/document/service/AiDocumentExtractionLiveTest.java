package com.company.vendordoc.document.service;

import com.company.vendordoc.bank.entity.BankStatement;
import com.company.vendordoc.bank.entity.BankTransaction;
import com.company.vendordoc.bank.repository.BankStatementRepository;
import com.company.vendordoc.bank.repository.BankTransactionRepository;
import com.company.vendordoc.bank.service.BankStatementService;
import com.company.vendordoc.common.config.DocuMatchProperties;
import com.company.vendordoc.invoice.dto.response.InvoiceResponse;
import com.company.vendordoc.invoice.entity.Invoice;
import com.company.vendordoc.invoice.repository.InvoiceRepository;
import com.company.vendordoc.invoice.service.InvoiceApplicationService;
import com.company.vendordoc.reconciliation.entity.Reconciliation;
import com.company.vendordoc.reconciliation.repository.ReconciliationRepository;
import com.company.vendordoc.reconciliation.service.ReconciliationMatchingService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class AiDocumentExtractionLiveTest {

    @Autowired
    private AiDocumentExtractorService aiExtractorService;

    @Autowired
    private DocuMatchProperties docuMatchProperties;

    @Autowired
    private BankStatementService bankStatementService;

    @Autowired
    private InvoiceApplicationService invoiceService;

    @Autowired
    private BankStatementRepository statementRepository;

    @Autowired
    private BankTransactionRepository transactionRepository;

    @Autowired
    private InvoiceRepository invoiceRepository;

    @Autowired
    private ReconciliationRepository reconciliationRepository;

    @Autowired
    private ReconciliationMatchingService matchingService;

    @Test
    @DisplayName("Verify AI Configuration is secure and reads from environment without exposing secrets")
    void testAiConfigurationSecurity() {
        DocuMatchProperties.Ai ai = docuMatchProperties.getAi();
        assertThat(ai).isNotNull();
        assertThat(ai.isEnabled()).isTrue();

        // Verify toString() excludes apiKey and secretKey
        String debugString = ai.toString();
        assertThat(debugString).doesNotContain("apiKey=");
        assertThat(debugString).doesNotContain("secretKey=");
    }

    @Test
    @DisplayName("Verify AI Bank Statement & Invoice Extraction and Two-Way Reconciliation Linking")
    @Transactional
    void testEndToEndExtractionAndReconciliation() {
        String statementText = "Date,Reference,Description,Amount,Counterparty,InvoiceReference\n" +
                "2026-09-18,TXN-BEDROCK-777,Payment for INV-BEDROCK-777 SGD to SingTel Enterprise,15250.00,SingTel Enterprise Pte Ltd,INV-BEDROCK-777\n" +
                "2026-09-19,TXN-UNMATCHED-999,Miscellaneous Bank Fee,25.00,DBS Bank,\n";

        String invoiceText = "TAX INVOICE\n" +
                "Invoice No: INV-BEDROCK-777\n" +
                "Invoice Date: 2026-09-18\n" +
                "Due Date: 2026-10-18\n" +
                "Vendor: SingTel Enterprise Pte Ltd\n" +
                "UEN: 199201624D\n" +
                "Address: 31 Exeter Road, Comcentre, Singapore 239732\n" +
                "Bill To: Singapore Infrastructure Development Board\n" +
                "PO Number: PO-2026-99011\n" +
                "DO Number: DO-2026-33011\n" +
                "Currency: SGD\n" +
                "Payment Terms: 30 days\n" +
                "Item 1 Enterprise Cloud Hosting & Fiber Bandwidth 1 Units 13990.83 13990.83\n" +
                "Subtotal: SGD 13990.83\n" +
                "Total Amount: SGD 15250.00\n";

        // 1. Direct Upload Bank Statement
        MockMultipartFile statementFile = new MockMultipartFile(
                "file", "dbs_statement.csv", "text/csv",
                statementText.getBytes(StandardCharsets.UTF_8)
        );
        var stmtResp = bankStatementService.uploadAndProcessBankStatement(statementFile, "DBS Bank Ltd");
        assertThat(stmtResp).isNotNull();
        assertThat(stmtResp.getTransactions()).isNotEmpty();

        // Find the matched candidate transaction
        BankTransaction tx = transactionRepository.findByReference("TXN-BEDROCK-777")
                .orElse(transactionRepository.findById(stmtResp.getTransactions().get(0).getId()).orElse(null));
        assertThat(tx).isNotNull();
        assertThat(tx.getAmount()).isEqualByComparingTo(new BigDecimal("15250.00"));

        // 2. Direct Upload Invoice
        MockMultipartFile invoiceFile = new MockMultipartFile(
                "file", "singtel_invoice.txt", "text/plain",
                invoiceText.getBytes(StandardCharsets.UTF_8)
        );
        InvoiceResponse invResp = invoiceService.uploadAndCreateInvoice(invoiceFile);
        assertThat(invResp).isNotNull();
        assertThat(invResp.getInvoiceNumber()).isEqualTo("INV-BEDROCK-777");
        assertThat(invResp.getTotalAmount()).isEqualByComparingTo(new BigDecimal("15250.00"));

        // 3. Approve the extracted invoice to trigger automated reconciliation
        invResp = invoiceService.confirmInvoice(invResp.getId());
        assertThat(invResp.getApprovalStatus()).isEqualTo("Approved");

        Optional<Reconciliation> recOpt = reconciliationRepository.findByInvoiceId(invResp.getId());
        assertThat(recOpt).isPresent();
        Reconciliation rec = recOpt.get();
        assertThat(rec.getMatchStatus()).isEqualTo("MATCHED");
        assertThat(rec.getMatchScore()).isGreaterThanOrEqualTo(90);

        // 4. Two-Way Linking: Bank Transaction -> Invoice
        InvoiceResponse linkedInvoice = bankStatementService.getMatchingInvoiceForTransaction(tx.getId());
        assertThat(linkedInvoice).isNotNull();
        assertThat(linkedInvoice.getId()).isEqualTo(invResp.getId());
        assertThat(linkedInvoice.getInvoiceNumber()).isEqualTo("INV-BEDROCK-777");
        assertThat(linkedInvoice.getMatchedTransactionId()).isEqualTo(tx.getId());

        // 5. Two-Way Linking: Invoice -> Bank Transaction
        var linkedTx = invoiceService.getMatchingTransactionForInvoice(invResp.getId());
        assertThat(linkedTx).isNotNull();
        assertThat(linkedTx.getId()).isEqualTo(tx.getId());
        assertThat(linkedTx.getReference()).isEqualTo(tx.getReference());
    }
}
