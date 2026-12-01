package com.company.vendordoc.reconciliation.repository;

import com.company.vendordoc.reconciliation.entity.Reconciliation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface ReconciliationRepository extends JpaRepository<Reconciliation, UUID>, JpaSpecificationExecutor<Reconciliation> {

    Optional<Reconciliation> findByInvoiceId(UUID invoiceId);

    Optional<Reconciliation> findByBankTransactionId(UUID transactionId);
}
