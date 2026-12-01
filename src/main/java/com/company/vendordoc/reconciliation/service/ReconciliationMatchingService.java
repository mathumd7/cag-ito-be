package com.company.vendordoc.reconciliation.service;

import com.company.vendordoc.bank.entity.BankTransaction;
import com.company.vendordoc.bank.repository.BankTransactionRepository;
import com.company.vendordoc.common.exception.ResourceNotFoundException;
import com.company.vendordoc.invoice.entity.Invoice;
import com.company.vendordoc.invoice.repository.InvoiceRepository;
import com.company.vendordoc.reconciliation.dto.ReconciliationResponse;
import com.company.vendordoc.reconciliation.entity.Reconciliation;
import com.company.vendordoc.reconciliation.repository.ReconciliationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReconciliationMatchingService {

    private final MatchingNormalizer normalizer;
    private final InvoiceRepository invoiceRepository;
    private final BankTransactionRepository bankTransactionRepository;
    private final ReconciliationRepository reconciliationRepository;

    /**
     * Executes deterministic matching for a specific bank transaction against available invoices.
     */
    @Transactional
    public Optional<Reconciliation> matchTransaction(BankTransaction tx) {
        if (tx == null) return Optional.empty();

        List<Invoice> allInvoices = invoiceRepository.findAll();
        List<CandidateEvaluation> candidates = new ArrayList<>();

        for (Invoice inv : allInvoices) {
            CandidateEvaluation eval = evaluateMatch(tx, inv);
            if (eval.score > 0) {
                candidates.add(eval);
            }
        }

        if (candidates.isEmpty()) {
            tx.setStatus("Unmatched");
            tx.setMatchedInvoice(null);
            bankTransactionRepository.save(tx);
            log.info("Transaction {} unmatched: no candidate invoice found", tx.getReference());
            return Optional.empty();
        }

        // Sort candidate matches by highest match score
        candidates.sort((a, b) -> Integer.compare(b.score, a.score));

        // Ambiguous match detection: multiple top candidates with identical score >= 80
        if (candidates.size() > 1 && candidates.get(0).score >= 80 && candidates.get(0).score == candidates.get(1).score) {
            CandidateEvaluation top = candidates.get(0);
            Reconciliation rec = saveOrUpdateReconciliation(top.invoice, tx, "MANUAL REVIEW", top.score,
                    top.refMatch, top.vendorMatch, top.amountMatch, top.currencyMatch, top.dateMatch,
                    "Ambiguous match: multiple invoices qualify with identical criteria");
            tx.setStatus("Exception");
            tx.setMatchedInvoice(top.invoice);
            bankTransactionRepository.save(tx);
            return Optional.of(rec);
        }

        CandidateEvaluation best = candidates.get(0);

        if (best.amountMatch.equals("Fail") && best.refMatch.equals("Pass")) {
            // Reference match but amount discrepancy
            Reconciliation rec = saveOrUpdateReconciliation(best.invoice, tx, "MISMATCH", 50,
                    best.refMatch, best.vendorMatch, "Fail", best.currencyMatch, best.dateMatch,
                    "Amount mismatch: Transaction amount " + tx.getAmount() + " does not match invoice total " + best.invoice.getTotalAmount());
            tx.setStatus("Exception");
            tx.setMatchedInvoice(best.invoice);
            bankTransactionRepository.save(tx);
            return Optional.of(rec);
        }

        if (best.score >= 80) {
            // Full or near-perfect match
            String matchStatus = best.score >= 95 ? "MATCHED" : "PARTIAL MATCH";
            String txStatus = best.score >= 95 ? "Reconciled" : "Partially Matched";

            Reconciliation rec = saveOrUpdateReconciliation(best.invoice, tx, matchStatus, best.score,
                    best.refMatch, best.vendorMatch, best.amountMatch, best.currencyMatch, best.dateMatch,
                    best.notes);

            tx.setStatus(txStatus);
            tx.setMatchedInvoice(best.invoice);
            bankTransactionRepository.save(tx);
            log.info("Transaction {} matched with Invoice {}: Status={}, Score={}",
                    tx.getReference(), best.invoice.getInvoiceNumber(), matchStatus, best.score);
            return Optional.of(rec);
        }

        // Fallback unmatched
        tx.setStatus("Unmatched");
        tx.setMatchedInvoice(null);
        bankTransactionRepository.save(tx);
        return Optional.empty();
    }

    /**
     * Executes matching for an invoice against bank transactions.
     */
    @Transactional
    public Optional<Reconciliation> matchInvoice(Invoice invoice) {
        if (invoice == null) return Optional.empty();

        List<BankTransaction> transactions = bankTransactionRepository.findAll();
        List<BankTransaction> candidates = new ArrayList<>();

        for (BankTransaction tx : transactions) {
            CandidateEvaluation eval = evaluateMatch(tx, invoice);
            if (eval.score > 0) {
                candidates.add(tx);
            }
        }

        if (candidates.isEmpty()) {
            return Optional.empty();
        }

        candidates.sort((a, b) -> {
            int scoreB = evaluateMatch(b, invoice).score;
            int scoreA = evaluateMatch(a, invoice).score;
            return Integer.compare(scoreB, scoreA);
        });

        BankTransaction topTx = candidates.get(0);
        CandidateEvaluation topEval = evaluateMatch(topTx, invoice);

        if (candidates.size() > 1 && topEval.score >= 80 && topEval.score == evaluateMatch(candidates.get(1), invoice).score) {
            Reconciliation rec = saveOrUpdateReconciliation(invoice, topTx, "MANUAL REVIEW", topEval.score,
                    topEval.refMatch, topEval.vendorMatch, topEval.amountMatch, topEval.currencyMatch, topEval.dateMatch,
                    "Ambiguous match: multiple bank transactions qualify with identical criteria");
            topTx.setStatus("Exception");
            topTx.setMatchedInvoice(invoice);
            bankTransactionRepository.save(topTx);
            return Optional.of(rec);
        }

        return matchTransaction(topTx);
    }

    /**
     * Batch auto-reconcile all transactions and invoices.
     */
    @Transactional
    public List<ReconciliationResponse> autoReconcileAll() {
        List<BankTransaction> transactions = bankTransactionRepository.findAll();
        List<ReconciliationResponse> results = new ArrayList<>();

        for (BankTransaction tx : transactions) {
            matchTransaction(tx).ifPresent(r -> results.add(ReconciliationResponse.fromEntity(r)));
        }
        return results;
    }

    /**
     * Manual match link by user override.
     */
    @Transactional
    public ReconciliationResponse manualMatch(UUID invoiceId, UUID transactionId, String notes, String user) {
        Invoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> ResourceNotFoundException.forInvoice(invoiceId));
        BankTransaction tx = bankTransactionRepository.findById(transactionId)
                .orElseThrow(() -> ResourceNotFoundException.forResource("BankTransaction", transactionId));

        Reconciliation rec = saveOrUpdateReconciliation(invoice, tx, "MATCHED", 100,
                "Pass", "Pass", "Pass", "Pass", "Pass",
                notes != null ? notes : "Manually matched and verified by finance reviewer");
        rec.setReconciledBy(user != null ? user : "Current User (Manual Override)");
        rec.setReconciledAt(Instant.now());

        tx.setStatus("Reconciled");
        tx.setMatchedInvoice(invoice);
        bankTransactionRepository.save(tx);
        reconciliationRepository.save(rec);

        return ReconciliationResponse.fromEntity(rec);
    }

    /**
     * Reject or flag match for dispute / exception investigation.
     */
    @Transactional
    public ReconciliationResponse rejectMatch(UUID reconciliationId, String reason) {
        Reconciliation rec = reconciliationRepository.findById(reconciliationId)
                .orElseThrow(() -> ResourceNotFoundException.forResource("Reconciliation", reconciliationId));

        rec.setMatchStatus("MISMATCH");
        rec.setNotes(reason != null ? reason : "Match rejected by finance reviewer");
        rec.setReconciledAt(Instant.now());

        BankTransaction tx = rec.getBankTransaction();
        if (tx != null) {
            tx.setStatus("Exception");
            bankTransactionRepository.save(tx);
        }

        reconciliationRepository.save(rec);
        return ReconciliationResponse.fromEntity(rec);
    }

    private CandidateEvaluation evaluateMatch(BankTransaction tx, Invoice inv) {
        CandidateEvaluation eval = new CandidateEvaluation();
        eval.invoice = inv;

        if (tx == null || inv == null) {
            eval.score = 0;
            return eval;
        }

        // 1. Reference Matching (Normalized invoice number, payment ref, po number)
        String normTxInvRef = normalizer.normalizeReference(tx.getInvoiceReference());
        String normTxRef = normalizer.normalizeReference(tx.getReference());
        String normInvNum = normalizer.normalizeReference(inv.getInvoiceNumber());
        String normPoNum = normalizer.normalizeReference(inv.getPoNumber());
        String normDoNum = normalizer.normalizeReference(inv.getDoNumber());

        boolean refExactMatch = false;
        boolean refPartialMatch = false;

        if (!normInvNum.isEmpty()) {
            if (!normTxInvRef.isEmpty() && normTxInvRef.equals(normInvNum)) {
                refExactMatch = true;
            } else if (!normTxRef.isEmpty() && (normTxRef.equals(normInvNum) || normTxRef.equals(normPoNum) || normTxRef.equals(normDoNum))) {
                refExactMatch = true;
            } else if (normalizer.containsNormalized(tx.getDescription(), inv.getInvoiceNumber()) ||
                       (!normPoNum.isEmpty() && normalizer.containsNormalized(tx.getDescription(), inv.getPoNumber()))) {
                refExactMatch = true;
            } else if (!normTxRef.isEmpty() && (normTxRef.contains(normInvNum) || normInvNum.contains(normTxRef))) {
                refPartialMatch = true;
            }
        }

        eval.refMatch = refExactMatch ? "Pass" : (refPartialMatch ? "Partial" : "Fail");

        // 2. Amount Matching (Compare transaction debit/credit/amount against invoice total)
        BigDecimal txAmount = tx.getDebit() != null && tx.getDebit().compareTo(BigDecimal.ZERO) > 0
                ? tx.getDebit()
                : (tx.getCredit() != null && tx.getCredit().compareTo(BigDecimal.ZERO) > 0 ? tx.getCredit() : tx.getAmount());

        boolean amountExact = normalizer.amountsMatch(txAmount, inv.getTotalAmount());
        eval.amountMatch = amountExact ? "Pass" : "Fail";

        // 3. Counterparty / Vendor / Customer Matching
        String vendorName = inv.getVendor() != null ? inv.getVendor().getName() : "";
        String customerName = inv.getCustomerName() != null ? inv.getCustomerName() : "";
        boolean vendorMatch = false;
        boolean vendorPartial = false;

        if (tx.getCounterparty() != null && !tx.getCounterparty().isBlank()) {
            if ((!vendorName.isBlank() && normalizer.companyNamesMatch(tx.getCounterparty(), vendorName)) ||
                (!customerName.isBlank() && normalizer.companyNamesMatch(tx.getCounterparty(), customerName))) {
                vendorMatch = true;
            }
        }
        if (!vendorMatch && tx.getDescription() != null && !tx.getDescription().isBlank()) {
            if ((!vendorName.isBlank() && normalizer.companyNamesMatch(tx.getDescription(), vendorName)) ||
                (!customerName.isBlank() && normalizer.companyNamesMatch(tx.getDescription(), customerName))) {
                vendorMatch = true;
            }
        }

        eval.vendorMatch = vendorMatch ? "Pass" : (vendorPartial ? "Partial" : "Fail");

        // 4. Currency Matching
        boolean currencyMatch = tx.getCurrency() != null && inv.getCurrency() != null
                && tx.getCurrency().trim().equalsIgnoreCase(inv.getCurrency().trim());
        eval.currencyMatch = currencyMatch ? "Pass" : "Fail";

        // 5. Date Proximity Matching (within 14 days = Pass, within 60 days = Partial)
        boolean dateExact = false;
        boolean datePartial = false;
        if (tx.getTransactionDate() != null && inv.getInvoiceDate() != null) {
            long days = Math.abs(ChronoUnit.DAYS.between(inv.getInvoiceDate(), tx.getTransactionDate()));
            if (days <= 14) {
                dateExact = true;
            } else if (days <= 60) {
                datePartial = true;
            }
        }
        eval.dateMatch = dateExact ? "Pass" : (datePartial ? "Partial" : "Fail");

        // Compute Score strictly based on evidence
        int score = 0;
        int refPts = refExactMatch ? 35 : (refPartialMatch ? 15 : 0);
        int amtPts = amountExact ? 35 : 0;
        int curPts = currencyMatch ? 10 : 0;
        int venPts = vendorMatch ? 20 : (vendorPartial ? 10 : 0);
        int datePts = dateExact ? 10 : (datePartial ? 5 : 0);

        if (amountExact && currencyMatch) {
            if (refExactMatch) {
                score = 100;
            } else if (vendorMatch && dateExact) {
                score = 95;
            } else if (vendorMatch && datePartial) {
                score = 90;
            } else if (vendorMatch) {
                score = 85;
            } else if (refPartialMatch) {
                score = 80;
            } else if (vendorMatch || vendorPartial) {
                score = amtPts + curPts + venPts + datePts;
            } else {
                // If neither reference nor vendor matches, coincidental amount only
                score = Math.min(amtPts, 25);
            }
        } else if (refExactMatch) {
            // Direct reference match with amount discrepancy (MISMATCH exception candidate)
            score = Math.min(50 + (vendorMatch ? 15 : 0) + (currencyMatch ? 10 : 0), 75);
        } else {
            score = Math.min(refPts + amtPts + curPts + venPts + datePts, 45);
        }

        if (!amountExact) {
            eval.notes = "Amount mismatch: Bank amount (" + (txAmount != null ? txAmount : "0.00") +
                    ") differs from invoice total (" + inv.getTotalAmount() + ")";
        } else if (refExactMatch) {
            eval.notes = "Exact reference (" + inv.getInvoiceNumber() + ") and exact amount (" + inv.getTotalAmount() + ") match";
            if (vendorMatch) {
                eval.notes += " with verified counterparty normalization";
            }
        } else if (vendorMatch && amountExact) {
            eval.notes = "Verified counterparty entity and exact settled amount with valid date tolerance";
        } else {
            eval.notes = "Partial candidate match based on available extraction attributes";
        }

        eval.score = score;
        return eval;
    }

    private Reconciliation saveOrUpdateReconciliation(
            Invoice invoice, BankTransaction tx, String matchStatus, int score,
            String refMatch, String vendorMatch, String amountMatch, String currencyMatch, String dateMatch,
            String notes) {

        Reconciliation rec = reconciliationRepository.findByInvoiceId(invoice.getId())
                .orElseGet(() -> reconciliationRepository.findByBankTransactionId(tx.getId())
                        .orElseGet(() -> Reconciliation.builder()
                                .invoice(invoice)
                                .bankTransaction(tx)
                                .build()));

        rec.setInvoice(invoice);
        rec.setBankTransaction(tx);
        rec.setMatchStatus(matchStatus);
        rec.setMatchScore(score);
        rec.setReferenceMatch(refMatch);
        rec.setVendorMatch(vendorMatch);
        rec.setAmountMatch(amountMatch);
        rec.setCurrencyMatch(currencyMatch);
        rec.setDateMatch(dateMatch);
        rec.setNotes(notes);
        if ("MATCHED".equals(matchStatus)) {
            rec.setReconciledAt(Instant.now());
            rec.setReconciledBy("Deterministic Matching Engine");
        }

        return reconciliationRepository.save(rec);
    }

    private static class CandidateEvaluation {
        Invoice invoice;
        int score = 0;
        String refMatch = "Fail";
        String vendorMatch = "Fail";
        String amountMatch = "Fail";
        String currencyMatch = "Pass";
        String dateMatch = "Partial";
        String notes = "";
    }
}
