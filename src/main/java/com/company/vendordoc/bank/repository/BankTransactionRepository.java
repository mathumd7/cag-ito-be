package com.company.vendordoc.bank.repository;

import com.company.vendordoc.bank.entity.BankTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface BankTransactionRepository extends JpaRepository<BankTransaction, UUID>, JpaSpecificationExecutor<BankTransaction> {

    List<BankTransaction> findByStatementIdOrderByTransactionDateDesc(UUID statementId);

    Optional<BankTransaction> findByMatchedInvoiceId(UUID invoiceId);

    @Query("SELECT bt FROM BankTransaction bt WHERE bt.matchedInvoice IS NULL")
    List<BankTransaction> findUnmatchedTransactions();

    Optional<BankTransaction> findByReference(String reference);

    Optional<BankTransaction> findByReferenceIgnoreCase(String reference);
}
