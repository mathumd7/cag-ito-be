package com.company.vendordoc.common.repository;

import com.company.vendordoc.common.domain.SystemMetadata;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface SystemMetadataRepository extends JpaRepository<SystemMetadata, UUID> {
    Optional<SystemMetadata> findByKeyName(String keyName);
}
