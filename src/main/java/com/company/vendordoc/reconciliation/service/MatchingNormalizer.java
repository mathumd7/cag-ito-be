package com.company.vendordoc.reconciliation.service;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Normalization utilities for deterministic invoice and bank statement matching.
 * Does NOT alter the original display values; outputs normalized tokens strictly for matching comparison.
 */
@Component
public class MatchingNormalizer {

    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^A-Z0-9]");
    private static final Pattern MULTI_SPACE = Pattern.compile("\\s+");
    private static final Pattern PUNCTUATION = Pattern.compile("[,.;:\"'()\\-_/\\[\\]]");
    private static final Pattern BASE_COMPANY_STRIP = Pattern.compile("\\b(PTE|LTD|CORP|INC|CO|HOLDINGS|LOGISTICS|SERVICES|ENGINEERING)\\b");

    private static final List<Map.Entry<Pattern, String>> SUFFIX_RULES = List.of(
            Map.entry(Pattern.compile("\\bPRIVATE\\s+LIMITED\\b"), "PTE LTD"),
            Map.entry(Pattern.compile("\\bPVT\\s+LTD\\b"), "PTE LTD"),
            Map.entry(Pattern.compile("\\bLIMITED\\b"), "LTD"),
            Map.entry(Pattern.compile("\\bCORPORATION\\b"), "CORP"),
            Map.entry(Pattern.compile("\\bINCORPORATED\\b"), "INC"),
            Map.entry(Pattern.compile("\\bCOMPANY\\b"), "CO"),
            Map.entry(Pattern.compile("\\bE\\s*\\(?S\\)?\\s*P\\s*L\\b"), "ENGINEERING PTE LTD"),
            Map.entry(Pattern.compile("\\bS\\s*P\\s*L\\b"), "PTE LTD"),
            Map.entry(Pattern.compile("\\bP\\s*L\\b"), "PTE LTD"),
            Map.entry(Pattern.compile("\\bENGI\\b"), "ENGINEERING"),
            Map.entry(Pattern.compile("\\bENG\\b"), "ENGINEERING"),
            Map.entry(Pattern.compile("\\bENGG\\b"), "ENGINEERING")
    );

    private static final Set<String> PLACEHOLDER_COUNTERPARTIES = Set.of(
            "COUNTERPARTY", "VENDOR", "SUPPLIER", "CUSTOMER", "CLIENT", "UNKNOWN", "N/A", "NA", "NULL", "BENEFICIARY"
    );

    private static final Set<String> INVALID_REFERENCES = Set.of(
            "COIMBATORE", "ACCOUNT", "COUNTERPARTY", "DEPOSIT", "WITHDRAWAL", "BALANCE", "TOTAL", "PAGE", "SINGAPORE"
    );

    /**
     * Normalizes invoice numbers and transaction reference tokens.
     * Returns empty string if the reference is empty or matches invalid reference keywords.
     */
    public String normalizeReference(String reference) {
        if (reference == null) {
            return "";
        }
        String clean = NON_ALPHANUMERIC.matcher(reference.toUpperCase(Locale.ENGLISH)).replaceAll("").trim();
        if (clean.length() < 3 || INVALID_REFERENCES.contains(clean)) {
            return "";
        }
        return clean;
    }

    /**
     * Normalizes vendor / customer / counterparty legal entity names.
     * Returns empty string if the name is a placeholder label.
     */
    public String normalizeCompanyName(String name) {
        if (name == null) {
            return "";
        }
        String clean = name.toUpperCase(Locale.ENGLISH).trim();
        if (PLACEHOLDER_COUNTERPARTIES.contains(clean)) {
            return "";
        }

        // Remove punctuation characters
        clean = PUNCTUATION.matcher(clean).replaceAll(" ");

        // Normalize company legal suffixes using precompiled patterns
        for (Map.Entry<Pattern, String> rule : SUFFIX_RULES) {
            clean = rule.getKey().matcher(clean).replaceAll(rule.getValue());
        }

        // Collapse multiple spaces
        clean = MULTI_SPACE.matcher(clean).replaceAll(" ").trim();
        return clean;
    }

    /**
     * Checks if two monetary amounts match within standard cent tolerance (0.01).
     * Must be positive non-zero amounts.
     */
    public boolean amountsMatch(BigDecimal a, BigDecimal b) {
        if (a == null || b == null) {
            return false;
        }
        if (a.compareTo(BigDecimal.ZERO) <= 0 || b.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        BigDecimal diff = a.setScale(2, RoundingMode.HALF_UP)
                .subtract(b.setScale(2, RoundingMode.HALF_UP))
                .abs();
        return diff.compareTo(new BigDecimal("0.01")) <= 0;
    }

    /**
     * Checks if target text contains the needle reference token in normalized form.
     */
    public boolean containsNormalized(String text, String needle) {
        if (text == null || needle == null || needle.isBlank()) {
            return false;
        }
        String normText = normalizeReference(text);
        String normNeedle = normalizeReference(needle);
        return !normNeedle.isEmpty() && normText.contains(normNeedle);
    }

    /**
     * Compares two company names using legal suffix normalization and fuzzy containment.
     */
    public boolean companyNamesMatch(String name1, String name2) {
        String n1 = normalizeCompanyName(name1);
        String n2 = normalizeCompanyName(name2);
        if (n1.isEmpty() || n2.isEmpty()) {
            return false;
        }
        if (n1.equals(n2)) {
            return true;
        }
        // Substring check for variations like "ABC LTD" vs "ABC"
        String base1 = BASE_COMPANY_STRIP.matcher(n1).replaceAll("").trim();
        String base2 = BASE_COMPANY_STRIP.matcher(n2).replaceAll("").trim();
        base1 = MULTI_SPACE.matcher(base1).replaceAll(" ").trim();
        base2 = MULTI_SPACE.matcher(base2).replaceAll(" ").trim();

        if (!base1.isEmpty() && !base2.isEmpty()) {
            if (base1.equals(base2) || base1.contains(base2) || base2.contains(base1)) {
                return true;
            }
            // Check significant word overlap (e.g. "SHANGHAI TUNNEL" in both)
            String[] words1 = MULTI_SPACE.split(base1);
            String[] words2 = MULTI_SPACE.split(base2);
            int commonWords = 0;
            for (String w1 : words1) {
                if (w1.length() >= 3) {
                    for (String w2 : words2) {
                        if (w1.equalsIgnoreCase(w2)) {
                            commonWords++;
                            break;
                        }
                    }
                }
            }
            if (commonWords >= 2) {
                return true;
            }
        }
        return false;
    }
}
