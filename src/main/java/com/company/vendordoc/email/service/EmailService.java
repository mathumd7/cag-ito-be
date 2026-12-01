package com.company.vendordoc.email.service;

import com.company.vendordoc.common.exception.BusinessValidationException;
import com.company.vendordoc.common.exception.ResourceNotFoundException;
import com.company.vendordoc.email.dto.EmailDto;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailService {

    private final Map<String, EmailDto> emailStore = new ConcurrentHashMap<>();

    @PostConstruct
    public void initMockEmails() {
        EmailDto eml1 = EmailDto.builder()
                .id("eml-001")
                .sender("vendor@natsteel.com")
                .senderName("NatSteel Accounts Payable")
                .recipient("invoices@ourcompany.com")
                .subject("Invoice NS-INV-2026-00125 - NatSteel Holdings")
                .receivedDate("2026-09-15T09:15:00Z")
                .bodyPreview("Dear Finance Team, Please find attached our invoice NS-INV-2026-00125 for steel reinforcement supplies.")
                .processingStatus("Validated")
                .invoiceNumber("NS-INV-2026-00125")
                .vendorName("NatSteel Holdings Pte Ltd")
                .isRead(true)
                .attachments(new ArrayList<>(List.of(
                        EmailDto.EmailAttachmentDto.builder()
                                .id("att-001")
                                .filename("NS-INV-2026-00125.pdf")
                                .fileType("application/pdf")
                                .size("1.4 MB")
                                .processingStatus("Validated")
                                .extractedInvoiceId("inv-001")
                                .extractedDate("2026-09-15T09:30:00Z")
                                .build()
                )))
                .build();

        EmailDto eml2 = EmailDto.builder()
                .id("eml-002")
                .sender("ebanking@dbs.com")
                .senderName("DBS Electronic Statement Delivery")
                .recipient("finance@ourcompany.com")
                .subject("DBS Corporate Operating Account Statement - September 2026")
                .receivedDate("2026-09-22T08:00:00Z")
                .bodyPreview("Your electronic corporate account statement and transaction ledger for September 2026 is attached.")
                .processingStatus("Validated")
                .isRead(true)
                .attachments(new ArrayList<>(List.of(
                        EmailDto.EmailAttachmentDto.builder()
                                .id("att-002")
                                .filename("DBS_Corporate_Operating_Sep2026.csv")
                                .fileType("text/csv")
                                .size("48 KB")
                                .processingStatus("Completed")
                                .extractedDate("2026-09-22T08:15:00Z")
                                .build()
                )))
                .build();

        EmailDto eml3 = EmailDto.builder()
                .id("eml-003")
                .sender("billing@abclimited.com")
                .senderName("ABC Limited Accounts")
                .recipient("invoices@ourcompany.com")
                .subject("Invoice INV1001 & Payment Advice - ABC Limited")
                .receivedDate("2026-09-25T10:00:00Z")
                .bodyPreview("Please find attached Invoice INV1001 for $50,000.00 settling against transaction TXN12345.")
                .processingStatus("Pending Review")
                .invoiceNumber("INV1001")
                .vendorName("ABC Limited")
                .isRead(false)
                .attachments(new ArrayList<>(List.of(
                        EmailDto.EmailAttachmentDto.builder()
                                .id("att-003")
                                .filename("INV1001_ABC_Limited.pdf")
                                .fileType("application/pdf")
                                .size("1.1 MB")
                                .processingStatus("Pending Review")
                                .build()
                )))
                .build();

        emailStore.put(eml1.getId(), eml1);
        emailStore.put(eml2.getId(), eml2);
        emailStore.put(eml3.getId(), eml3);
    }

    public void saveEmail(EmailDto email) {
        if (email != null && email.getId() != null) {
            emailStore.put(email.getId(), email);
        }
    }

    public List<EmailDto> getEmails(String search, String status) {
        return emailStore.values().stream()
                .filter(eml -> {
                    if (search != null && !search.isBlank()) {
                        String q = search.trim().toLowerCase();
                        boolean matches = eml.getSender().toLowerCase().contains(q) ||
                                          eml.getSubject().toLowerCase().contains(q) ||
                                          (eml.getInvoiceNumber() != null && eml.getInvoiceNumber().toLowerCase().contains(q)) ||
                                          (eml.getVendorName() != null && eml.getVendorName().toLowerCase().contains(q));
                        if (!matches) return false;
                    }
                    if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
                        return status.equalsIgnoreCase(eml.getProcessingStatus());
                    }
                    return true;
                })
                .sorted(Comparator.comparing(EmailDto::getReceivedDate).reversed())
                .collect(Collectors.toList());
    }

    public EmailDto getEmailById(String id) {
        EmailDto eml = emailStore.get(id);
        if (eml == null) {
            throw ResourceNotFoundException.forResource("Email", id);
        }
        return eml;
    }

    @Transactional
    public Map<String, Object> processEmailAttachment(String emailId, String attachmentId) {
        EmailDto email = getEmailById(emailId);
        EmailDto.EmailAttachmentDto targetAttachment = email.getAttachments().stream()
                .filter(a -> a.getId().equals(attachmentId))
                .findFirst()
                .orElseThrow(() -> ResourceNotFoundException.forResource("EmailAttachment", attachmentId));

        String filename = targetAttachment.getFilename().toLowerCase();
        if (!filename.endsWith(".pdf") && !filename.endsWith(".csv") && !filename.endsWith(".png") && !filename.endsWith(".jpg") && !filename.endsWith(".jpeg") && !filename.endsWith(".webp") && !filename.endsWith(".xlsx") && !filename.endsWith(".xls")) {
            targetAttachment.setProcessingStatus("Failed");
            throw new BusinessValidationException("Unsupported attachment format or corrupted document: " + targetAttachment.getFilename());
        }

        targetAttachment.setProcessingStatus("Processed");
        targetAttachment.setExtractedDate(Instant.now().toString());

        Map<String, Object> response = new HashMap<>();
        response.put("attachmentId", attachmentId);
        response.put("status", "Processed");
        response.put("filename", targetAttachment.getFilename());
        response.put("message", "Email attachment processed. Document reconciliation operates via direct document upload.");
        email.setProcessingStatus("Validated");
        return response;
    }
}
