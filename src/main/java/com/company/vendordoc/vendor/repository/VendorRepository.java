package com.company.vendordoc.vendor.repository;

import com.company.vendordoc.vendor.entity.Vendor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface VendorRepository extends JpaRepository<Vendor, UUID> {
    Optional<Vendor> findByRegistrationNumber(String registrationNumber);
    Optional<Vendor> findByNameIgnoreCase(String name);
}
