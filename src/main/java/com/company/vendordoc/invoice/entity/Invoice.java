package com.company.vendordoc.invoice.entity;

import com.company.vendordoc.common.domain.BaseEntity;
import com.company.vendordoc.document.entity.Document;
import com.company.vendordoc.vendor.entity.Vendor;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Invoice core domain entity.
 */
@Entity
@Table(name = "invoices")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Invoice extends BaseEntity {

    @Column(name = "invoice_number", nullable = false, length = 100)
    private String invoiceNumber;

    @Column(name = "invoice_date", nullable = false)
    private LocalDate invoiceDate;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "vendor_id", nullable = false)
    private Vendor vendor;

    @Column(name = "po_number", length = 100)
    private String poNumber;

    @Column(name = "do_number", length = 100)
    private String doNumber;

    @Column(name = "customer_name")
    private String customerName;

    @Column(name = "currency", length = 10)
    private String currency;

    @Column(name = "payment_terms", length = 100)
    private String paymentTerms;

    @Column(name = "subtotal", precision = 15, scale = 2)
    private BigDecimal subtotal;

    @Column(name = "discount", precision = 15, scale = 2)
    private BigDecimal discount;

    @Column(name = "freight", precision = 15, scale = 2)
    private BigDecimal freight;

    @Column(name = "gst", precision = 15, scale = 2)
    private BigDecimal gst;

    @Column(name = "total_amount", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(name = "extraction_confidence", nullable = false)
    @Builder.Default
    private Double extractionConfidence = 0.95;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_id")
    private Document originalDocument;

    @Column(name = "processing_status", nullable = false, length = 50)
    @Builder.Default
    private String processingStatus = "Pending Review";

    @Column(name = "approval_status", nullable = false, length = 50)
    @Builder.Default
    private String approvalStatus = "Pending";

    @Column(name = "rejection_reason", columnDefinition = "TEXT")
    private String rejectionReason;

    @Column(name = "source", nullable = false, length = 50)
    @Builder.Default
    private String source = "Manual Upload";

    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("lineNumber ASC")
    @Builder.Default
    private List<InvoiceLineItem> lineItems = new ArrayList<>();

    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    private List<ValidationResult> validationResults = new ArrayList<>();

    public void addLineItem(InvoiceLineItem item) {
        lineItems.add(item);
        item.setInvoice(this);
    }

    public void clearLineItems() {
        lineItems.clear();
    }

    public void addValidationResult(ValidationResult result) {
        validationResults.add(result);
        result.setInvoice(this);
    }

    /**
     * Recalculate invoice financial amounts (Subtotal, GST 9%, Total).
     */
    public void recalculateTotals() {
        BigDecimal computedSubtotal = lineItems.stream()
                .map(InvoiceLineItem::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        this.subtotal = computedSubtotal;
        BigDecimal taxableAmount = computedSubtotal.subtract(this.discount != null ? this.discount : BigDecimal.ZERO)
                .add(this.freight != null ? this.freight : BigDecimal.ZERO);

        this.gst = taxableAmount.multiply(new BigDecimal("0.09")).setScale(2, java.math.RoundingMode.HALF_UP);
        this.totalAmount = taxableAmount.add(this.gst).setScale(2, java.math.RoundingMode.HALF_UP);
    }
}
