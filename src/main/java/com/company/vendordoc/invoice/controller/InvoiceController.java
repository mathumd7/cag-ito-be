package com.company.vendordoc.invoice.controller;

import com.company.vendordoc.common.logging.CorrelationContext;
import com.company.vendordoc.common.response.ApiResponse;
import com.company.vendordoc.invoice.dto.request.RejectInvoiceRequest;
import com.company.vendordoc.invoice.dto.request.UpdateInvoiceRequest;
import com.company.vendordoc.invoice.dto.response.InvoiceResponse;
import com.company.vendordoc.invoice.service.InvoiceApplicationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/invoices")
@RequiredArgsConstructor
@Tag(name = "Invoice Processing", description = "Endpoints for managing, uploading, verifying, and approving vendor invoices")
public class InvoiceController {

    private final InvoiceApplicationService invoiceService;

    @GetMapping
    @Operation(summary = "Get paginated & filtered list of invoices")
    public ResponseEntity<ApiResponse<List<InvoiceResponse>>> getInvoices(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String vendor,
            @RequestParam(required = false) String source,
            @RequestParam(required = false) String currency,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "DESC") String sortDir
    ) {
        Sort sort = Sort.by(Sort.Direction.fromString(sortDir), sortBy);
        PageRequest pageRequest = PageRequest.of(page, size, sort);
        Page<InvoiceResponse> pageResult = invoiceService.getInvoices(search, status, vendor, source, currency, pageRequest);

        return ResponseEntity.ok(ApiResponse.success(pageResult, CorrelationContext.getCorrelationId()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get single invoice details by ID")
    public ResponseEntity<ApiResponse<InvoiceResponse>> getInvoiceById(@PathVariable UUID id) {
        InvoiceResponse response = invoiceService.getInvoiceById(id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping(value = "/extract", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Perform instant OCR extraction on invoice document without saving to DB")
    public ResponseEntity<ApiResponse<InvoiceResponse>> extractInvoice(@RequestParam("file") MultipartFile file) {
        InvoiceResponse response = invoiceService.extractInvoiceFromDocument(file);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping
    @Operation(summary = "Save user-approved and verified invoice into database")
    public ResponseEntity<ApiResponse<InvoiceResponse>> saveApprovedInvoice(@Valid @RequestBody com.company.vendordoc.invoice.dto.request.CreateInvoiceRequest request) {
        InvoiceResponse response = invoiceService.saveApprovedInvoice(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload vendor invoice document (PDF / Image)")
    public ResponseEntity<ApiResponse<InvoiceResponse>> uploadInvoice(@RequestParam("file") MultipartFile file) {
        InvoiceResponse response = invoiceService.uploadAndCreateInvoice(file);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
    }

    @PostMapping("/{id}/process")
    @Operation(summary = "Trigger processing pipeline for uploaded invoice")
    public ResponseEntity<ApiResponse<InvoiceResponse>> processInvoice(@PathVariable UUID id) {
        InvoiceResponse response = invoiceService.processInvoice(id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update and save corrections for an invoice")
    public ResponseEntity<ApiResponse<InvoiceResponse>> updateInvoice(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateInvoiceRequest request
    ) {
        InvoiceResponse response = invoiceService.updateInvoice(id, request);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping("/{id}/confirm")
    @Operation(summary = "Confirm & approve invoice")
    public ResponseEntity<ApiResponse<InvoiceResponse>> confirmInvoice(@PathVariable UUID id) {
        InvoiceResponse response = invoiceService.confirmInvoice(id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping("/{id}/reject")
    @Operation(summary = "Reject invoice with business reason")
    public ResponseEntity<ApiResponse<InvoiceResponse>> rejectInvoice(
            @PathVariable UUID id,
            @Valid @RequestBody RejectInvoiceRequest request
    ) {
        InvoiceResponse response = invoiceService.rejectInvoice(id, request);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/{id}/matching-transaction")
    @Operation(summary = "Retrieve matching bank statement transaction for invoice (Two-way relationship)")
    public ResponseEntity<ApiResponse<com.company.vendordoc.bank.dto.BankTransactionResponse>> getMatchingTransaction(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(invoiceService.getMatchingTransactionForInvoice(id)));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete invoice by ID")
    public ResponseEntity<ApiResponse<Void>> deleteInvoice(@PathVariable UUID id) {
        invoiceService.deleteInvoice(id);
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    @DeleteMapping
    @Operation(summary = "Clear all invoices")
    public ResponseEntity<ApiResponse<Void>> clearAllInvoices() {
        invoiceService.clearAllInvoices();
        return ResponseEntity.ok(ApiResponse.success(null));
    }
}
