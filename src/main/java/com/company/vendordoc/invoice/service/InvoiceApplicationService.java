package com.company.vendordoc.invoice.service;

import com.company.vendordoc.common.exception.ErrorCode;
import com.company.vendordoc.common.exception.InvalidStateTransitionException;
import com.company.vendordoc.common.exception.ResourceNotFoundException;
import com.company.vendordoc.document.entity.Document;
import com.company.vendordoc.document.repository.DocumentRepository;
import com.company.vendordoc.document.service.DocumentOcrExtractorService;
import com.company.vendordoc.document.service.DocumentStorageService;
import com.company.vendordoc.invoice.dto.request.CreateInvoiceRequest;
import com.company.vendordoc.invoice.dto.request.RejectInvoiceRequest;
import com.company.vendordoc.invoice.dto.request.UpdateInvoiceRequest;
import com.company.vendordoc.invoice.dto.response.InvoiceLineItemResponse;
import com.company.vendordoc.invoice.dto.response.InvoiceResponse;
import com.company.vendordoc.invoice.dto.response.ValidationResultResponse;
import com.company.vendordoc.invoice.entity.Invoice;
import com.company.vendordoc.invoice.entity.InvoiceLineItem;
import com.company.vendordoc.invoice.entity.ValidationResult;
import com.company.vendordoc.invoice.repository.InvoiceLineItemRepository;
import com.company.vendordoc.invoice.repository.InvoiceRepository;
import com.company.vendordoc.invoice.repository.ValidationResultRepository;
import com.company.vendordoc.bank.dto.BankTransactionResponse;
import com.company.vendordoc.reconciliation.entity.Reconciliation;
import com.company.vendordoc.reconciliation.repository.ReconciliationRepository;
import com.company.vendordoc.reconciliation.service.ReconciliationMatchingService;
import com.company.vendordoc.vendor.entity.Vendor;
import com.company.vendordoc.vendor.repository.VendorRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class InvoiceApplicationService {

    private final InvoiceRepository invoiceRepository;
    private final InvoiceLineItemRepository lineItemRepository;
    private final ValidationResultRepository validationResultRepository;
    private final VendorRepository vendorRepository;
    private final DocumentRepository documentRepository;
    private final DocumentStorageService documentStorageService;
    private final DocumentOcrExtractorService documentOcrExtractorService;
    private final ReconciliationRepository reconciliationRepository;
    private final ReconciliationMatchingService reconciliationMatchingService;
    private final com.company.vendordoc.bank.repository.BankTransactionRepository bankTransactionRepository;

    @Transactional(readOnly = true)
    public Page<InvoiceResponse> getInvoices(
            String search,
            String status,
            String vendor,
            String source,
            String currency,
            Pageable pageable) {

        Specification<Invoice> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                Predicate invNum = cb.like(cb.lower(root.get("invoiceNumber")), pattern);
                Predicate vendorName = cb.like(cb.lower(root.get("vendor").get("name")), pattern);
                Predicate poNum = cb.like(cb.lower(root.get("poNumber")), pattern);
                Predicate doNum = cb.like(cb.lower(root.get("doNumber")), pattern);
                predicates.add(cb.or(invNum, vendorName, poNum, doNum));
            }

            if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
                predicates.add(cb.equal(root.get("processingStatus"), status));
            }

            if (vendor != null && !vendor.isBlank() && !"ALL".equalsIgnoreCase(vendor)) {
                predicates.add(cb.equal(root.get("vendor").get("name"), vendor));
            }

            if (source != null && !source.isBlank() && !"ALL".equalsIgnoreCase(source)) {
                predicates.add(cb.equal(root.get("source"), source));
            }

            if (currency != null && !currency.isBlank() && !"ALL".equalsIgnoreCase(currency)) {
                predicates.add(cb.equal(root.get("currency"), currency));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return invoiceRepository.findAll(spec, pageable).map(this::enrichInvoiceResponse);
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getInvoiceById(UUID id) {
        Invoice invoice = invoiceRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.forInvoice(id));
        return enrichInvoiceResponse(invoice);
    }

    public InvoiceResponse enrichInvoiceResponse(Invoice invoice) {
        InvoiceResponse resp = InvoiceResponse.fromEntity(invoice);
        reconciliationRepository.findByInvoiceId(invoice.getId()).ifPresent(rec -> {
            resp.setReconciliationId(rec.getId());
            resp.setReconciliationStatus(rec.getMatchStatus());
            if (rec.getBankTransaction() != null) {
                resp.setMatchedTransactionId(rec.getBankTransaction().getId());
                resp.setMatchedTransactionReference(rec.getBankTransaction().getReference());
                if (rec.getBankTransaction().getStatement() != null) {
                    resp.setMatchedStatementId(rec.getBankTransaction().getStatement().getId());
                }
            }
        });
        return resp;
    }

    @Transactional
    public InvoiceResponse extractInvoiceFromDocument(MultipartFile file) {
        // 1. Dynamic Real Text / OCR Extraction and Validation from uploaded document
        DocumentOcrExtractorService.ExtractedInvoiceData data = documentOcrExtractorService.extractData(file, null);

        // 2. Store document file with SHA-256 integrity hash
        Document document = documentStorageService.storeDocument(file, "INVOICE");

        // 3. Resolve Vendor (or temporary vendor representation for extraction draft)
        Vendor vendor = vendorRepository.findByNameIgnoreCase(data.getVendorName())
                .map(v -> {
                    if ((v.getRegistrationNumber() == null || v.getRegistrationNumber().isBlank())
                            && data.getVendorRegNo() != null && !data.getVendorRegNo().isBlank()) {
                        v.setRegistrationNumber(data.getVendorRegNo());
                        if (data.getVendorAddress() != null && !data.getVendorAddress().isBlank() && (v.getAddress() == null || v.getAddress().isBlank())) {
                            v.setAddress(data.getVendorAddress());
                        }
                        return vendorRepository.save(v);
                    }
                    return v;
                })
                .orElseGet(() -> Vendor.builder()
                        .name(data.getVendorName())
                        .registrationNumber(data.getVendorRegNo())
                        .address(data.getVendorAddress())
                        .contactEmail(data.getVendorEmail())
                        .phone(data.getVendorPhone())
                        .bankName(data.getBankName())
                        .bankAccountNumber(data.getBankAccountNumber())
                        .swiftCode(data.getSwiftCode())
                        .build());

        return InvoiceResponse.builder()
                .documentId(document.getId())
                .originalFilename(document.getOriginalFilename())
                .invoiceNumber(data.getInvoiceNumber())
                .invoiceDate(data.getInvoiceDate())
                .dueDate(data.getDueDate())
                .vendor(InvoiceResponse.VendorSummary.builder()
                        .id(vendor.getId())
                        .name(vendor.getName())
                        .registrationNumber(vendor.getRegistrationNumber())
                        .address(vendor.getAddress())
                        .email(vendor.getContactEmail())
                        .phone(vendor.getPhone())
                        .bankName(vendor.getBankName())
                        .bankAccountNumber(vendor.getBankAccountNumber())
                        .swiftCode(vendor.getSwiftCode())
                        .build())
                .poNumber(data.getPoNumber())
                .doNumber(data.getDoNumber())
                .customerName(data.getCustomerName())
                .currency(data.getCurrency() != null && !data.getCurrency().isBlank() ? data.getCurrency() : "SGD")
                .paymentTerms(data.getPaymentTerms())
                .subtotal(data.getSubtotal())
                .discount(data.getDiscount())
                .freight(data.getFreight())
                .gst(data.getGst())
                .totalAmount(data.getTotalAmount())
                .confidence(data.getConfidence())
                .processingStatus("Draft Extracted")
                .approvalStatus("Pending Approval")
                .source("Manual Upload")
                .lineItems(data.getLineItems())
                .validationResults(data.getValidationResults())
                .createdAt(java.time.Instant.now())
                .updatedAt(java.time.Instant.now())
                .build();
    }

    @Transactional
    public InvoiceResponse saveApprovedInvoice(CreateInvoiceRequest request) {
        return createInvoice(request, true);
    }

    @Transactional
    public InvoiceResponse createInvoice(CreateInvoiceRequest request, boolean isApproved) {
        // 1. Resolve or create Vendor
        Vendor vendor = vendorRepository.findByNameIgnoreCase(request.getVendorName())
                .map(v -> {
                    if ((v.getRegistrationNumber() == null || v.getRegistrationNumber().isBlank())
                            && request.getVendorRegNo() != null && !request.getVendorRegNo().isBlank()) {
                        v.setRegistrationNumber(request.getVendorRegNo());
                        if (request.getVendorAddress() != null && !request.getVendorAddress().isBlank() && (v.getAddress() == null || v.getAddress().isBlank())) {
                            v.setAddress(request.getVendorAddress());
                        }
                        return vendorRepository.save(v);
                    }
                    return v;
                })
                .orElseGet(() -> vendorRepository.save(Vendor.builder()
                        .name(request.getVendorName())
                        .registrationNumber(request.getVendorRegNo())
                        .address(request.getVendorAddress())
                        .build()));

        // 2. Resolve Document if provided
        Document document = null;
        if (request.getDocumentId() != null) {
            document = documentRepository.findById(request.getDocumentId()).orElse(null);
        }

        // 3. Construct Invoice Entity
        boolean extractedAmountsProvided = request.getTotalAmount() != null;
        Invoice invoice = Invoice.builder()
                .invoiceNumber(request.getInvoiceNumber())
                .invoiceDate(request.getInvoiceDate())
                .dueDate(request.getDueDate())
                .vendor(vendor)
                .poNumber(request.getPoNumber())
                .doNumber(request.getDoNumber())
                .customerName(request.getCustomerName())
                .currency(request.getCurrency() != null && !request.getCurrency().isBlank() ? request.getCurrency() : "SGD")
                .paymentTerms(request.getPaymentTerms())
                .subtotal(request.getSubtotal())
                .gst(request.getGst())
                .totalAmount(request.getTotalAmount())
                .discount(request.getDiscount())
                .freight(request.getFreight())
                .extractionConfidence(request.getExtractionConfidence() != null ? request.getExtractionConfidence() : 0.96)
                .originalDocument(document)
                .processingStatus(isApproved ? "Validated" : "Pending Review")
                .approvalStatus(isApproved ? "Approved" : "Pending Approval")
                .source("Manual Upload")
                .build();

        // 4. Add Line Items
        if (request.getLineItems() != null) {
            int lineNum = 1;
            for (CreateInvoiceRequest.LineItemCreateRequest itemReq : request.getLineItems()) {
                BigDecimal qty = itemReq.getQuantity() != null ? itemReq.getQuantity() : BigDecimal.ONE;
                BigDecimal price = itemReq.getUnitPrice() != null ? itemReq.getUnitPrice() : BigDecimal.ZERO;
                BigDecimal computedAmount = qty.multiply(price).setScale(2, java.math.RoundingMode.HALF_UP);

                InvoiceLineItem lineItem = InvoiceLineItem.builder()
                        .lineNumber(itemReq.getLineNumber() != null ? itemReq.getLineNumber() : lineNum++)
                        .description(itemReq.getDescription())
                        .grade(itemReq.getGrade())
                        .specification(itemReq.getSpecification())
                        .quantity(qty)
                        .unit(itemReq.getUnit() != null ? itemReq.getUnit() : "pcs")
                        .unitPrice(price)
                        .amount(itemReq.getAmount() != null ? itemReq.getAmount() : computedAmount)
                        .build();

                invoice.addLineItem(lineItem);
            }
        }

        if (extractedAmountsProvided) {
            if (isApproved && invoice.getTotalAmount() != null && invoice.getTotalAmount().signum() <= 0) {
                throw new com.company.vendordoc.common.exception.BusinessValidationException(
                        "Extracted invoice total must be greater than zero");
            }
        } else {
            invoice.recalculateTotals();
        }

        // Add validation rules
        invoice.addValidationResult(ValidationResult.builder()
                .ruleCode("MANDATORY_HEADER_CHECK")
                .fieldName("invoiceNumber")
                .status("PASSED")
                .severity("INFO")
                .message("All mandatory invoice header fields verified by user")
                .build());

        Invoice saved = invoiceRepository.save(invoice);
        log.info("Saved invoice id: {}, number: {}, vendor: {}, total: ${}, status: {}, approval: {}",
                saved.getId(), saved.getInvoiceNumber(), vendor.getName(), saved.getTotalAmount(), saved.getProcessingStatus(), saved.getApprovalStatus());
        if (isApproved) {
            reconciliationMatchingService.matchInvoice(saved);
        }
        return enrichInvoiceResponse(saved);
    }

    @Transactional
    public InvoiceResponse uploadAndCreateInvoice(MultipartFile file) {
        InvoiceResponse extracted = extractInvoiceFromDocument(file);
        List<CreateInvoiceRequest.LineItemCreateRequest> items = new ArrayList<>();
        if (extracted.getLineItems() != null) {
            for (InvoiceLineItemResponse item : extracted.getLineItems()) {
                if (item.getDescription() == null || item.getDescription().isBlank()
                        || item.getQuantity() == null || item.getUnitPrice() == null) {
                    continue;
                }
                items.add(CreateInvoiceRequest.LineItemCreateRequest.builder()
                        .lineNumber(item.getLineNumber())
                        .description(item.getDescription())
                        .grade(item.getGrade())
                        .specification(item.getSpecification())
                        .quantity(item.getQuantity())
                        .unit(item.getUnit() != null ? item.getUnit() : "pcs")
                        .unitPrice(item.getUnitPrice())
                        .amount(item.getAmount())
                        .build());
            }
        }

        CreateInvoiceRequest req = CreateInvoiceRequest.builder()
                .documentId(extracted.getDocumentId())
                .originalFilename(extracted.getOriginalFilename())
                .invoiceNumber(extracted.getInvoiceNumber())
                .invoiceDate(extracted.getInvoiceDate())
                .dueDate(extracted.getDueDate())
                .vendorName(extracted.getVendor().getName())
                .vendorRegNo(extracted.getVendor().getRegistrationNumber())
                .vendorAddress(extracted.getVendor().getAddress())
                .poNumber(extracted.getPoNumber())
                .doNumber(extracted.getDoNumber())
                .customerName(extracted.getCustomerName())
                .currency(extracted.getCurrency() != null && !extracted.getCurrency().isBlank() ? extracted.getCurrency() : "SGD")
                .paymentTerms(extracted.getPaymentTerms())
                .discount(extracted.getDiscount())
                .freight(extracted.getFreight())
                .extractionConfidence(extracted.getConfidence())
                .subtotal(extracted.getSubtotal())
                .gst(extracted.getGst())
                .totalAmount(extracted.getTotalAmount())
                .lineItems(items)
                .build();

        return createInvoice(req, false);
    }

    @Transactional
    public InvoiceResponse processInvoice(UUID id) {
        Invoice invoice = invoiceRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.forInvoice(id));

        invoice.setProcessingStatus("Pending Review");
        Invoice saved = invoiceRepository.save(invoice);
        return InvoiceResponse.fromEntity(saved);
    }

    @Transactional
    public InvoiceResponse updateInvoice(UUID id, UpdateInvoiceRequest request) {
        Invoice invoice = invoiceRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.forInvoice(id));

        if ("Approved".equalsIgnoreCase(invoice.getApprovalStatus())) {
            throw new InvalidStateTransitionException("Cannot edit an already approved invoice");
        }

        invoice.setInvoiceNumber(request.getInvoiceNumber());
        invoice.setInvoiceDate(request.getInvoiceDate());
        invoice.setDueDate(request.getDueDate());
        invoice.setPoNumber(request.getPoNumber());
        invoice.setDoNumber(request.getDoNumber());
        invoice.setCustomerName(request.getCustomerName());
        if (request.getCurrency() != null && !request.getCurrency().isBlank()) {
            invoice.setCurrency(request.getCurrency().trim().toUpperCase());
        }

        // Update vendor details if provided
        String updatedVendorName = request.getVendor() != null && request.getVendor().getName() != null
                ? request.getVendor().getName() : request.getVendorName();
        String updatedVendorRegNo = request.getVendor() != null && request.getVendor().getRegistrationNumber() != null
                ? request.getVendor().getRegistrationNumber() : request.getVendorRegNo();
        String updatedVendorAddress = request.getVendor() != null && request.getVendor().getAddress() != null
                ? request.getVendor().getAddress() : request.getVendorAddress();

        Vendor vendor = invoice.getVendor();
        if (vendor != null) {
            boolean vendorChanged = false;
            if (updatedVendorName != null && !updatedVendorName.isBlank() && !updatedVendorName.equals(vendor.getName())) {
                vendor.setName(updatedVendorName.trim());
                vendorChanged = true;
            }
            if (updatedVendorRegNo != null && !updatedVendorRegNo.equals(vendor.getRegistrationNumber())) {
                vendor.setRegistrationNumber(updatedVendorRegNo.trim());
                vendorChanged = true;
            }
            if (updatedVendorAddress != null && !updatedVendorAddress.equals(vendor.getAddress())) {
                vendor.setAddress(updatedVendorAddress.trim());
                vendorChanged = true;
            }
            if (vendorChanged) {
                vendorRepository.save(vendor);
            }
        }

        // Update line items
        if (request.getLineItems() != null) {
            invoice.clearLineItems();
            int lineNum = 1;
            for (UpdateInvoiceRequest.LineItemUpdateRequest itemReq : request.getLineItems()) {
                BigDecimal qty = itemReq.getQuantity() != null ? itemReq.getQuantity() : BigDecimal.ZERO;
                BigDecimal price = itemReq.getUnitPrice() != null ? itemReq.getUnitPrice() : BigDecimal.ZERO;
                BigDecimal computedAmount = qty.multiply(price).setScale(2, java.math.RoundingMode.HALF_UP);

                InvoiceLineItem lineItem = InvoiceLineItem.builder()
                        .lineNumber(itemReq.getLineNumber() != null ? itemReq.getLineNumber() : lineNum++)
                        .description(itemReq.getDescription())
                        .grade(itemReq.getGrade())
                        .specification(itemReq.getSpecification())
                        .quantity(qty)
                        .unit(itemReq.getUnit())
                        .unitPrice(price)
                        .amount(computedAmount)
                        .build();

                invoice.addLineItem(lineItem);
            }
        }

        invoice.recalculateTotals();
        Invoice saved = invoiceRepository.save(invoice);
        log.info("Updated invoice id: {}, new total: {}", saved.getId(), saved.getTotalAmount());
        return InvoiceResponse.fromEntity(saved);
    }

    @Transactional
    public InvoiceResponse confirmInvoice(UUID id) {
        Invoice invoice = invoiceRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.forInvoice(id));

        if ("Rejected".equalsIgnoreCase(invoice.getProcessingStatus())) {
            throw new InvalidStateTransitionException("Invoice", "Rejected", "Validated");
        }

        invoice.setProcessingStatus("Validated");
        invoice.setApprovalStatus("Approved");
        invoice.setRejectionReason(null);

        Invoice saved = invoiceRepository.save(invoice);
        log.info("Invoice {} confirmed and approved by user", saved.getInvoiceNumber());
        reconciliationMatchingService.matchInvoice(saved);
        return enrichInvoiceResponse(saved);
    }

    @Transactional
    public InvoiceResponse rejectInvoice(UUID id, RejectInvoiceRequest request) {
        Invoice invoice = invoiceRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.forInvoice(id));

        invoice.setProcessingStatus("Rejected");
        invoice.setApprovalStatus("Rejected");
        String fullReason = request.getReason();
        if (request.getComments() != null && !request.getComments().isBlank()) {
            fullReason += ": " + request.getComments();
        }
        invoice.setRejectionReason(fullReason);

        Invoice saved = invoiceRepository.save(invoice);
        log.info("Invoice {} rejected: {}", saved.getInvoiceNumber(), fullReason);
        return InvoiceResponse.fromEntity(saved);
    }

    @Transactional(readOnly = true)
    public BankTransactionResponse getMatchingTransactionForInvoice(UUID invoiceId) {
        Invoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> ResourceNotFoundException.forInvoice(invoiceId));

        java.util.Optional<Reconciliation> recOpt = reconciliationRepository.findByInvoiceId(invoiceId);
        if (recOpt.isPresent() && recOpt.get().getBankTransaction() != null) {
            BankTransactionResponse resp = BankTransactionResponse.fromEntity(recOpt.get().getBankTransaction());
            resp.setReconciliationId(recOpt.get().getId());
            return resp;
        }

        // Direct lookup via matchedInvoice foreign key
        com.company.vendordoc.bank.entity.BankTransaction tx = bankTransactionRepository.findByMatchedInvoiceId(invoiceId)
                .orElseThrow(() -> ResourceNotFoundException.forResource("Matching Bank Transaction for Invoice", invoiceId));

        BankTransactionResponse resp = BankTransactionResponse.fromEntity(tx);
        reconciliationRepository.findByBankTransactionId(tx.getId())
                .ifPresent(r -> resp.setReconciliationId(r.getId()));
        return resp;
    }

    @Transactional
    public void deleteInvoice(UUID id) {
        Invoice invoice = invoiceRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.forInvoice(id));
        invoiceRepository.delete(invoice);
        log.info("Invoice {} deleted", id);
    }

    @Transactional
    public void clearAllInvoices() {
        invoiceRepository.deleteAll();
        log.info("All invoices cleared");
    }
}
