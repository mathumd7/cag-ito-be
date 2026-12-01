package com.company.vendordoc.reconciliation;

import com.company.vendordoc.reconciliation.service.MatchingNormalizer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Matching Normalizer Tests")
class MatchingNormalizerTest {

    private MatchingNormalizer normalizer;

    @BeforeEach
    void setUp() {
        normalizer = new MatchingNormalizer();
    }

    @Test
    @DisplayName("Should normalize invoice numbers and reference tokens")
    void testNormalizeReference() {
        assertEquals("INV1001", normalizer.normalizeReference("INV-1001"));
        assertEquals("INV1001", normalizer.normalizeReference("inv 1001"));
        assertEquals("TXN12345", normalizer.normalizeReference("TXN-12345"));
        assertEquals("TXN12345A", normalizer.normalizeReference(" TXN_12345 / A "));
        assertEquals("", normalizer.normalizeReference(null));
    }

    @Test
    @DisplayName("Should normalize company legal names (LTD vs Limited)")
    void testNormalizeCompanyName() {
        assertEquals("ABC LTD", normalizer.normalizeCompanyName("ABC Limited"));
        assertEquals("ABC LTD", normalizer.normalizeCompanyName("ABC LTD."));
        assertEquals("ABC LTD", normalizer.normalizeCompanyName("ABC Ltd"));
        assertEquals("NATSTEEL HOLDINGS PTE LTD", normalizer.normalizeCompanyName("NatSteel Holdings Private Limited"));
        assertEquals("NATSTEEL HOLDINGS PTE LTD", normalizer.normalizeCompanyName("NatSteel Holdings Pte. Ltd."));
    }

    @Test
    @DisplayName("Should match company names across legal suffix variations")
    void testCompanyNamesMatch() {
        assertTrue(normalizer.companyNamesMatch("ABC LTD", "ABC Limited"));
        assertTrue(normalizer.companyNamesMatch("ABC LTD.", "ABC Limited"));
        assertTrue(normalizer.companyNamesMatch("NatSteel Holdings Pte Ltd", "NatSteel Holdings Private Limited"));
        assertFalse(normalizer.companyNamesMatch("ABC LTD", "XYZ Corporation"));
    }

    @Test
    @DisplayName("Should match monetary amounts with standard cent tolerance")
    void testAmountsMatch() {
        assertTrue(normalizer.amountsMatch(new BigDecimal("50000"), new BigDecimal("50000.00")));
        assertTrue(normalizer.amountsMatch(new BigDecimal("50000.004"), new BigDecimal("50000.00")));
        assertFalse(normalizer.amountsMatch(new BigDecimal("50000.00"), new BigDecimal("49999.00")));
        assertFalse(normalizer.amountsMatch(null, new BigDecimal("50000.00")));
    }

    @Test
    @DisplayName("Should detect normalized containment")
    void testContainsNormalized() {
        assertTrue(normalizer.containsNormalized("PAYMENT FOR INV-1001 VIA FAST", "INV1001"));
        assertTrue(normalizer.containsNormalized("GIRO SETTLEMENT PO-2026-9001", "PO20269001"));
        assertFalse(normalizer.containsNormalized("PAYMENT FOR INV-9999", "INV1001"));
    }
}
