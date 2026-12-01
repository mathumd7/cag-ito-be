package com.company.vendordoc.bank.controller;

import com.company.vendordoc.bank.dto.BankStatementResponse;
import com.company.vendordoc.bank.dto.BankTransactionResponse;
import com.company.vendordoc.bank.service.BankStatementService;
import com.company.vendordoc.common.response.ApiResponse;
import com.company.vendordoc.invoice.dto.response.InvoiceResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/bank-statements")
@RequiredArgsConstructor
@Tag(name = "Bank Statement Management", description = "Endpoints for importing, viewing, and reconciling bank statements")
public class BankStatementController {

    private final BankStatementService bankStatementService;

    @GetMapping
    @Operation(summary = "List all bank statement documents")
    public ResponseEntity<ApiResponse<List<BankStatementResponse>>> getAllBankStatements() {
        return ResponseEntity.ok(ApiResponse.success(bankStatementService.getAllStatements()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get bank statement details with all transactions")
    public ResponseEntity<ApiResponse<BankStatementResponse>> getBankStatementById(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(bankStatementService.getStatementById(id)));
    }

    @GetMapping("/{id}/transactions")
    @Operation(summary = "Get transactions for a bank statement with filters")
    public ResponseEntity<ApiResponse<List<BankTransactionResponse>>> getTransactionsByStatementId(
            @PathVariable UUID id,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(ApiResponse.success(bankStatementService.getTransactionsByStatementId(id, search, status)));
    }

    @GetMapping("/transactions/{txId}")
    @Operation(summary = "Get single transaction by ID")
    public ResponseEntity<ApiResponse<BankTransactionResponse>> getTransactionById(@PathVariable UUID txId) {
        return ResponseEntity.ok(ApiResponse.success(bankStatementService.getTransactionById(txId)));
    }

    @GetMapping("/transactions/{txId}/matching-invoice")
    @Operation(summary = "Retrieve matching invoice for bank transaction (Two-way relationship)")
    public ResponseEntity<ApiResponse<InvoiceResponse>> getMatchingInvoiceForTransaction(@PathVariable UUID txId) {
        return ResponseEntity.ok(ApiResponse.success(bankStatementService.getMatchingInvoiceForTransaction(txId)));
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload and parse bank statement file (CSV, Excel, PDF)")
    public ResponseEntity<ApiResponse<BankStatementResponse>> uploadBankStatement(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "bankName", required = false) String bankName) {
        BankStatementResponse response = bankStatementService.uploadAndProcessBankStatement(file, bankName);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete single bank statement by ID")
    public ResponseEntity<ApiResponse<Void>> deleteBankStatement(@PathVariable UUID id) {
        bankStatementService.deleteStatement(id);
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    @DeleteMapping
    @Operation(summary = "Clear all bank statements")
    public ResponseEntity<ApiResponse<Void>> clearAllBankStatements() {
        bankStatementService.clearAllStatements();
        return ResponseEntity.ok(ApiResponse.success(null));
    }
}
