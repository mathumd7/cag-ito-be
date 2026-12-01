package com.company.vendordoc.reconciliation.controller;

import com.company.vendordoc.common.exception.ResourceNotFoundException;
import com.company.vendordoc.common.response.ApiResponse;
import com.company.vendordoc.reconciliation.dto.ReconciliationResponse;
import com.company.vendordoc.reconciliation.entity.Reconciliation;
import com.company.vendordoc.reconciliation.repository.ReconciliationRepository;
import com.company.vendordoc.reconciliation.service.ReconciliationMatchingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/reconciliations")
@RequiredArgsConstructor
@Tag(name = "Reconciliation & Matching", description = "Endpoints for 3-way matching and reconciliation ledger")
public class ReconciliationController {

    private final ReconciliationRepository reconciliationRepository;
    private final ReconciliationMatchingService matchingService;

    @GetMapping
    @Operation(summary = "List all reconciliation matches with optional search and status filtering")
    public ResponseEntity<ApiResponse<List<ReconciliationResponse>>> getReconciliations(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String matchStatus) {

        List<Reconciliation> list = reconciliationRepository.findAll();
        List<ReconciliationResponse> filtered = list.stream()
                .filter(r -> {
                    if (search != null && !search.isBlank()) {
                        String q = search.trim().toLowerCase();
                        boolean match = (r.getInvoice() != null && r.getInvoice().getInvoiceNumber().toLowerCase().contains(q)) ||
                                        (r.getInvoice() != null && r.getInvoice().getVendor().getName().toLowerCase().contains(q)) ||
                                        (r.getBankTransaction() != null && r.getBankTransaction().getReference().toLowerCase().contains(q));
                        if (!match) return false;
                    }
                    if (matchStatus != null && !matchStatus.isBlank() && !"ALL".equalsIgnoreCase(matchStatus)) {
                        if ("AMBIGUOUS".equalsIgnoreCase(matchStatus) || "MANUAL REVIEW".equalsIgnoreCase(matchStatus)) {
                            return "MANUAL REVIEW".equalsIgnoreCase(r.getMatchStatus()) || "AMBIGUOUS".equalsIgnoreCase(r.getMatchStatus());
                        }
                        return matchStatus.equalsIgnoreCase(r.getMatchStatus());
                    }
                    return true;
                })
                .map(ReconciliationResponse::fromEntity)
                .collect(Collectors.toList());

        return ResponseEntity.ok(ApiResponse.success(filtered));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get reconciliation match record by ID")
    public ResponseEntity<ApiResponse<ReconciliationResponse>> getReconciliationById(@PathVariable UUID id) {
        Reconciliation rec = reconciliationRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.forResource("Reconciliation", id));
        return ResponseEntity.ok(ApiResponse.success(ReconciliationResponse.fromEntity(rec)));
    }

    @PostMapping("/{id}/confirm")
    @Operation(summary = "Confirm reconciliation match")
    public ResponseEntity<ApiResponse<ReconciliationResponse>> confirmReconciliation(@PathVariable UUID id) {
        Reconciliation rec = reconciliationRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.forResource("Reconciliation", id));

        rec.setMatchStatus("MATCHED");
        rec.setMatchScore(100);
        rec.setReconciledAt(java.time.Instant.now());
        rec.setReconciledBy("Current User (Finance Approver)");
        Reconciliation saved = reconciliationRepository.save(rec);

        if (saved.getBankTransaction() != null) {
            saved.getBankTransaction().setStatus("Reconciled");
        }

        return ResponseEntity.ok(ApiResponse.success(ReconciliationResponse.fromEntity(saved)));
    }

    @PostMapping("/{id}/reject")
    @Operation(summary = "Reject reconciliation match")
    public ResponseEntity<ApiResponse<ReconciliationResponse>> rejectReconciliation(
            @PathVariable UUID id,
            @RequestBody(required = false) RejectMatchRequest req) {
        String reason = req != null ? req.getReason() : "Rejected by finance reviewer";
        return ResponseEntity.ok(ApiResponse.success(matchingService.rejectMatch(id, reason)));
    }

    @PostMapping("/{id}/manual-match")
    @Operation(summary = "Manually link transaction to reconciliation")
    public ResponseEntity<ApiResponse<ReconciliationResponse>> manualMatch(
            @PathVariable UUID id,
            @RequestBody ManualMatchRequest req) {
        Reconciliation rec = reconciliationRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.forResource("Reconciliation", id));

        return ResponseEntity.ok(ApiResponse.success(
                matchingService.manualMatch(rec.getInvoice().getId(), req.getTransactionId(), req.getNotes(), req.getUser())));
    }

    @PostMapping("/auto-reconcile")
    @Operation(summary = "Execute deterministic auto-reconciliation across all transactions and invoices")
    public ResponseEntity<ApiResponse<List<ReconciliationResponse>>> autoReconcile() {
        return ResponseEntity.ok(ApiResponse.success(matchingService.autoReconcileAll()));
    }

    @Data
    public static class RejectMatchRequest {
        private String reason;
    }

    @Data
    public static class ManualMatchRequest {
        private UUID transactionId;
        private String notes;
        private String user;
    }
}
