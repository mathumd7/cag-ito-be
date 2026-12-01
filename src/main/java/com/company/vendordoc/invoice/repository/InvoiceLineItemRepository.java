package com.company.vendordoc.invoice.repository;

import com.company.vendordoc.invoice.entity.InvoiceLineItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface InvoiceLineItemRepository extends JpaRepository<InvoiceLineItem, UUID> {
    List<InvoiceLineItem> findByInvoiceIdOrderByLineNumberAsc(UUID invoiceId);
    void deleteByInvoiceId(UUID invoiceId);
}
