package com.company.vendordoc.invoice.repository;

import com.company.vendordoc.invoice.entity.ValidationResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface ValidationResultRepository extends JpaRepository<ValidationResult, UUID> {
    List<ValidationResult> findByInvoiceId(UUID invoiceId);
}
