package com.company.vendordoc.invoice.entity;

import com.company.vendordoc.common.domain.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

/**
 * Validation check outcome associated with an invoice.
 */
@Entity
@Table(name = "validation_results")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ValidationResult extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false)
    private Invoice invoice;

    @Column(name = "rule_code", nullable = false, length = 100)
    private String ruleCode;

    @Column(name = "field_name", length = 100)
    private String fieldName;

    @Column(name = "status", nullable = false, length = 50)
    @Builder.Default
    private String status = "PASSED";

    @Column(name = "severity", nullable = false, length = 50)
    @Builder.Default
    private String severity = "INFO";

    @Column(name = "message", nullable = false, columnDefinition = "TEXT")
    private String message;

    @Column(name = "details", columnDefinition = "TEXT")
    private String details;
}
