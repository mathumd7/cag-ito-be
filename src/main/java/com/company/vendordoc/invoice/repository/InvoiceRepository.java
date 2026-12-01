package com.company.vendordoc.invoice.repository;

import com.company.vendordoc.invoice.entity.Invoice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface InvoiceRepository extends JpaRepository<Invoice, UUID>, JpaSpecificationExecutor<Invoice> {

    Optional<Invoice> findByInvoiceNumber(String invoiceNumber);

    Optional<Invoice> findByInvoiceNumberIgnoreCase(String invoiceNumber);

    Optional<Invoice> findByPoNumberIgnoreCase(String poNumber);

    @Query("SELECT COUNT(i) FROM Invoice i WHERE i.processingStatus = :status")
    long countByProcessingStatus(String status);
}
