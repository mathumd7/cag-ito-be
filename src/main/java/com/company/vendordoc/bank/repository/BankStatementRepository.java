package com.company.vendordoc.bank.repository;

import com.company.vendordoc.bank.entity.BankStatement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface BankStatementRepository extends JpaRepository<BankStatement, UUID>, JpaSpecificationExecutor<BankStatement> {
    Optional<BankStatement> findByStatementName(String statementName);
}
