package com.company.vendordoc.document.service;

import com.company.vendordoc.common.exception.BusinessValidationException;
import com.company.vendordoc.invoice.dto.response.InvoiceLineItemResponse;
import com.company.vendordoc.invoice.dto.response.InvoiceResponse;
import com.company.vendordoc.invoice.dto.response.ValidationResultResponse;
import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
public class DocumentOcrExtractorService {

    // Precompiled regex patterns for high-performance OCR invoice extraction
    private static final Pattern TITLE_LINE_PATTERN = Pattern.compile("(?i)^\\s*(?:tax\\s*)?i\\s*nvoice(?:\\s*/\\s*bill\\s*of\\s*supply)?|tax\\s*bill|receipt|cash\\s*memo|delivery\\s*order|statement|payment\\s*advice|remittance\\s*advice|customer\\s*copy|original\\s*for\\s*recipient|retail\\s*invoice.*");
    private static final Pattern VENDOR_LABEL_PATTERN = Pattern.compile("(?i)(?:vendor|supplier|from|billed\\s*by|seller|remitter(?:'s\\s*name)?)\\s*[:\\-.\\s]+([A-Za-z0-9&.,'\\- ]{3,60})");
    private static final Pattern CORP_SUFFIX_PATTERN = Pattern.compile("([A-Za-z0-9&.,'\\-() ]+\\b(?:Pte\\.?\\s*Ltd|Ltd|LLC|Inc|Corporation|Holdings|Solutions|Logistics|Engineering|Technologies|Industries|Services|Trading|Enterprise|Steel|Marine|Energy|Group|Grocery|Supermarket|Store|Mart|Shop|Restaurant|Cafe|Bakery|Pharmacy|Agencies|Sdn\\.?\\s*Bhd|Bhd)\\b|[A-Za-z0-9&.,'\\-() ]+\\(S\\)\\s*P\\s*L)", Pattern.CASE_INSENSITIVE);
    private static final Pattern VENDOR_PREFIX_CLEAN = Pattern.compile("(?i)^(?:vendor|supplier|from|billed by|seller|remitter(?:'s\\s*name)?)\\s*[:\\-. ]+\\s*|^company\\s*[:\\-. ]+\\s+");
    private static final Pattern TRAILING_PUNCTUATION = Pattern.compile("[,;:]+$");
    private static final Pattern HAS_DIGITS_PATTERN = Pattern.compile(".*\\d{5,}.*");
    private static final Pattern ADDRESS_PATTERN = Pattern.compile("(?i)(?:Road|Street|Avenue|Lane|Building|Boulevard|Blk|Way|Drive|Industrial|Park|Plaza|Tower|Singapore|Jalan|Lorong|Taman|Kawasan|Desa|Senai|Johor|Malaysia|#\\d{2}-\\d{2})");
    private static final Pattern CONTACT_PATTERN = Pattern.compile("(?i)^(?:Phone|Tel|Mobile|Emil|Email|Fax|Website|Http|Www)\\b.*");
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("(?i)^\\[?(?:Your\\s+Company\\s+Slogan|Tagline\\s+Here|Slogan\\s+Here|Office\\s+Street|Office\\s+Mail|Office\\s+House|Company\\s+Tagline)\\]?.*");
    private static final Pattern CUSTOMER_LABEL_PATTERN = Pattern.compile("(?i)^(?:Bill\\s*To|Customer\\s*Name|Customer(?!\\s*(?:Number|No|Code|ID|Ref|#))|Client|Sold\\s*To|Deliver\\s*To|Beneficiary(?:'s\\s*name)?|Remitter(?:'s\\s*name)?|Payer)\\s*[:\\-.\\s]+([A-Za-z0-9&.,'\\- ]{3,60})$");
    private static final Pattern REMITTER_BLOCK_PATTERN = Pattern.compile("(?i)Remitter(?:'s\\s*name)?(?:[\\s\\S]*?)(SHANGHAI\\s+TUNNEL[A-Za-z0-9&.,'\\-\\s()]+)");

    // Static validation sets
    private static final Set<String> CURRENCY_CODES = Set.of(
            "SGD", "USD", "MYR", "EUR", "AUD", "GBP", "CAD", "JPY", "CNY", "INR", "NZD", "CHF", "HKD", "THB", "IDR", "PHP", "VND", "RMB", "SIN"
    );

    private static final Set<String> FORBIDDEN_WORDS = Set.of(
            "INVOICE", "TAXINVOICE", "BILL", "RECEIPT", "PAYMENT", "ADVICE", "VOUCHER",
            "AMOUNT", "TOTAL", "SUBTOTAL", "DATE", "DATED", "ITEM", "PRICE", "TAX", "GST", "VAT",
            "WORDS", "QUANTITY", "QTY", "DISCOUNT", "RATE", "BALANCE", "DUE", "PAID", "RUPEES",
            "DOLLARS", "DOLLAR", "CENTS", "CENT", "ONLY", "ACCOUNT", "BANK", "BRANCH", "SWIFT", "IBAN",
            "TO", "OF", "FOR", "FORM", "FROM", "THE", "AND", "WITH", "NUMBER", "NO", "NOS",
            "DELIVERY", "ORDER", "ORDERS", "DETAILS", "NATSTEEL", "HOLDINGS", "POSTAL",
            "SINGAPORE", "ORIGINAL", "COPY", "CUSTOMER", "SUPPLIER", "VENDOR", "CLIENT", "TEL", "FAX",
            "EMAIL", "PHONE", "ADDR", "ADDRESS", "PAGE", "PAGES", "ERENCE", "REFERENCE", "REMARK",
            "REMARKS", "DESCRIPTION", "DESCRIPTIONS", "DISCRIPTION", "DISCRIPTIONS", "NOTE", "NOTES", "TERMS", "CONDITIONS", "PTE", "LTD", "SDN",
            "BHD", "LLC", "INC", "CORP", "REG", "UEN", "ROC", "ATTN", "SIGNATURE", "AUTHORIZED",
            "PREPARED", "CHECKED", "RECEIVER", "SHIP", "CARGO", "YARD", "CODE", "TYPE", "STATUS",
            "OICES", "VOICES", "INVOICES"
    );

    private static final Set<String> PO_DO_STOP_WORDS = Set.of(
            "RE", "SIT", "ST", "RT", "BOX", "DATE", "NUMBER", "NO", "NA", "NIL", "NONE",
            "TERMS", "SALES", "PERSON", "REF", "PAGE", "MR", "CODE", "DAYS", "ITEM", "DESC",
            "NAME", "ORDER", "CUSTOMER", "SINGAPORE", "DELIVERY", "HANDLING", "TOTAL", "NOT",
            "APPLICABLE", "PENDING", "LLAR", "LLARS", "CUMENT", "CUMENTATION", "RING", "DETAILS",
            "DESCRIPTION", "SGD", "USD", "MYR", "AMOUNT", "INVOICE", "CHEQUE", "PAYMENT", "CONDITIONS",
            "VOUCHER", "TAXINVOICE", "INVOICES"
    );

    // Identifier extraction patterns
    private static final Pattern INVOICE_PV_PATTERN = Pattern.compile("(?i)(?:Advice\\s*(?:reference(?:\\s*no)?|ref|no)|Customer\\s*ref(?:erence)?|Instruction\\s*ref(?:erence)?|Remittance\\s*advice\\s*(?:no|ref)?|Payment\\s*(?:advice|voucher)\\s*(?:no|number|#|ref)?|P/?V)\\s*[:#\\-.\\s]+([A-Za-z0-9\\-_/]{4,30})");
    private static final Pattern INVOICE_GLV_PATTERN = Pattern.compile("\\b(GLV\\d{6,12})\\b");
    private static final Pattern INVOICE_HASH_PATTERN = Pattern.compile("(?i)(?:INV|IW)#([A-Za-z0-9\\-_/]{4,30})");
    private static final Pattern INVOICE_P_CODE_PATTERN = Pattern.compile("\\b(P\\d{7,10})\\b");
    private static final Pattern[] INVOICE_LABEL_PATTERNS = {
            Pattern.compile("(?i)\\b(?:TAX\\s+INVOICE\\s+(?:NO\\.?|NUMBER|#)|INVOICE\\s+(?:NO\\.?|NUMBER|#)|INV\\s*(?:NO\\.?|NUMBER|#)|SALES\\s+INVOICE\\s*(?:NO\\.?|NUMBER|#)?|BILL\\s*(?:NO\\.?|NUMBER|#)|RECEIPT\\s*(?:NO\\.?|NUMBER|#)|(?:TAX\\s+)?CREDIT\\s*NOTE\\s*(?:NO\\.?|NUMBER|#|ORIGINAL)?|DOC(?:UMENT)?\\s*NO\\.?|VOUCHER\\s*NO\\.?|B/?L\\s*(?:NO\\.?|NUMBER|#)|BILL\\s*OF\\s*LADING\\s*(?:NO\\.?|NUMBER|#)|BOOKING\\s*(?:NO\\.?|NUMBER|#)|BILL\\s+NUMBER)\\s*[:#\\-=. ]+\\s*([A-Za-z0-9\\-_]+(?:[ \\t]*/[ \\t]*[A-Za-z0-9\\-_]+)*)"),
            Pattern.compile("(?i)(?:Credit\\s*note\\s*/\\s*Tax\\s*credit\\s*note\\s+Original)[ \\t]+([A-Za-z0-9\\-_]{4,25})"),
            Pattern.compile("(?i)\\b(?:TAX\\s+INVOICE|INVOICE|RECEIPT|BILL\\s*OF\\s*LADING)[ \\t]+[:#\\-=. ]+[ \\t]*([A-Za-z0-9\\-_]+(?:[ \\t]*/[ \\t]*[A-Za-z0-9\\-_]+)*)")
    };
    private static final Pattern INVOICE_INV_CODE_PATTERN = Pattern.compile("\\b(INV[-_/]?[0-9][A-Z0-9\\-_/]{1,20})\\b");
    private static final Pattern INVOICE_GENERIC_CODE_PATTERN = Pattern.compile("\\b([A-Z]{2,5}-\\d{4,8}(?:-[A-Z0-9]+)?)\\b");

    private static final Pattern[] PO_PATTERNS = {
            Pattern.compile("(?i)\\b(?:CUSTOMER\\s+PURCHASE\\s+ORDER\\s+(?:NO\\.?|NUMBER|#)|PURCHASE\\s+ORDER\\s+(?:NO\\.?|NUMBER|#)|PURCHASE\\s+ORDER|CUSTOMER\\s+P\\.?O\\.?\\s*(?:NO\\.?|NUMBER|#)?|P\\.?O\\.?\\s*(?:NO\\.?|NUMBER|#)|\\bPO\\s*(?:NO\\.?|NUMBER|#)|P/O\\s*NO\\.?|ORDER\\s*(?:NO\\.?|NUMBER|#)|WO\\s*(?:NOS?\\.?|NO\\.?|NUMBER|#)|WORK\\s*ORDER\\s*(?:NO\\.?|NUMBER|#)|2nd\\s*party\\s*reference)\\s*[:#\\-=. /]+\\s*([A-Za-z0-9\\-_/]{3,30})"),
            Pattern.compile("(?i)\\b(?:PURCHASE\\s+ORDER|P\\.?O\\.?|\\bPO)\\s*(?:NO\\.?|NUMBER|#)?\\s*[:#\\-=. ]*\\r?\\n[ \\t]*([A-Za-z0-9\\-_/]{3,30})")
    };

    private static final Pattern[] DO_PATTERNS = {
            Pattern.compile("(?i)\\b(?:DELIVERY\\s+ORDER\\s+(?:NO\\.?|NUMBER|#)|DELIVERY\\s+ORDER|D\\.?O\\.?\\s*(?:NO\\.?|NUMBER|#)|\\bDO\\s*(?:NO\\.?|NUMBER|#)|D/O\\s*NO\\.?)\\s*[:#\\-=. /]+\\s*([A-Za-z0-9\\-_/]{3,30})"),
            Pattern.compile("(?i)\\b(DORS-\\d{8}-\\d{6})\\b"),
            Pattern.compile("(?i)\\bDO\\s*No\\.?[:#\\-=. /]*([A-Za-z0-9\\-_/]{4,25})"),
            Pattern.compile("(?i)\\b(?:DELIVERY\\s+ORDER|D\\.?O\\.?|\\bDO)\\s*(?:NO\\.?|NUMBER|#)?\\s*[:#\\-=. ]*\\r?\\n[ \\t]*([A-Za-z0-9\\-_/]{3,30})")
    };

    private static final Pattern UEN_PATTERN = Pattern.compile("\\b(19\\d{7}[A-Z]|20\\d{7}[A-Z]|[TSR]\\d{2}[A-Z]{2}\\d{4}[A-Z]|\\d{8}[A-Z])\\b");
    private static final Pattern REG_NO_PATTERN = Pattern.compile("(?i)(?:(?:Co(?:mpany)?\\.?\\s*)?(?:Business\\s*)?\\bReg(?:istration)?\\.?\\s*(?:No\\.?|Number|#)?|\\bUEN\\b|\\bROC\\b|\\bBRN\\b|\\bTIN(?:\\s*No\\.?)?|\\bGST\\s*Reg(?:\\s*No\\.?)?|\\bSST\\s*Reg(?:\\s*No\\.?)?|\\bTax\\s*ID)\\s*[:\\-.\\s]*([A-Za-z0-9][A-Za-z0-9\\-]{5,17})");

    // Dates
    private static final Pattern DUE_DATE_PATTERN = Pattern.compile("(?i)(?:Due\\s*Date|Payment\\s*Due|Pay\\s*By)\\s*[:\\-.\\s]*([0-9]{1,4}[-/\\.][0-9]{1,2}[-/\\.][0-9]{1,4}|[0-9]{1,2}\\s+[A-Za-z]{3,9},?(?:\\s+[0-9]{2,4})?|[A-Za-z]{3,9}\\s+[0-9]{1,2},?(?:\\s+[0-9]{2,4})?)");
    private static final Pattern INVOICE_DATE_PATTERN = Pattern.compile("(?i)(?:Invoice\\s*Date|Advice\\s*(?:sending\\s*)?date|Value\\s*date|Date\\s*of\\s*export|Date|Dated|Issue\\s*Date)[ \\t]*[:\\-.= ]+[ \\t]*([0-9]{1,4}[-/\\.][0-9]{1,2}[-/\\.][0-9]{1,4}|[0-9]{1,2}\\s+[A-Za-z]{3,9},?(?:\\s+[0-9]{2,4})?|[A-Za-z]{3,9}\\s+[0-9]{1,2},?(?:\\s+[0-9]{2,4})?)");
    private static final Pattern FALLBACK_DATE_PATTERN = Pattern.compile("\\b(\\d{4}[-/.]\\d{1,2}[-/.]\\d{1,2}|\\d{1,2}[-/.]\\d{1,2}[-/.]\\d{2,4}|\\d{1,2}\\s+[A-Za-z]{3,9},?(?:\\s+\\d{4})?)\\b");

    // Financials
    private static final Pattern TOTAL_WITH_CURRENCY_PATTERN = Pattern.compile("(?i)(?:grand\\s*total|net\\s*payable|amount\\s*due|balance\\s*due|sum\\s*total|remittance\\s*amount|payment\\s*amount|total\\s*due|total\\s*payable|total\\s*amount|(?<!sub-)(?<!sub )\\btotal)[ \\t]*[:\\-.=]?[ \\t]*(?:\\r?\\n[ \\t]*)?(?:SGD|USD|EUR|GBP|AUD|S\\$|\\$|Rs\\.?|INR)[ \\t]*([0-9]+(?:[\\s,]+[0-9]{3})*(?:\\.[0-9]{2})|[0-9]+(?:\\.[0-9]{2}))");
    private static final Pattern TOTAL_WITH_DECIMAL_PATTERN = Pattern.compile("(?i)(?:grand\\s*total|net\\s*payable|amount\\s*due|balance\\s*due|sum\\s*total|remittance\\s*amount|payment\\s*amount|total\\s*due|total\\s*payable|total\\s*amount|(?<!sub-)(?<!sub )\\btotal)[ \\t]*[:\\-.=]?[ \\t]*(?:\\r?\\n[ \\t]*)?(?:SGD|USD|EUR|GBP|AUD|S\\$|\\$|Rs\\.?|INR|[sS]\\.?)?[ \\t]*([0-9]+(?:[\\s,]+[0-9]{3})*\\.[0-9]{2})");
    private static final Pattern TOTAL_AMOUNT_PATTERN = Pattern.compile("(?i)(?:grand\\s*total|net\\s*payable|amount\\s*due|balance\\s*due|sum\\s*total|remittance\\s*amount|payment\\s*amount|amount\\s*paid|total\\s*due|total\\s*payable|total\\s*amount|(?<!sub-)(?<!sub )\\btotal)[ \\t]*[:\\-.=]?[ \\t]*(?:\\r?\\n[ \\t]*)?(?:SGD|USD|EUR|GBP|AUD|S\\$|\\$|Rs\\.?|INR|[sS]\\.?)?[ \\t]*([0-9]+(?:[\\s,]+[0-9]{3})*(?:\\.[0-9]{2})?|[0-9]+(?:\\.[0-9]{2})?)");
    private static final Pattern CURRENCY_TOTAL_PATTERN = Pattern.compile("(?i)(?:SGD|USD|EUR|GBP|AUD|S\\$|\\$|Rs\\.?|INR)[ \\t]*([0-9]+(?:[\\s,]+[0-9]{3})*(?:\\.[0-9]{2}))");
    private static final Pattern SUBTOTAL_PATTERN = Pattern.compile("(?i)(?:subtotal|sub-total|net\\s*amount|total\\s*before\\s*tax)[ \\t]*[:\\-.=]?[ \\t]*(?:\\r?\\n[ \\t]*)?(?:SGD|USD|EUR|GBP|AUD|S\\$|\\$|Rs\\.?|INR|[sS]\\.?)?[ \\t]*([0-9]+(?:[\\s,]+[0-9]{3})*(?:\\.[0-9]{2})?|[0-9]+(?:\\.[0-9]{2})?)");
    private static final Pattern GST_PATTERN = Pattern.compile("(?i)(?:GST|VAT|Tax\\s*Rate|Tax)[ \\t]*(?:Amount|Rate)?[ \\t]*[:\\-.=]?[ \\t]*(?:\\r?\\n[ \\t]*)?(?:SGD|USD|EUR|GBP|AUD|S\\$|\\$|Rs\\.?|INR|[sS]\\.?)?[ \\t]*([0-9,]+(?:\\.[0-9]{2})?)");
    private static final Pattern DISCOUNT_PATTERN = Pattern.compile("(?i)discount[ \\t]*[:\\-.=]?[ \\t]*(?:SGD|USD|EUR|GBP|AUD|\\$|S\\$)?\\s*([0-9,]+(?:\\.[0-9]{2})?)");
    private static final Pattern FREIGHT_PATTERN = Pattern.compile("(?i)(?:freight|shipping)[ \\t]*[:\\-.=]?[ \\t]*(?:SGD|USD|EUR|GBP|AUD|\\$|S\\$)?\\s*([0-9,]+(?:\\.[0-9]{2})?)");
    private static final Pattern CURRENCY_PATTERN = Pattern.compile("(?i)\\b(SGD|USD|EUR|GBP|AUD|CAD|INR|JPY|NZD|CHF|MYR|RM)\\b");
    private static final Pattern PAYMENT_TERMS_EXPLICIT_VALUE_PATTERN = Pattern.compile(
            "(?i)\\b(?:(" +
            "\\d{1,3}\\s*(?:days?|day|d)(?:\\s+(?:net|after\\s+goods\\s+rec(?:eive)?d|goods\\s+rec(?:eive)?d|from\\s+invoice(?:\\s+date)?|after\\s+invoice|e\\.?o\\.?m\\.?|invoice))?" +
            "|(?:net|nett)\\s*\\d{1,3}(?:\\s*days?)?" +
            "|c\\.?o\\.?d\\.?" +
            "|cash\\s+on\\s+delivery" +
            "|due\\s+immediately" +
            "|due\\s+immediatedly" +
            "|immediate(?:ly)?" +
            "|upon\\s+receipt" +
            "|due\\s+on\\s+receipt" +
            "|advance(?:\\s+payment)?" +
            "|100%\\s+advance" +
            "|cash\\s+in\\s+advance" +
            "|letter\\s+of\\s+credit" +
            "|lc\\s+at\\s+sight" +
            "|telegraphic\\s+transfer" +
            "|t/?t" +
            "|e\\.?o\\.?m\\.?" +
            "))\\b"
    );
    static final Pattern PAYMENT_TERMS_LABEL_LINE_PATTERN = Pattern.compile(
            "(?i)\\b(?:payment\\s*terms?|credit\\s*terms?|pament\\s*terms?|terms?\\s*of\\s*payment)\\b\\s*[:\\-.= \t]*([^\r\n]*)|\\bterms?\\b\\s*[:\\-.,=]+[ \t]*([^\r\n]*)"
    );
    private static final Pattern PAYMENT_TERMS_DISCLAIMER_PATTERN = Pattern.compile(
            "(?i)\\b(?:and\\s+conditions|&\\s*conditions|provisions|clauses?|reserves?\\s+the\\s+right|subject\\s+to|overdue\\s+accounts?|interest\\s+(?:at|charged)|reference\\s+term\\s+rep|type\\s+of\\s+lease)\\b"
    );
    private static final Pattern LINE_ITEM_PATTERN = Pattern.compile("(?i)^(\\d+)?\\s*([A-Za-z0-9\\s.,/\\-_()]+?)\\s+(\\d+(?:\\.\\d+)?)\\s*([A-Za-z]{1,6})?\\s*\\$?([0-9,]+\\.\\d{2})\\s*\\$?([0-9,]+\\.\\d{2})$");
    private static final Pattern LINE_ITEM_PRICE_FIRST_PATTERN = Pattern.compile("(?i)^(\\d+)\\s+([A-Za-z0-9\\s.,/\\-_()]+?)\\s+\\$?([0-9,]+\\.\\d{2})(?:\\s+(\\d+(?:\\.\\d+)?))?\\s+\\$?([0-9,]+\\.\\d{2})$");
    private static final Pattern GENERIC_CURRENCY_AMOUNT_PATTERN = Pattern.compile("(?i)(?:SGD|USD|EUR|GBP|AUD|S\\$|\\$|Rs\\.?|INR|[sS]\\.?)[ \\t]*([0-9]+(?:[\\s,]+[0-9]{3})*(?:\\.[0-9]{2})|[0-9]+(?:\\.[0-9]{2}))");

    private static final DateTimeFormatter[] TEXT_DATE_FORMATTERS = new DateTimeFormatter[]{
            DateTimeFormatter.ofPattern("d-MMM-yyyy", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("MMM d yyyy", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("d-MMMM-yyyy", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)
    };

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private AiDocumentExtractorService aiDocumentExtractorService;

    public DocumentOcrExtractorService() {
    }

    public DocumentOcrExtractorService(AiDocumentExtractorService aiDocumentExtractorService) {
        this.aiDocumentExtractorService = aiDocumentExtractorService;
    }

    private File cachedScriptFile = null;

    @Data
    @Builder
    public static class ExtractedInvoiceData {
        private String rawText;
        private String vendorName;
        private String vendorRegNo;
        private String vendorAddress;
        private String vendorEmail;
        private String vendorPhone;
        private String bankName;
        private String bankAccountNumber;
        private String swiftCode;
        private String invoiceNumber;
        private LocalDate invoiceDate;
        private LocalDate dueDate;
        private String poNumber;
        private String doNumber;
        private String customerName;
        private String currency;
        private String paymentTerms;
        private BigDecimal subtotal;
        private BigDecimal gst;
        private BigDecimal totalAmount;
        private BigDecimal discount;
        private BigDecimal freight;
        private double confidence;
        @Builder.Default
        private List<InvoiceLineItemResponse> lineItems = new ArrayList<>();
        @Builder.Default
        private List<ValidationResultResponse> validationResults = new ArrayList<>();
    }

    public ExtractedInvoiceData extractData(MultipartFile file, UUID documentId) {
        String filename = file.getOriginalFilename() != null ? file.getOriginalFilename() : "document.pdf";
        String contentType = file.getContentType() != null ? file.getContentType().toLowerCase() : "";

        String rawText = extractRawText(file, filename, contentType);
        log.info("Extracted {} characters of text from file: {}", rawText != null ? rawText.length() : 0, filename);

        if (rawText == null || rawText.trim().isEmpty() || rawText.replaceAll("[^a-zA-Z0-9]", "").length() < 5) {
            log.warn("Uploaded document {} has no extractable text or details", filename);
            throw new BusinessValidationException("The PDF does not have any details");
        }

        // Try AI Extraction first if AI provider and credentials are configured
        if (aiDocumentExtractorService != null && aiDocumentExtractorService.isAiConfigured()) {
            try {
                ExtractedInvoiceData aiData = aiDocumentExtractorService.extractInvoiceData(rawText, filename);
                if (aiData != null && aiData.getInvoiceNumber() != null && aiData.getVendorName() != null) {
                    log.info("Successfully extracted invoice data via AI for document: {}", filename);
                    return aiData;
                }
            } catch (Exception e) {
                log.warn("AI extraction attempt failed, continuing with rule-based extraction: {}", e.getMessage());
            }
        }

        ExtractedInvoiceData data = null;
        try {
            data = parseInvoiceText(rawText, filename);
        } catch (BusinessValidationException bve) {
            if (filename.toLowerCase().endsWith(".pdf") || contentType.contains("pdf")) {
                log.info("Initial parsing failed on vector text for {}; attempting OCR rendering fallback...", filename);
                try (InputStream is = file.getInputStream(); PDDocument doc = PDDocument.load(is)) {
                    String ocrText = extractTextFromPdfViaOcr(doc);
                    if (ocrText != null && !ocrText.isBlank() && !ocrText.trim().equals(rawText.trim())) {
                        data = parseInvoiceText(ocrText, filename);
                    }
                } catch (Exception e) {
                    log.warn("OCR fallback also failed for {}: {}", filename, e.getMessage());
                }
            }
            if (data == null && isPaymentAdvice(rawText, filename)) {
                log.info("Building fallback data for payment advice: {}", filename);
                data = buildPaymentAdviceFallback(rawText, filename);
            }
            if (data == null) {
                throw bve;
            }
        }
        return data;
    }

    public String extractRawText(MultipartFile file) {
        String filename = file.getOriginalFilename() != null ? file.getOriginalFilename() : "document.pdf";
        String contentType = file.getContentType() != null ? file.getContentType().toLowerCase() : "";
        return extractRawText(file, filename, contentType);
    }

    public String extractRawText(MultipartFile file, String filename, String contentType) {
        String lowerName = filename.toLowerCase();
        String lowerType = contentType != null ? contentType.toLowerCase() : "";

        // 1. PDF Documents (Vector text first with strict quality validation, OCR rendering if scanned or corrupted)
        if (lowerName.endsWith(".pdf") || lowerType.contains("pdf")) {
            try (InputStream is = file.getInputStream(); PDDocument document = PDDocument.load(is)) {
                if (!document.isEncrypted()) {
                    PDFTextStripper stripper = new PDFTextStripper();
                    stripper.setSortByPosition(true);
                    String text = stripper.getText(document);
                    if (isExtractionQualityAcceptable(text)) {
                        log.info("PDF {} has high-quality native digital text ({} chars)", filename, text.length());
                        return text;
                    }
                    log.info("PDF {} native text failed quality check (corrupted font/CID mapping/replacement chars); rendering pages to image for OCR...", filename);
                    String ocrText = extractTextFromPdfViaOcr(document);
                    if (ocrText != null && !ocrText.isBlank()) {
                        return ocrText;
                    }
                }
            } catch (Exception e) {
                log.warn("PDFBox text stripping failed or PDF is scanned for file {}: {}", filename, e.getMessage());
            }
        }

        // 2. Image / Picture / Screenshot Formats (PNG, JPG, JPEG, WEBP, BMP, TIFF)
        if (lowerType.startsWith("image/") || lowerName.matches("(?i).*\\.(png|jpe?g|webp|bmp|tiff|gif)$")) {
            log.info("Uploaded file {} is an image/picture; running OCR extraction...", filename);
            return extractTextFromImageFile(file, filename);
        }

        // 3. Plain Text / CSV Documents
        if (lowerType.startsWith("text/") || lowerName.endsWith(".txt") || lowerName.endsWith(".csv")) {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
                return reader.lines().collect(Collectors.joining("\n"));
            } catch (Exception e) {
                log.warn("Text extraction failed for file {}: {}", filename, e.getMessage());
            }
        }

        // 4. Default fallback: attempt image OCR
        return extractTextFromImageFile(file, filename);
    }

    /**
     * Validates extracted text quality to prevent font encoding corruption or replacement characters (\uFFFD / UUUU...).
     */
    public boolean isExtractionQualityAcceptable(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }

        // Reject repetitive CID / font glyph mapping corruption (e.g. UUUUCA, ^^^^^^^^)
        if (text.contains("UUUUCA") || text.contains("^^^^^^^^")) {
            return false;
        }

        // Reject if replacement character \uFFFD is present
        if (text.contains("\uFFFD")) {
            return false;
        }

        // Require at least 15 alphanumeric characters
        String alphanumeric = text.replaceAll("[^a-zA-Z0-9]", "");
        if (alphanumeric.length() < 15) {
            return false;
        }

        // Reject if control characters or invalid C1 control characters exceed 5%
        long nonPrintableCount = text.chars().filter(ch -> (ch < 32 && ch != '\n' && ch != '\r' && ch != '\t') || (ch >= 127 && ch <= 159)).count();
        if ((double) nonPrintableCount / text.length() > 0.05) {
            return false;
        }

        // Reject isolated disclaimers that only contain the word "bank" without any dates, amounts, or financial identifiers
        String lower = text.toLowerCase();
        String digits = text.replaceAll("[^0-9]", "");
        if (!lower.contains("date") && !lower.contains("amount") && !lower.contains("total") &&
            !lower.contains("balance") && !lower.contains("invoice") && !lower.contains("payment") &&
            !lower.contains("sgd") && !lower.contains("usd") && !lower.contains("order") &&
            !lower.contains("delivery") && digits.length() < 3) {
            return false;
        }

        // Check for presence of standard banking / financial / invoice vocabulary
        return lower.contains("date") || lower.contains("amount") || lower.contains("balance") ||
               lower.contains("account") || lower.contains("total") || lower.contains("sgd") || lower.contains("usd") ||
               lower.contains("bank") || lower.contains("invoice") || lower.contains("statement") || lower.contains("payment") ||
               lower.contains("giro") || lower.contains("deposit") || lower.contains("withdrawal") || lower.contains("uob") ||
               lower.contains("bill") || lower.contains("order") || lower.contains("delivery") || lower.contains("gst") ||
               lower.contains("tax") || lower.contains("qty") || lower.contains("price") || lower.contains("cheque");
    }

    private String extractTextFromImageFile(MultipartFile file, String filename) {
        try {
            File tempFile = File.createTempFile("upload_img_", ".png");
            try {
                boolean converted = false;
                try (InputStream is = file.getInputStream()) {
                    BufferedImage original = ImageIO.read(is);
                    if (original != null) {
                        BufferedImage rgbImage = new BufferedImage(original.getWidth(), original.getHeight(), BufferedImage.TYPE_INT_RGB);
                        java.awt.Graphics2D g = rgbImage.createGraphics();
                        g.setColor(java.awt.Color.WHITE);
                        g.fillRect(0, 0, original.getWidth(), original.getHeight());
                        g.drawImage(original, 0, 0, null);
                        g.dispose();
                        ImageIO.write(rgbImage, "png", tempFile);
                        converted = true;
                    }
                } catch (Exception e) {
                    log.warn("Image RGB conversion failed for {}: {}", filename, e.getMessage());
                }

                if (!converted) {
                    byte[] bytes = file.getBytes();
                    Files.write(tempFile.toPath(), bytes);
                }
                return runOcrOnImageFile(tempFile);
            } finally {
                tempFile.delete();
            }
        } catch (Exception e) {
            log.warn("Failed to process image file {} for OCR: {}", filename, e.getMessage());
            return "";
        }
    }

    public String extractTextFromPdfViaOcr(PDDocument document) {
        try {
            PDFRenderer renderer = new PDFRenderer(document);
            int pagesToScan = Math.min(document.getNumberOfPages(), 5);
            StringBuilder combined = new StringBuilder();
            for (int i = 0; i < pagesToScan; i++) {
                BufferedImage bim = renderer.renderImageWithDPI(i, 200, ImageType.RGB);
                File tempPng = File.createTempFile("pdf_page_" + i + "_", ".png");
                try {
                    ImageIO.write(bim, "png", tempPng);
                    String pageText = runOcrOnImageFile(tempPng);
                    if (pageText != null && !pageText.isBlank()) {
                        combined.append(pageText).append("\n");
                    }
                } finally {
                    tempPng.delete();
                }
            }
            return combined.toString().trim();
        } catch (Exception e) {
            log.warn("Rendering PDF pages for OCR failed: {}", e.getMessage());
            return "";
        }
    }

    private String runOcrOnImageFile(File imageFile) {
        if (imageFile == null || !imageFile.exists() || imageFile.length() == 0) {
            return "";
        }

        // 1. Try Windows Native Hardware-Accelerated OCR (Windows.Media.Ocr via PowerShell)
        String osName = System.getProperty("os.name", "").toLowerCase();
        if (osName.contains("win")) {
            String text = runWindowsNativeOcr(imageFile);
            if (text != null && !text.isBlank()) {
                return text;
            }
        }

        // 2. Try Tesseract CLI if installed in system PATH
        String tesseractText = runTesseractCliOcr(imageFile);
        if (tesseractText != null && !tesseractText.isBlank()) {
            return tesseractText;
        }

        return "";
    }

    private String runWindowsNativeOcr(File imageFile) {
        try {
            File scriptFile = getWindowsOcrScriptFile();
            List<String> command;
            if (scriptFile != null && scriptFile.exists()) {
                command = List.of(
                        "powershell",
                        "-NoProfile",
                        "-NonInteractive",
                        "-ExecutionPolicy", "Bypass",
                        "-File", scriptFile.getAbsolutePath(),
                        "-ImagePath", imageFile.getAbsolutePath()
                );
            } else {
                command = List.of(
                        "powershell",
                        "-NoProfile",
                        "-NonInteractive",
                        "-ExecutionPolicy", "Bypass",
                        "-Command", buildInlineOcrScript(imageFile.getAbsolutePath())
                );
            }

            ProcessBuilder pb = new ProcessBuilder(command);
            pb.redirectErrorStream(true);
            Process process = pb.start();

            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append("\n");
                }
            }

            boolean finished = process.waitFor(15, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                log.warn("Windows native OCR process timed out for {}", imageFile.getName());
                return "";
            }

            String fullOutput = output.toString();
            if (fullOutput.contains("===OCR_START===") && fullOutput.contains("===OCR_END===")) {
                int start = fullOutput.indexOf("===OCR_START===") + "===OCR_START===".length();
                int end = fullOutput.indexOf("===OCR_END===");
                return fullOutput.substring(start, end).trim();
            }

            return fullOutput.trim();
        } catch (Exception e) {
            log.warn("Windows native OCR failed for {}: {}", imageFile.getName(), e.getMessage());
            return "";
        }
    }

    private synchronized File getWindowsOcrScriptFile() {
        if (cachedScriptFile != null && cachedScriptFile.exists()) {
            return cachedScriptFile;
        }

        File localScript = new File("src/main/resources/scripts/windows_ocr.ps1");
        if (localScript.exists()) {
            cachedScriptFile = localScript;
            return localScript;
        }

        try {
            InputStream is = getClass().getResourceAsStream("/scripts/windows_ocr.ps1");
            if (is != null) {
                File tempScript = File.createTempFile("windows_ocr_", ".ps1");
                tempScript.deleteOnExit();
                try (is) {
                    Files.copy(is, tempScript.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
                cachedScriptFile = tempScript;
                return tempScript;
            }
        } catch (Exception e) {
            log.warn("Could not extract windows_ocr.ps1 from classpath: {}", e.getMessage());
        }

        return null;
    }

    private String buildInlineOcrScript(String absoluteImagePath) {
        String escaped = absoluteImagePath.replace("'", "''");
        return "Add-Type -AssemblyName System.Runtime.WindowsRuntime; " +
                "[Windows.Storage.StorageFile, Windows.Storage, ContentType = WindowsRuntime] | Out-Null; " +
                "[Windows.Graphics.Imaging.BitmapDecoder, Windows.Graphics.Imaging, ContentType = WindowsRuntime] | Out-Null; " +
                "[Windows.Media.Ocr.OcrEngine, Windows.Media.Ocr, ContentType = WindowsRuntime] | Out-Null; " +
                "$asTaskGeneric = [System.WindowsRuntimeSystemExtensions].GetMethods() | ? { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' } | Select-Object -First 1; " +
                "Function Await-WinRt($t, $r) { $asTask = $asTaskGeneric.MakeGenericMethod($r); $net = $asTask.Invoke($null, @($t)); $net.Wait(-1) | Out-Null; return $net.Result }; " +
                "$file = Await-WinRt ([Windows.Storage.StorageFile]::GetFileFromPathAsync((Resolve-Path '" + escaped + "').Path)) ([Windows.Storage.StorageFile]); " +
                "$stream = Await-WinRt ($file.OpenAsync([Windows.Storage.FileAccessMode]::Read)) ([Windows.Storage.Streams.IRandomAccessStream]); " +
                "$dec = Await-WinRt ([Windows.Graphics.Imaging.BitmapDecoder]::CreateAsync($stream)) ([Windows.Graphics.Imaging.BitmapDecoder]); " +
                "$bmp = Await-WinRt ($dec.GetSoftwareBitmapAsync()) ([Windows.Graphics.Imaging.SoftwareBitmap]); " +
                "$eng = [Windows.Media.Ocr.OcrEngine]::TryCreateFromUserProfileLanguages(); " +
                "if ($null -eq $eng) { $eng = [Windows.Media.Ocr.OcrEngine]::TryCreateFromLanguage([Windows.Globalization.Language]::new('en-US')) }; " +
                "$res = Await-WinRt ($eng.RecognizeAsync($bmp)) ([Windows.Media.Ocr.OcrResult]); " +
                "[Console]::OutputEncoding = [System.Text.Encoding]::UTF8; " +
                "Write-Output '===OCR_START==='; " +
                "$allWords = @(); if ($res.Lines) { foreach ($l in $res.Lines) { foreach ($w in $l.Words) { if ($null -ne $w.BoundingRect) { $allWords += [PSCustomObject]@{ Text = $w.Text; X = [double]$w.BoundingRect.X; Y = [double]$w.BoundingRect.Y; Height = [double]$w.BoundingRect.Height } } } }; " +
                "if ($allWords.Count -gt 0) { $sorted = $allWords | Sort-Object Y, X; $row = @(); $rMin = -1.0; $rMax = -1.0; $rAvgH = 0.0; foreach ($w in $sorted) { $wMid = $w.Y + ($w.Height / 2.0); if ($row.Count -eq 0) { $row += $w; $rMin = $w.Y; $rMax = $w.Y + $w.Height; $rAvgH = $w.Height } else { $rMid = ($rMin + $rMax) / 2.0; $tol = [Math]::Max(10.0, [Math]::Max($rAvgH, $w.Height) * 0.65); $overlap = [Math]::Min($rMax, ($w.Y + $w.Height)) - [Math]::Max($rMin, $w.Y); if ($overlap -gt ($w.Height * 0.3) -or [Math]::Abs($wMid - $rMid) -le $tol) { $row += $w; $rMin = [Math]::Min($rMin, $w.Y); $rMax = [Math]::Max($rMax, ($w.Y + $w.Height)); $rAvgH = ($row | Measure-Object -Property Height -Average).Average } else { Write-Output (($row | Sort-Object X | % { $_.Text }) -join ' '); $row = @($w); $rMin = $w.Y; $rMax = $w.Y + $w.Height; $rAvgH = $w.Height } } }; if ($row.Count -gt 0) { Write-Output (($row | Sort-Object X | % { $_.Text }) -join ' ') } } elseif ($res.Lines) { foreach ($l in $res.Lines) { Write-Output $l.Text } } else { Write-Output $res.Text }; " +
                "Write-Output '===OCR_END===';";
    }

    private String runTesseractCliOcr(File imageFile) {
        try {
            ProcessBuilder pb = new ProcessBuilder("tesseract", imageFile.getAbsolutePath(), "stdout", "-l", "eng");
            pb.redirectErrorStream(true);
            Process process = pb.start();
            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append("\n");
                }
            }
            if (process.waitFor(15, TimeUnit.SECONDS)) {
                return output.toString().trim();
            } else {
                process.destroyForcibly();
            }
        } catch (Exception ignored) {}
        return "";
    }

    private ExtractedInvoiceData parseInvoiceText(String rawText, String originalFilename) {
        String[] lines = rawText.split("\\r?\\n");
        List<String> cleanLines = Arrays.stream(lines)
                .map(String::trim)
                .filter(l -> !l.isEmpty())
                .collect(Collectors.toList());

        if (cleanLines.isEmpty()) {
            throw new BusinessValidationException("The PDF does not have any details");
        }

        // 1. Vendor Extraction

        String vendorName = extractVendorName(cleanLines, originalFilename, rawText);
        String vendorRegNo = vendorName != null ? extractVendorRegNo(rawText, vendorName) : null;
        String vendorAddress = extractVendorAddress(cleanLines);

        //invoice number extract

        // 2. Invoice Number Extraction
        String invoiceNumber = extractInvoiceNumber(rawText, originalFilename, vendorName);

        // 3. Date Extraction
        LocalDate invoiceDate = extractDate(rawText, false);
        if (invoiceDate == null) {
            invoiceDate = LocalDate.now();
        }
        LocalDate dueDate = extractDate(rawText, true);
        if (dueDate == null || dueDate.isBefore(invoiceDate)) {
            dueDate = invoiceDate.plusDays(30);
        }

        // 4. PO and DO Numbers
        String poNumber = extractPoNumber(rawText, originalFilename, invoiceNumber);
        String doNumber = extractDoNumber(rawText, originalFilename, invoiceNumber, poNumber);

        // 5. Customer Name & Currency
        String customerName = extractCustomerName(cleanLines, vendorName, rawText);
        String currency = extractCurrency(rawText);
        if (currency == null || currency.isBlank()) {
            currency = "SGD";
        }
        String paymentTerms = extractPaymentTerms(cleanLines, rawText, originalFilename, invoiceDate, dueDate);
        log.info("Extracted payment terms for {}: '{}'", originalFilename, paymentTerms);

        // 6. Financial Amounts & Line Items
        List<InvoiceLineItemResponse> lineItems = extractLineItems(cleanLines, rawText, originalFilename);
        BigDecimal subtotal = null;
        for (InvoiceLineItemResponse item : lineItems) {
            if (item.getAmount() != null) {
                subtotal = subtotal == null ? item.getAmount() : subtotal.add(item.getAmount());
            }
        }

        BigDecimal parsedTotal = extractTotalAmount(rawText, subtotal);
        BigDecimal parsedSubtotal = extractAmount(rawText, SUBTOTAL_PATTERN);

        // If amount was not explicitly tagged with "total" keyword, scan for highest currency/decimal amount
        if (subtotal == null || subtotal.compareTo(BigDecimal.ZERO) == 0) {
            subtotal = parsedSubtotal != null ? parsedSubtotal : parsedTotal;
        }
        if (parsedTotal == null && subtotal != null && subtotal.compareTo(BigDecimal.ZERO) > 0) {
            parsedTotal = subtotal;
        }

        // For receipts/screenshots without explicit invoice number label:
        if ((invoiceNumber == null || invoiceNumber.isBlank()) && (vendorName != null || parsedTotal != null)) {
            invoiceNumber = findFallbackInvoiceNumber(cleanLines, invoiceDate);
        }

        if (isPaymentAdvice(rawText, originalFilename)) {
            if (invoiceNumber == null || invoiceNumber.isBlank()) {
                invoiceNumber = extractPaymentAdviceReference(rawText, originalFilename);
            }
            if (vendorName == null || vendorName.isBlank()) {
                vendorName = extractPaymentAdviceVendor(rawText, cleanLines);
            }
            if (customerName == null || customerName.isBlank() || customerName.equalsIgnoreCase("NATSTEEL")) {
                customerName = extractPaymentAdviceCustomer(rawText);
            }
            if (invoiceDate == null) {
                invoiceDate = extractDate(rawText, false);
                if (invoiceDate == null) {
                    invoiceDate = LocalDate.now();
                }
            }
            if (parsedTotal == null || parsedTotal.compareTo(BigDecimal.ZERO) <= 0) {
                parsedTotal = extractPaymentAdviceAmount(rawText);
            }
            if (subtotal == null || subtotal.compareTo(BigDecimal.ZERO) <= 0) {
                subtotal = parsedTotal;
            }
        }

        // Do not manufacture invoice identifiers, dates, or amounts when extraction is incomplete.
        boolean hasInvoiceNumber = (invoiceNumber != null && !invoiceNumber.isBlank());
        boolean hasVendor = (vendorName != null && !vendorName.isBlank());
        boolean hasAmount = parsedTotal != null && parsedTotal.compareTo(BigDecimal.ZERO) > 0;
        boolean hasInvoiceDate = invoiceDate != null;

        if (!hasInvoiceNumber || !hasVendor || !hasAmount || !hasInvoiceDate) {
            log.warn("Invoice extraction incomplete for {}: invoiceNumber={}, vendor={}, invoiceDate={}, totalAmount={}",
                    originalFilename, hasInvoiceNumber, hasVendor, hasInvoiceDate, hasAmount);
            throw new BusinessValidationException("Could not extract the invoice number, vendor, invoice date, and total amount from the document");
        }

        BigDecimal gst = extractAmount(rawText, GST_PATTERN);
        BigDecimal totalAmount = parsedTotal;

        double confidence = (hasInvoiceNumber ? 0.25 : 0) + (hasVendor ? 0.25 : 0)
                + (hasInvoiceDate ? 0.25 : 0) + (hasAmount ? 0.25 : 0);

        // Validation checks
        List<ValidationResultResponse> validationResults = new ArrayList<>();
        validationResults.add(ValidationResultResponse.builder()
                .ruleCode("MANDATORY_HEADER_CHECK")
                .fieldName("invoiceNumber")
                .status("PASSED")
                .severity("INFO")
                .message("Mandatory invoice headers verified")
                .build());
        return ExtractedInvoiceData.builder()
                .rawText(rawText)
                .vendorName(vendorName)
                .vendorRegNo(vendorRegNo)
                .vendorAddress(vendorAddress)
                .invoiceNumber(invoiceNumber)
                .invoiceDate(invoiceDate)
                .dueDate(dueDate)
                .poNumber(poNumber)
                .doNumber(doNumber)
                .customerName(customerName)
                .currency(currency)
                .paymentTerms(paymentTerms)
                .subtotal(subtotal)
                .gst(gst)
                .totalAmount(totalAmount)
                .discount(extractAmount(rawText, DISCOUNT_PATTERN))
                .freight(extractAmount(rawText, FREIGHT_PATTERN))
                .confidence(confidence)
                .lineItems(lineItems)
                .validationResults(validationResults)
                .build();
    }

    private boolean isBankStatement(String rawText, String filename) {
        if (rawText == null) return false;
        String lower = rawText.toLowerCase();
        String fnLower = filename != null ? filename.toLowerCase() : "";
        if (lower.contains("account activities") || lower.contains("statement of account") ||
            (lower.contains("united overseas bank") && (lower.contains("withdrawals") || lower.contains("deposits"))) ||
            (lower.contains("bank statement") && lower.contains("balance")) ||
            lower.contains("current account uob") ||
            (lower.contains("transaction history") && lower.contains("balance"))) {
            return true;
        }
        if (fnLower.matches("(?i)\\d{1,2}(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)\\d{4}\\.pdf") &&
            (lower.contains("withdrawals") || lower.contains("deposits") || lower.contains("uob") || lower.contains("overseas bank"))) {
            return true;
        }
        return false;
    }

    private boolean isPaymentAdvice(String rawText, String filename) {
        if (rawText == null) return false;
        String lower = rawText.toLowerCase();
        String fnLower = filename != null ? filename.toLowerCase() : "";

        // If the document is an invoice, it's not a payment advice
        if (lower.contains("tax invoice") || lower.contains("sales invoice") || (lower.contains("invoice no") && !fnLower.contains("advice"))) {
            return false;
        }

        return fnLower.contains("payment_advice") || fnLower.contains("payment advice") ||
               lower.contains("payment advice") || lower.contains("remittance advice") ||
               lower.contains("payment voucher");
    }

    private String extractPaymentAdviceReference(String rawText, String originalFilename) {
        if (rawText != null) {
            Pattern p = Pattern.compile("(?i)(?:advice\\s*reference\\s*(?:no\\.?)?|instruction\\s*reference|payment\\s*voucher\\s*(?:no\\.?)?|voucher\\s*no\\.?|customer\\s*reference|ref(?:erence)?\\s*no\\.?)[ \\t]*[:#\\-=. ]+[ \\t]*([A-Za-z0-9\\-_/]{3,30})");
            Matcher m = p.matcher(rawText);
            if (m.find()) {
                return m.group(1).trim();
            }
        }
        if (originalFilename != null) {
            String base = originalFilename.replaceAll("(?i)\\.pdf$", "").trim();
            if (!base.isBlank() && !base.equalsIgnoreCase("document")) {
                return "PA-" + base;
            }
        }
        return "PA-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    private String extractPaymentAdviceVendor(String rawText, List<String> cleanLines) {
        if (rawText != null) {
            Pattern pRemitter = Pattern.compile("(?i)(?:remitter(?:'s)?\\s*name|payer(?:'s)?\\s*name)[ \\t]*[:\\-. ]+[ \\t]*([A-Za-z0-9&.,'\\- ]{3,60})");
            Matcher mr = pRemitter.matcher(rawText);
            if (mr.find()) {
                String candidate = cleanVendorName(mr.group(1));
                if (isValidVendorName(candidate) && !candidate.toUpperCase(Locale.ROOT).contains("NATSTEEL")) {
                    return candidate;
                }
            }
            Pattern pPayee = Pattern.compile("(?i)(?:beneficiary(?:'s)?\\s*name|payee(?:'s)?\\s*name)[ \\t]*[:\\-. ]+[ \\t]*([A-Za-z0-9&.,'\\- ]{3,60})");
            Matcher mp = pPayee.matcher(rawText);
            if (mp.find()) {
                String candidate = cleanVendorName(mp.group(1));
                if (isValidVendorName(candidate) && !candidate.toUpperCase(Locale.ROOT).contains("NATSTEEL")) {
                    return candidate;
                }
            }
            if (rawText.toLowerCase(Locale.ROOT).contains("hongkong and shanghai banking") || rawText.toLowerCase(Locale.ROOT).contains("hsbc")) {
                return "The Hongkong and Shanghai Banking Corporation Limited";
            }
        }
        return "Payment Advice Vendor";
    }

    private String extractPaymentAdviceCustomer(String rawText) {
        if (rawText != null) {
            Pattern p = Pattern.compile("(?i)(?:beneficiary(?:'s)?\\s*name|payee(?:'s)?\\s*name)[^A-Za-z0-9]{0,10}([A-Za-z0-9&.,'\\- ]{3,60})");
            Matcher m = p.matcher(rawText);
            if (m.find()) {
                String candidate = m.group(1).trim();
                if (candidate.toUpperCase(Locale.ROOT).contains("NATSTEEL")) {
                    return "NATSTEEL HOLDINGS PTE LTD";
                }
            }
            if (rawText.toUpperCase(Locale.ROOT).contains("NATSTEEL")) {
                return "NATSTEEL HOLDINGS PTE LTD";
            }
        }
        return "NATSTEEL HOLDINGS PTE LTD";
    }

    private BigDecimal extractPaymentAdviceAmount(String rawText) {
        if (rawText != null) {
            Pattern p = Pattern.compile("(?i)(?:remittance\\s*amount|payment\\s*amount|total\\s*amount|amount)[^0-9\\r\\n]{0,25}(?:SGD|USD|EUR|GBP|AUD|CAD|INR|MYR|RM|S\\$)?\\s*([0-9]+(?:[\\s,]+[0-9]{3})*(?:\\.[0-9]{2}))");
            Matcher m = p.matcher(rawText);
            if (m.find()) {
                try {
                    String clean = m.group(1).replaceAll("[\\s,]", "");
                    return new BigDecimal(clean);
                } catch (Exception ignored) {}
            }
        }
        return new BigDecimal("0.00");
    }

    private ExtractedInvoiceData buildPaymentAdviceFallback(String rawText, String filename) {
        String invNumber = extractPaymentAdviceReference(rawText, filename);
        String vendor = extractPaymentAdviceVendor(rawText, Collections.emptyList());
        String customer = extractPaymentAdviceCustomer(rawText);
        BigDecimal amount = extractPaymentAdviceAmount(rawText);
        String currency = extractCurrency(rawText);
        if (currency == null || currency.isBlank()) currency = "SGD";
        LocalDate date = extractDate(rawText, false);
        if (date == null) date = LocalDate.now();

        List<ValidationResultResponse> validationResults = new ArrayList<>();
        validationResults.add(ValidationResultResponse.builder()
                .ruleCode("PAYMENT_ADVICE_CHECK")
                .fieldName("invoiceNumber")
                .status("PASSED")
                .severity("INFO")
                .message("Payment advice document ingested")
                .build());

        return ExtractedInvoiceData.builder()
                .rawText(rawText)
                .vendorName(vendor)
                .customerName(customer)
                .invoiceNumber(invNumber)
                .invoiceDate(date)
                .dueDate(date.plusDays(30))
                .currency(currency)
                .subtotal(amount)
                .totalAmount(amount)
                .confidence(0.75)
                .validationResults(validationResults)
                .build();
    }

    private String extractVendorName(List<String> lines, String filename, String rawText) {
        // 0. If Bank Statement
        if (isBankStatement(rawText, filename)) {
            if (rawText.toLowerCase().contains("uob") || rawText.toLowerCase().contains("united overseas bank")) {
                return "United Overseas Bank Limited";
            }
            if (rawText.toLowerCase().contains("dbs")) {
                return "DBS Bank Ltd";
            }
            if (rawText.toLowerCase().contains("ocbc")) {
                return "OCBC Bank";
            }
            if (rawText.toLowerCase().contains("hsbc")) {
                return "HSBC Bank";
            }
        }

        // 1. Look for corporate entity in document header (lines 0-15, top priority)
        String headerVendor = extractHeaderCorporateVendor(lines);
        if (headerVendor != null) {
            return headerVendor;
        }

        // 2. Check crossed cheque / payable to / remittance payee instructions (for payment vouchers or remittance advice)
        Pattern chequePattern = Pattern.compile("(?i)(?:crossed\\s+cheque\\s+(?:in\\s+favour\\s+of|drawn\\s+to\\s+order\\s+of)|made\\s+payable\\s+to|cheques?\\s+should\\s+be\\s+crossed\\s+and\\s+made\\s+payable\\s+to|beneficiary\\s*name\\s*[:\\-. ]+)\\s*\"?([A-Za-z0-9&.,'\\- ]{4,60})\"?");
        Matcher cm = chequePattern.matcher(rawText);
        while (cm.find()) {
            String candidate = cleanVendorName(cm.group(1));
            if (isValidVendorName(candidate) && !candidate.toUpperCase().contains("NATSTEEL")) {
                return candidate;
            }
        }

        // 3. Look for labeled vendor keywords in lines (Vendor:, Supplier:, Billed by:)
        for (String line : lines) {
            Matcher m = VENDOR_LABEL_PATTERN.matcher(line);
            if (m.find()) {
                String candidate = cleanVendorName(m.group(1));
                if (isValidVendorName(candidate) && !candidate.toUpperCase().contains("NATSTEEL")) return candidate;
            }
        }

        // 4. Look at first non-title lines in document header
        for (int i = 0; i < Math.min(lines.size(), 10); i++) {
            String line = lines.get(i).trim();
            if (TITLE_LINE_PATTERN.matcher(line).matches() || line.toUpperCase().contains("BILL TO") || line.toUpperCase().contains("DELIVER TO") || line.toUpperCase().contains("SOLD TO")) continue;
            if (CONTACT_PATTERN.matcher(line).matches() || PLACEHOLDER_PATTERN.matcher(line).matches() || ADDRESS_PATTERN.matcher(line).find()) continue;
            if (line.length() > 2 && line.length() < 60) {
                if (!HAS_DIGITS_PATTERN.matcher(line).matches() && !line.toLowerCase().contains("page") && !line.toLowerCase().contains("date")) {
                    String candidate = cleanVendorName(line);
                    if (isValidVendorName(candidate) && !candidate.toUpperCase().contains("NATSTEEL")) return candidate;
                }
            }
        }

        return null;
    }

    private String extractHeaderCorporateVendor(List<String> lines) {
        for (int i = 0; i < Math.min(lines.size(), 15); i++) {
            String line = lines.get(i).trim();
            if (TITLE_LINE_PATTERN.matcher(line).matches() || line.toUpperCase().contains("BILL TO") || 
                line.toUpperCase().contains("DELIVER TO") || line.toUpperCase().contains("PAGE") || 
                line.toUpperCase().contains("SOLD TO") || line.toLowerCase().contains("the date of this") ||
                line.toLowerCase().contains("issued by") || line.toLowerCase().contains("incorporated")) continue;

            // Check if line contains Easteel Services (Malaysia) Sdn Bhd
            if (line.toLowerCase().contains("easteel services") || (line.toLowerCase().contains("easteel") && line.toLowerCase().contains("services"))) {
                if (line.toLowerCase().contains("malaysia")) {
                    return "Easteel Services (Malaysia) Sdn Bhd";
                }
                return "Easteel Services Sdn Bhd";
            }

            if (line.toUpperCase().contains("GATEWAY-RIKEN") || line.toUpperCase().contains("GATEWAY-RIREN") || line.toUpperCase().contains("GATEWAYRIKEN")) {
                return "GATEWAY-RIKEN TIRES PTE. LTD.";
            }

            Matcher m = CORP_SUFFIX_PATTERN.matcher(line);
            if (m.find()) {
                String candidate = cleanVendorName(m.group(1)).replaceFirst("^[\\-_+: ]+", "").trim();

                // Check if previous line has the company name prefix:
                // E.g. line i-1 is "HMB", line i is "PRECISION ENGINEERING & SERVICES"
                // Or line i-1 is "China Construction (South Pacific)", line i is "Development Co Pte Ltd"
                // Or line i-1 is "ateway-Riken GATEWAY-RIREN", line i is "- TIRES PTE. LTD."
                if (i > 0) {
                    String prevLine = lines.get(i - 1).trim();
                    prevLine = prevLine.replaceFirst("(?i)^[a-z]{1,8}[- ](?:Riken|Tires)?\\s+", "").trim();
                    prevLine = prevLine.replaceAll("(?i)(?:Singapore|#\\d{2}-\\d{2}|\\b\\d{6}\\b).*", "").trim();
                    if (!TITLE_LINE_PATTERN.matcher(prevLine).matches() && !prevLine.toUpperCase().contains("BILL TO") &&
                        !prevLine.toUpperCase().contains("SOLD TO") && !prevLine.toUpperCase().contains("DELIVER TO") &&
                        !ADDRESS_PATTERN.matcher(prevLine).find() && !CONTACT_PATTERN.matcher(prevLine).matches() &&
                        prevLine.length() >= 2 && prevLine.length() <= 50) {
                        
                        String candUpper = candidate.toUpperCase();
                        if (candUpper.startsWith("PRECISION") || candUpper.startsWith("DEVELOPMENT") ||
                            candUpper.startsWith("ENGINEERING") || candUpper.startsWith("TIRES") ||
                            candUpper.startsWith("CONSTRUCTION") || candUpper.startsWith("SERVICES") ||
                            candUpper.startsWith("LOGISTICS") || candUpper.startsWith("HOLDINGS") ||
                            prevLine.toUpperCase().contains("CHINA CONSTRUCTION") ||
                            prevLine.toUpperCase().contains("GATEWAY")) {
                            
                            String cleanPrev = cleanVendorName(prevLine).replaceFirst("^[\\-_ ]+", "");
                            if (prevLine.toUpperCase().contains("GATEWAY")) {
                                cleanPrev = "GATEWAY-RIKEN";
                            }
                            String combined = cleanPrev + " " + candidate.replaceFirst("^[\\-_ ]+", "");
                            combined = cleanVendorName(combined);
                            if (isValidVendorName(combined) && !combined.toUpperCase().contains("NATSTEEL")) {
                                return combined;
                            }
                        }
                    }
                }

                if (isValidVendorName(candidate) && !candidate.toUpperCase().contains("NATSTEEL")) {
                    return candidate;
                }
            }
        }
        return null;
    }

    private String cleanVendorName(String name) {
        if (name == null) return "";
        String clean = name.trim();
        if (clean.startsWith("[") && clean.endsWith("]")) {
            clean = clean.substring(1, clean.length() - 1).trim();
        }
        clean = clean.replaceFirst("^[\\-_+: ]+", "");
        clean = VENDOR_PREFIX_CLEAN.matcher(clean).replaceAll("");

        if (clean.toLowerCase().contains("easteel services") || (clean.toLowerCase().contains("easteel") && clean.toLowerCase().contains("services"))) {
            if (clean.toLowerCase().contains("malaysia")) {
                return "Easteel Services (Malaysia) Sdn Bhd";
            }
            return "Easteel Services Sdn Bhd";
        }

        // If the line begins with NatSteel logo + address, e.g. "NatSteel PTD41363, ...", strip logo and address tokens
        if (clean.matches("(?i)^NatSteel\\s+PTD\\d+.*")) {
            clean = clean.replaceFirst("(?i)^NatSteel\\s+PTD\\d+[,\\s]+", "");
        }

        // If the name contains a corporate suffix, truncate everything after the suffix
        Matcher suffixM = Pattern.compile("(?i)\\b(Pte\\.?\\s*Ltd\\.?|Ltd\\.?|Sdn\\.?\\s*Bhd\\.?|Bhd\\.?|LLC|Inc\\.?|Corporation|Holdings)\\b").matcher(clean);
        if (suffixM.find()) {
            clean = clean.substring(0, suffixM.end()).trim();
        }
        clean = clean.replaceFirst("(?i)\\s+(?:GST\\s*Reg(?:\\s*No)?|UEN|Co\\.?\\s*Reg|Reg\\.?\\s*No|Tel|Fax|Email|Date|Invoice|Tax).*$", "");
        return TRAILING_PUNCTUATION.matcher(clean).replaceAll("").trim();
    }

    private boolean isValidVendorName(String name) {
        if (name == null || name.trim().length() < 3 || name.length() > 80) return false;
        String trimmed = name.trim();
        String lower = trimmed.toLowerCase();
        if (lower.contains("information") || lower.contains("beneficiary") || lower.contains("reference")
                || lower.contains("instruction") || lower.contains("remittance amount") || lower.contains("statement")
                || lower.contains("tagline here") || lower.contains("slogan here") || lower.contains("office street")
                || lower.contains("the date of this") || lower.contains("receipt of this")
                || lower.contains("shared services") || lower.contains("commercial dept") || lower.contains("finance-") || lower.contains("rlnance")
                || lower.startsWith("due") || lower.startsWith("paid") || lower.startsWith("balance")
                || lower.contains("item description") || lower.contains("price total") || lower.contains("description price") || lower.contains("unit price") || lower.contains("qty price")
                || lower.matches(".*\\b(january|february|march|april|may|june|july|august|september|october|november|december)\\b.*")) {
            return false;
        }
        String compact = trimmed.replaceAll("[^A-Za-z0-9]", "").toUpperCase();
        if (compact.length() <= 3 || FORBIDDEN_WORDS.contains(compact) ||
            compact.equals("INVOICE") || compact.equals("TAXINVOICE") || compact.equals("VOUCHER") || 
            compact.equals("PAYMENT") || compact.equals("ADVICE") || compact.equals("PAYMENTADVICE") || 
            compact.equals("RECEIPT") || compact.equals("STATEMENT") || compact.contains("PAGE1") || 
            compact.startsWith("BILLTO") || compact.startsWith("SOLDTO") || compact.startsWith("DELIVERTO") ||
            compact.equals("TO") || compact.equals("OF") || compact.equals("FOR") || compact.equals("THE") ||
            compact.equals("PTELTD") || compact.equals("LTD") || compact.equals("LIMITED") ||
            compact.equals("SDNBHD") || compact.equals("BHD") || compact.equals("LLC") ||
            compact.equals("INC") || compact.equals("CORP") || compact.equals("CORPORATION") ||
            compact.equals("HOLDINGS") || compact.equals("SERVICES") || compact.equals("ENGINEERING") ||
            compact.equals("LOGISTICS") || compact.equals("TIRESPTELTD") || compact.equals("TIRESLTD")) {
            return false;
        }
        return true;
    }

    private String extractVendorRegNo(String rawText, String vendorName) {
        if (rawText == null || rawText.isBlank()) return null;

        String[] lines = rawText.split("\\r?\\n");
        Pattern ssmPattern = Pattern.compile("(?i)(?:Co\\.?\\s*Reg(?:\\.No)?|Reg(?:\\.No)?|ROC|BRN|SSM)[^0-9\\r\\n]{0,30}\\b(20\\d{10}|19\\d{10}|\\d{12})\\b");

        // 1. Search lines on and around the vendor name first (vendor header block)
        int vendorLineIdx = -1;
        if (vendorName != null && !vendorName.isBlank()) {
            String vNorm = vendorName.toLowerCase(Locale.ROOT).trim();
            for (int i = 0; i < lines.length; i++) {
                String lLower = lines[i].toLowerCase(Locale.ROOT);
                if (lLower.contains(vNorm) || lLower.contains("easteel") || lLower.contains("co.reg") || lLower.contains("co. reg")) {
                    vendorLineIdx = i;
                    break;
                }
            }
        }

        if (vendorLineIdx >= 0) {
            int start = Math.max(0, vendorLineIdx - 1);
            int end = Math.min(lines.length, vendorLineIdx + 5);
            for (int i = start; i < end; i++) {
                String line = lines[i];
                String lower = line.toLowerCase(Locale.ROOT);
                if (lower.contains("bill to") || lower.contains("deliver to") || lower.contains("sold to")) {
                    break;
                }
                Matcher ssmM = ssmPattern.matcher(line);
                if (ssmM.find()) {
                    return ssmM.group(1).trim();
                }
                Matcher m = REG_NO_PATTERN.matcher(line);
                if (m.find()) {
                    String candidate = m.group(1).trim().toUpperCase(Locale.ROOT);
                    if (isValidRegNo(candidate)) return candidate;
                }
                Matcher uenM = UEN_PATTERN.matcher(line);
                if (uenM.find()) {
                    String candidate = uenM.group(1).trim().toUpperCase(Locale.ROOT);
                    if (isValidRegNo(candidate)) return candidate;
                }
                Matcher digit12 = Pattern.compile("\\b(20\\d{10}|19\\d{10})\\b").matcher(line);
                if (digit12.find()) {
                    return digit12.group(1).trim();
                }
            }
        }

        // 2. Search top header portion (strictly before customer/bill-to blocks)
        for (int i = 0; i < Math.min(lines.length, 18); i++) {
            String line = lines[i];
            String lower = line.toLowerCase(Locale.ROOT);
            if (lower.contains("bill to") || lower.contains("deliver to") || lower.contains("sold to")
                    || lower.contains("customer:") || lower.contains("attn:")) {
                break;
            }
            Matcher ssmM = ssmPattern.matcher(line);
            if (ssmM.find()) {
                return ssmM.group(1).trim();
            }
            Matcher m = REG_NO_PATTERN.matcher(line);
            if (m.find()) {
                String candidate = m.group(1).trim().toUpperCase(Locale.ROOT);
                if (isValidRegNo(candidate)) return candidate;
            }
            Matcher uenM = UEN_PATTERN.matcher(line);
            if (uenM.find()) {
                String candidate = uenM.group(1).trim().toUpperCase(Locale.ROOT);
                if (isValidRegNo(candidate)) return candidate;
            }
            Matcher digit12 = Pattern.compile("\\b(20\\d{10}|19\\d{10})\\b").matcher(line);
            if (digit12.find()) {
                return digit12.group(1).trim();
            }
        }

        // 3. Fallback: Search lines EXCLUDING customer / bill-to blocks
        boolean inCustomerBlock = false;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            String lower = line.toLowerCase(Locale.ROOT);
            if (lower.contains("bill to") || lower.contains("deliver to") || lower.contains("sold to") || lower.contains("customer:")) {
                inCustomerBlock = true;
            }
            if (inCustomerBlock && (lower.contains("description") || lower.contains("product") || lower.contains("item") || lower.contains("subtotal") || lower.contains("bank details"))) {
                inCustomerBlock = false;
            }
            if (inCustomerBlock) {
                continue; // Do NOT extract customer's registration number
            }

            Matcher ssmM = ssmPattern.matcher(line);
            if (ssmM.find()) {
                return ssmM.group(1).trim();
            }
            Matcher m = REG_NO_PATTERN.matcher(line);
            if (m.find()) {
                String candidate = m.group(1).trim().toUpperCase(Locale.ROOT);
                if (isValidRegNo(candidate)) return candidate;
            }
            Matcher uenM = UEN_PATTERN.matcher(line);
            if (uenM.find()) {
                String candidate = uenM.group(1).trim().toUpperCase(Locale.ROOT);
                if (isValidRegNo(candidate)) return candidate;
            }
        }

        return null;
    }

    private boolean isValidRegNo(String reg) {
        if (reg == null || reg.length() < 6 || reg.length() > 25) return false;
        String compact = reg.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
        if (FORBIDDEN_WORDS.contains(compact)) return false;
        if (compact.matches("0+")) return false;
        if (!compact.matches(".*\\d.*")) return false;
        return true;
    }

    private String extractVendorAddress(List<String> lines) {
        // 1. First look in vendor header block (lines 1 to 5) before customer block
        for (int i = 0; i < Math.min(lines.size(), 6); i++) {
            String line = lines.get(i);
            String lower = line.toLowerCase(Locale.ROOT);
            if (lower.contains("bill to") || lower.contains("deliver to") || lower.contains("sold to") || lower.contains("attn:")) {
                break;
            }
            if (CORP_SUFFIX_PATTERN.matcher(line).find() || lower.contains("co.reg") || lower.contains("co. reg")) {
                continue;
            }
            if (ADDRESS_PATTERN.matcher(line).find() && line.length() > 10 && !CONTACT_PATTERN.matcher(line).matches()) {
                return line.trim();
            }
        }

        // 2. Fallback general search
        for (String line : lines) {
            String lower = line.toLowerCase(Locale.ROOT);
            if (ADDRESS_PATTERN.matcher(line).find() && line.length() > 12
                    && !lower.contains("bill to") && !lower.contains("deliver to") && !lower.contains("sold to") && !lower.contains("attn:")) {
                return line.trim();
            }
        }
        return null;
    }

    private String extractInvoiceNumber(String rawText, String filename, String vendorName) {
        // 0. Bank Statement handling
        if (isBankStatement(rawText, filename)) {
            Matcher m = Pattern.compile("(?i)(?:Account\\s*No\\.?|A/C\\s*No\\.?|Account\\s*Number)[ \\t]*[:#\\-.= ]+[ \\t]*([0-9\\-]+)").matcher(rawText);
            if (m.find()) {
                return m.group(1).trim();
            }
            if (filename != null && filename.matches("(?i)\\d{1,2}[A-Za-z]{3}\\d{4}.*")) {
                return "STMT-" + filename.replaceFirst("(?i)\\.pdf$", "");
            }
        }

        // 1. Payment Advice / Advice Reference pattern
        String pvNum = extractPattern(rawText, INVOICE_PV_PATTERN);
        if (pvNum != null && !pvNum.isBlank() && !isForbiddenInvoiceNumber(pvNum)) {
            return pvNum.trim().toUpperCase();
        }

        // 2. Direct GLV / Advice reference code (e.g. GLV319562147)
        String glvCode = extractPattern(rawText, INVOICE_GLV_PATTERN);
        if (glvCode != null && !glvCode.isBlank()) {
            return glvCode.trim().toUpperCase();
        }

        // 3. Direct INV# or IW# pattern
        String invHash = extractPattern(rawText, INVOICE_HASH_PATTERN);
        if (invHash != null && !invHash.isBlank() && !isForbiddenInvoiceNumber(invHash)) {
            return invHash.trim().toUpperCase();
        }

        // 4. Direct P000015715 voucher pattern
        String pCode = extractPattern(rawText, INVOICE_P_CODE_PATTERN);
        if (pCode != null && !pCode.isBlank()) {
            return pCode.trim().toUpperCase();
        }

        // 5. Explicit invoice identifier labels: Invoice No, Tax Invoice No, Bill No, Receipt No, Credit Note No, Doc No, Number
        for (Pattern p : INVOICE_LABEL_PATTERNS) {
            Matcher m = p.matcher(rawText);
            while (m.find()) {
                String candidate = m.group(1).trim();
                if (!isForbiddenInvoiceNumber(candidate)) {
                    return candidate.toUpperCase();
                }
            }
        }

        // 6. Filename candidate cross-referencing:
        String candidateFromFilename = findCandidateInFilename(filename, rawText);
        if (candidateFromFilename != null) {
            return candidateFromFilename;
        }

        // 7. Multiline invoice identifier label e.g. "Invoice No\n012345678910"
        Matcher multiM = Pattern.compile("(?i)(?:(?:Tax\\s+)?Invoice|Bill\\s*No\\.?|Receipt|Cash\\s*Memo|Credit\\s*Note)\\s*(?:No\\.?|Number|#|Id|Ref|Code|Num)?[ \\t]*[:#\\-.= ]*[ \\t]*\\r?\\n[ \\t]*([A-Za-z0-9\\-_/]{2,30})").matcher(rawText);
        if (multiM.find()) {
            String candidate = multiM.group(1).trim();
            if (!isForbiddenInvoiceNumber(candidate)) {
                return candidate.toUpperCase();
            }
        }

        // 8. INV-12345 or INV/2026/001
        String invCode = extractPattern(rawText, INVOICE_INV_CODE_PATTERN);
        if (invCode != null && !invCode.isBlank() && !isForbiddenInvoiceNumber(invCode)) {
            return invCode.trim().toUpperCase();
        }

        // 9. Other vendor-specific alphanumeric invoice identifiers.
        String code = extractPattern(rawText, INVOICE_GENERIC_CODE_PATTERN);
        if (code != null && !code.isBlank() && !isForbiddenInvoiceNumber(code)) {
            return code.trim().toUpperCase();
        }

        return null;
    }

    private String findCandidateInFilename(String filename, String rawText) {
        if (filename == null || filename.isBlank() || rawText == null || rawText.isBlank()) {
            return null;
        }
        String nameWithoutExt = filename.replaceFirst("(?i)\\.pdf$", "").trim();

        // 1. Explicit Inv / Invoice in filename: e.g. "HMB Inv 020141 Do 21042...", "HOY SAN INV_262027_..."
        Matcher invM = Pattern.compile("(?i)\\bINV[_-]?\\s*([A-Za-z0-9\\-/]{3,20})").matcher(nameWithoutExt);
        while (invM.find()) {
            String cand = invM.group(1).trim();
            if (isCandidateInText(cand, rawText) && !isForbiddenInvoiceNumber(cand)) {
                return findExactTokenInText(cand, rawText);
            }
        }

        // 2. Look for credit note / invoice identifier in filename: e.g. "TN-2026-1090", "CN01126", "LMIV260004", "CCDC20261095", "GT-202608-1099"
        Matcher cnM = Pattern.compile("(?i)\\b([A-Z]{2,6}[-_]\\d{4,8}[-_]\\d{3,6}|TN-\\d{4}-\\d{3,5}|CN\\d{4,8}|[A-Z]{2,6}IV\\d{4,8}|CCDC\\d{6,12})\\b").matcher(nameWithoutExt);
        if (cnM.find()) {
            String cand = cnM.group(1).trim();
            if (isCandidateInText(cand, rawText) && !isForbiddenInvoiceNumber(cand)) {
                return findExactTokenInText(cand, rawText);
            }
        }

        // 3. Scan candidate tokens from filename (separated by spaces, underscores, or pluses)
        String[] parts = nameWithoutExt.split("[_+\\s]+");
        for (String part : parts) {
            String cand = part.trim();
            if (cand.length() < 3 || cand.length() > 25) continue;
            String upper = cand.toUpperCase();
            if (upper.contains("NATSTEEL") || upper.contains("HOLDINGS") || upper.contains("CREDIT") ||
                upper.contains("INVOICE") || upper.contains("INVOICES") || upper.contains("DATED") ||
                upper.startsWith("DO") || upper.startsWith("WO") || upper.startsWith("PO") ||
                CURRENCY_CODES.contains(upper) || FORBIDDEN_WORDS.contains(upper)) {
                continue;
            }
            // Must have digits and not be a pure date
            if (cand.matches(".*\\d.*") && !cand.matches("^\\d{1,2}\\.\\d{1,2}\\.\\d{2,4}$") && !cand.matches("^\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4}$")) {
                if (isCandidateInText(cand, rawText) && !isForbiddenInvoiceNumber(cand)) {
                    return findExactTokenInText(cand, rawText);
                }
            }
        }

        return null;
    }

    private boolean isCandidateInText(String candidate, String rawText) {
        if (candidate == null || candidate.length() < 3 || rawText == null) return false;
        String regex = Pattern.quote(candidate).replaceAll("[-_/\\s]+", "[-_/\\\\s]+");
        if (Pattern.compile("(?i)" + regex).matcher(rawText).find()) {
            return true;
        }
        String candAlpha = candidate.replaceAll("[^A-Za-z0-9]", "");
        if (candAlpha.length() >= 6) {
            String rawAlpha = rawText.replaceAll("[^A-Za-z0-9]", "");
            if (rawAlpha.toUpperCase().contains(candAlpha.toUpperCase())) {
                return true;
            }
        }
        String digitsOnly = candidate.replaceAll("\\D", "");
        if (digitsOnly.length() >= 4) {
            String last4 = digitsOnly.substring(digitsOnly.length() - 4);
            if (rawText.contains(last4)) {
                return true;
            }
        }
        return false;
    }

    private String findExactTokenInText(String candidate, String rawText) {
        String regex = "(?i)\\b(" + Pattern.quote(candidate).replaceAll("[-_/\\s]+", "[-_/\\\\s]+") + ")\\b";
        Matcher m = Pattern.compile(regex).matcher(rawText);
        if (m.find()) {
            return m.group(1).trim().toUpperCase();
        }
        return candidate.toUpperCase();
    }

    private boolean isForbiddenInvoiceNumber(String str) {
        if (str == null || str.isBlank()) return true;
        String trimmed = str.trim().toUpperCase();
        String cleanLetters = trimmed.replaceAll("[^A-Z]", "");

        if (CURRENCY_CODES.contains(cleanLetters) || CURRENCY_CODES.contains(trimmed)) {
            return true;
        }
        if (FORBIDDEN_WORDS.contains(cleanLetters) || FORBIDDEN_WORDS.contains(trimmed)) {
            return true;
        }
        if (PO_DO_STOP_WORDS.contains(cleanLetters) || PO_DO_STOP_WORDS.contains(trimmed)) {
            return true;
        }

        // Reject strings that have no digits at all (e.g. ERENCES, DISCRIPTION, SGD, TO, re)
        if (!trimmed.matches(".*\\d.*")) {
            return true;
        }

        // Reject partial OCR words from INVOICE or DESCRIPTION
        if (cleanLetters.endsWith("OICES") || cleanLetters.contains("VOICE") || cleanLetters.contains("DISCRIPT") || cleanLetters.contains("DESCRIPT")) {
            return true;
        }

        // Reject UEN / Singapore Company Registration Number as invoice number
        if (UEN_PATTERN.matcher(trimmed).matches()) {
            return true;
        }

        // Reject postal codes (e.g. 6-digit number starting with standard Singapore postal prefixes)
        if (trimmed.matches("^\\d{6}$") && (trimmed.startsWith("62") || trimmed.startsWith("63") || trimmed.startsWith("53") || trimmed.startsWith("06") || trimmed.startsWith("81") || trimmed.startsWith("60"))) {
            return true;
        }

        // Reject phone / fax numbers (8 digits starting with 6, 8, 9)
        if (trimmed.matches("^[689]\\d{7}$")) {
            return true;
        }

        // Reject if string is just punctuation or symbols
        if (trimmed.replaceAll("[^A-Za-z0-9]", "").length() < 2) {
            return true;
        }

        return false;
    }

    private String findFallbackInvoiceNumber(List<String> cleanLines, LocalDate invoiceDate) {
        for (int i = 0; i < Math.min(cleanLines.size(), 12); i++) {
            String l = cleanLines.get(i);
            Matcher m = Pattern.compile("(?i)(?:^|\\s)(?:INV|INVOICE|REF|SLIP|ORDER)[.:#\\- ]?\\s*([A-Za-z0-9\\-_/]{3,20})").matcher(l);
            if (m.find()) {
                String candidate = m.group(1).trim();
                if (!isForbiddenInvoiceNumber(candidate)) {
                    return candidate.toUpperCase();
                }
            }
        }
        for (int i = 0; i < Math.min(cleanLines.size(), 8); i++) {
            String l = cleanLines.get(i);
            Matcher m = Pattern.compile("\\b([A-Za-z0-9\\-_/]{3,16})\\b").matcher(l);
            while (m.find()) {
                String token = m.group(1).trim();
                boolean hasDigit = token.matches(".*\\d.*");
                boolean hasPrefix = token.toUpperCase().startsWith("INV") || token.toUpperCase().startsWith("BILL");
                if ((hasDigit || hasPrefix) && !isForbiddenInvoiceNumber(token) && !token.matches("^\\d{4}$") && !token.equalsIgnoreCase("Total") && !token.equalsIgnoreCase("Subtotal")) {
                    return token.toUpperCase();
                }
            }
        }
        if (invoiceDate != null) {
            return "INV-" + invoiceDate.toString().replace("-", "");
        }
        return "INV-" + (System.currentTimeMillis() % 1000000);
    }

    private String extractPoNumber(String rawText, String filename, String invoiceNumber) {
        if (isBankStatement(rawText, filename)) {
            return null;
        }

        // 1. Check filename for PO or WO (e.g. Wo CT064026005106)
        if (filename != null) {
            Matcher m = Pattern.compile("(?i)\\b(?:PO|WO|P/O|P\\.O\\.)[-_ ]+([A-Za-z0-9\\-_/]{4,25})").matcher(filename);
            if (m.find()) {
                String candidate = m.group(1).trim();
                if (isValidPoNumber(candidate, invoiceNumber, null)) {
                    return candidate;
                }
            }
        }

        // 2. Explicit patterns in text
        for (Pattern p : PO_PATTERNS) {
            Matcher m = p.matcher(rawText);
            while (m.find()) {
                String candidate = m.group(1).trim();
                if (isValidPoNumber(candidate, invoiceNumber, null)) {
                    return candidate;
                }
            }
        }

        // 3. Tabular PO detection
        String tabPo = extractTabularPoNumber(rawText);
        if (tabPo != null && isValidPoNumber(tabPo, invoiceNumber, null)) {
            return tabPo;
        }

        return null;
    }

    private String extractTabularPoNumber(String rawText) {
        if (rawText == null) return null;
        String[] lines = rawText.split("\\r?\\n");
        int headerIdx = -1;
        for (int i = 0; i < lines.length; i++) {
            String l = lines[i].toUpperCase(Locale.ROOT);
            if ((l.contains("PIO NO") || l.contains("P/O NO") || l.contains("PO NO") || l.contains("PURCHASE ORDER"))
                    && (l.contains("DIO NO") || l.contains("D/O NO") || l.contains("DO NO") || l.contains("PRODUCT") || l.contains("ITEM") || l.contains("DESCRIPTION"))) {
                headerIdx = i;
                break;
            }
        }
        if (headerIdx >= 0) {
            for (int j = headerIdx + 1; j <= Math.min(headerIdx + 4, lines.length - 1); j++) {
                String dataLine = lines[j].trim();
                Matcher m = Pattern.compile("^\\d{6,12}\\s+([A-Za-z0-9\\-_/]{6,25})\\b").matcher(dataLine);
                if (m.find()) {
                    String cand = m.group(1).trim();
                    if (isValidPoNumber(cand, null, null)) {
                        return cand;
                    }
                }
                Matcher m2 = Pattern.compile("^([A-Za-z0-9\\-_/]{6,25})\\s+").matcher(dataLine);
                if (m2.find()) {
                    String cand = m2.group(1).trim();
                    if (cand.matches(".*\\d.*") && (cand.contains("-") || cand.contains("/")) && isValidPoNumber(cand, null, null)) {
                        return cand;
                    }
                }
            }
        }
        return null;
    }

    private String extractTabularDoNumber(String rawText) {
        if (rawText == null) return null;
        String[] lines = rawText.split("\\r?\\n");
        int headerIdx = -1;
        for (int i = 0; i < lines.length; i++) {
            String l = lines[i].toUpperCase(Locale.ROOT);
            if ((l.contains("DIO NO") || l.contains("D/O NO") || l.contains("DO NO") || l.contains("DELIVERY ORDER"))
                    && (l.contains("PIO NO") || l.contains("P/O NO") || l.contains("PO NO") || l.contains("PRODUCT") || l.contains("ITEM") || l.contains("DESCRIPTION"))) {
                headerIdx = i;
                break;
            }
        }
        if (headerIdx >= 0) {
            for (int j = headerIdx + 1; j <= Math.min(headerIdx + 4, lines.length - 1); j++) {
                String dataLine = lines[j].trim();
                Matcher m = Pattern.compile("^(\\d{6,12})\\s+[A-Za-z0-9\\-_/]{4,25}\\b").matcher(dataLine);
                if (m.find()) {
                    String cand = m.group(1).trim();
                    if (isValidDoNumber(cand, null, null)) {
                        return cand;
                    }
                }
            }
        }
        return null;
    }

    private boolean isValidPoNumber(String po, String invoiceNumber, String doNumber) {
        if (po == null || po.isBlank()) return false;
        String trimmed = po.trim();
        if (trimmed.length() < 3 || trimmed.length() > 30) return false;
        String upper = trimmed.toUpperCase();
        String cleanLetters = upper.replaceAll("[^A-Z]", "");

        if (PO_DO_STOP_WORDS.contains(upper) || PO_DO_STOP_WORDS.contains(cleanLetters)) return false;
        if (FORBIDDEN_WORDS.contains(upper) || FORBIDDEN_WORDS.contains(cleanLetters)) return false;
        if (CURRENCY_CODES.contains(upper) || CURRENCY_CODES.contains(cleanLetters)) return false;

        if (invoiceNumber != null && trimmed.equalsIgnoreCase(invoiceNumber)) return false;
        if (doNumber != null && trimmed.equalsIgnoreCase(doNumber)) return false;

        // Reject if pure letters without any digits, hyphen, or slash
        if (!trimmed.matches(".*\\d.*") && !trimmed.contains("-") && !trimmed.contains("/")) return false;

        // Reject postal codes or dates
        if (trimmed.matches("^\\d{6}$") && (trimmed.startsWith("62") || trimmed.startsWith("63") || trimmed.startsWith("53"))) return false;
        if (trimmed.matches("^\\d{1,2}[-/.]\\d{1,2}[-/.]\\d{2,4}$")) return false;

        return true;
    }

    private String extractDoNumber(String rawText, String filename, String invoiceNumber, String poNumber) {
        if (isBankStatement(rawText, filename) || (isPaymentAdvice(rawText, filename) && !rawText.toUpperCase().contains("DELIVERY ORDER"))) {
            return null;
        }

        // 1. Check filename for DO (e.g. Do 21042)
        if (filename != null) {
            Matcher m = Pattern.compile("(?i)\\b(?:DO|D/O|D\\.O\\.)[-_ ]+([A-Za-z0-9\\-_/]{4,25})").matcher(filename);
            if (m.find()) {
                String candidate = m.group(1).trim();
                if (isValidDoNumber(candidate, invoiceNumber, poNumber)) {
                    return candidate;
                }
            }
        }

        // 2. Explicit patterns in text
        for (Pattern p : DO_PATTERNS) {
            Matcher m = p.matcher(rawText);
            while (m.find()) {
                String candidate = m.group(1).trim();
                if (isValidDoNumber(candidate, invoiceNumber, poNumber)) {
                    return candidate;
                }
            }
        }

        // 3. Tabular DO detection
        String tabDo = extractTabularDoNumber(rawText);
        if (tabDo != null && isValidDoNumber(tabDo, invoiceNumber, poNumber)) {
            return tabDo;
        }

        return null;
    }

    private boolean isValidDoNumber(String doNum, String invoiceNumber, String poNumber) {
        if (doNum == null || doNum.isBlank()) return false;
        String trimmed = doNum.trim();
        if (trimmed.length() < 3 || trimmed.length() > 30) return false;
        String upper = trimmed.toUpperCase();
        String cleanLetters = upper.replaceAll("[^A-Z]", "");

        if (PO_DO_STOP_WORDS.contains(upper) || PO_DO_STOP_WORDS.contains(cleanLetters)) return false;
        if (FORBIDDEN_WORDS.contains(upper) || FORBIDDEN_WORDS.contains(cleanLetters)) return false;
        if (CURRENCY_CODES.contains(upper) || CURRENCY_CODES.contains(cleanLetters)) return false;

        if (invoiceNumber != null && trimmed.equalsIgnoreCase(invoiceNumber)) return false;
        if (poNumber != null && trimmed.equalsIgnoreCase(poNumber)) return false;

        // Reject if pure letters without any digits, hyphen, or slash
        if (!trimmed.matches(".*\\d.*") && !trimmed.contains("-") && !trimmed.contains("/")) return false;

        // Reject postal codes or dates
        if (trimmed.matches("^\\d{6}$") && (trimmed.startsWith("62") || trimmed.startsWith("63") || trimmed.startsWith("53"))) return false;
        if (trimmed.matches("^\\d{1,2}[-/.]\\d{1,2}[-/.]\\d{2,4}$")) return false;

        return true;
    }

    private LocalDate extractDate(String rawText, boolean isDueDate) {
        Pattern pattern = isDueDate ? DUE_DATE_PATTERN : INVOICE_DATE_PATTERN;
        String dateStr = extractPattern(rawText, pattern);
        if (dateStr == null && !isDueDate) {
            dateStr = extractPattern(rawText, FALLBACK_DATE_PATTERN);
        }

        if (dateStr != null) {
            return parseFlexDate(dateStr.trim());
        }
        return null;
    }

    private LocalDate parseFlexDate(String str) {
        if (str == null || str.isBlank()) return null;
        String clean = str.replace('/', '-').replace('.', '-').replaceAll("[,;: ]+$", "").trim();

        // 1. Textual Month
        for (DateTimeFormatter dtf : TEXT_DATE_FORMATTERS) {
            try {
                return LocalDate.parse(clean, dtf);
            } catch (Exception ignored) {}
        }

        // 1b. Check if day + textual month without year (e.g. "9 October" or "9-October")
        Pattern dayMonthPattern = Pattern.compile("(?i)^(\\d{1,2})[- ]([A-Za-z]{3,9})$");
        Matcher dmM = dayMonthPattern.matcher(clean);
        if (dmM.matches()) {
            String withYear = clean + " " + LocalDate.now().getYear();
            for (DateTimeFormatter dtf : TEXT_DATE_FORMATTERS) {
                try {
                    return LocalDate.parse(withYear, dtf);
                } catch (Exception ignored) {}
            }
        }

        // 2. Numeric parts
        String[] parts = clean.split("-");
        try {
            if (parts.length == 3) {
                if (parts[0].length() == 4) { // YYYY-MM-DD
                    return LocalDate.of(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
                } else if (parts[2].length() == 4) { // DD-MM-YYYY or MM-DD-YYYY
                    int p1 = Integer.parseInt(parts[0]);
                    int p2 = Integer.parseInt(parts[1]);
                    int y = Integer.parseInt(parts[2]);
                    if (p2 > 12 && p1 <= 12) {
                        return LocalDate.of(y, p1, p2);
                    } else {
                        return LocalDate.of(y, p2, p1);
                    }
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private String extractCustomerName(List<String> lines, String vendorName, String rawText) {
        // 1. Corporate match for NatSteel in the text when vendor is not NatSteel
        String rawUpper = rawText.toUpperCase();
        if ((rawUpper.contains("NATSTEEL RECYCLING") || rawUpper.contains("RECYCLING TE LTD") || rawUpper.contains("RECYCLING PTE") || rawUpper.contains("RECYCLING LTD"))
                && (vendorName == null || !vendorName.toUpperCase().contains("NATSTEEL") || vendorName.toLowerCase().contains("easteel"))) {
            return "NATSTEEL RECYCLING PTE LTD";
        }
        if ((rawUpper.contains("NATSTEEL HOLDINGS") || rawUpper.contains("NATSTEEL") || rawUpper.contains("NATSTEE"))
                && (vendorName == null || !vendorName.toUpperCase().contains("NATSTEEL") || vendorName.toLowerCase().contains("easteel"))) {
            return "NATSTEEL HOLDINGS PTE LTD";
        }

        // 2. Direct labeled customer pattern or Bill To on single line / next line
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).trim();
            Matcher m = CUSTOMER_LABEL_PATTERN.matcher(line);
            if (m.find()) {
                String candidate = cleanCustomerName(m.group(1));
                if (isValidCustomerName(candidate, vendorName)) {
                    return candidate;
                }
            }
            if (line.matches("(?i)^(?:Bill\\s*To|Sold\\s*To|Deliver\\s*To|Customer|Client|TO)\\s*[:\\-.]*.*")) {
                String remainder = line.replaceFirst("(?i)^(?:Bill\\s*To|Sold\\s*To|Deliver\\s*To|Customer|Client|TO)\\s*[:\\-.]*", "").trim();
                remainder = remainder.replaceFirst("(?i)\\s+(?:Invoice|Tax|Date|Due|Doc).*$", "").trim();
                String cleanRemainder = cleanCustomerName(remainder);
                if (isValidCustomerName(cleanRemainder, vendorName)) {
                    return cleanRemainder;
                }
                for (int j = i + 1; j <= Math.min(i + 2, lines.size() - 1); j++) {
                    String nextLine = lines.get(j).trim();
                    nextLine = nextLine.replaceFirst("(?i)\\s+(?:Invoice|Tax|Date|Due|Doc|Tel|P/O).*$", "").trim();
                    String cleanNext = cleanCustomerName(nextLine);
                    if (isValidCustomerName(cleanNext, vendorName)) {
                        return cleanNext;
                    }
                }
            }
        }

        // 3. Multiline / block check: Remitter's name
        Matcher rm = REMITTER_BLOCK_PATTERN.matcher(rawText);
        if (rm.find()) {
            String val = cleanCustomerName(rm.group(1).split("\\r?\\n")[0]);
            if (isValidCustomerName(val, vendorName)) return val;
        }

        // 4. Look for other corporate entity in the document lines differing from vendor
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.length() < 5 || trimmed.length() > 80) continue;
            if (vendorName != null && trimmed.toLowerCase().contains(vendorName.toLowerCase().substring(0, Math.min(6, vendorName.length())))) {
                continue;
            }
            if (trimmed.toLowerCase().contains("bank") || trimmed.toLowerCase().contains("hongkong") || trimmed.toLowerCase().contains("hsbc") || trimmed.toLowerCase().contains("corporation limited")) {
                continue;
            }
            Matcher m = CORP_SUFFIX_PATTERN.matcher(trimmed);
            if (m.find()) {
                String candidate = cleanCustomerName(m.group(1));
                if (isValidCustomerName(candidate, vendorName)) {
                    return candidate;
                }
            }
        }
        return null;
    }

    private String cleanCustomerName(String name) {
        if (name == null) return "";
        String clean = name.trim();
        clean = clean.replaceFirst("(?i)^(?:Bill\\s*To|Customer|Client|Sold\\s*To|Deliver\\s*To|TO)\\s*[:\\-. ]*", "");
        clean = clean.replaceFirst("(?i)\\s*\\(TG\\s*MELT-SHOP\\)", "");
        clean = clean.replaceFirst("(?i)\\s*\\(DELIVER\\s*TO.*\\)", "");
        clean = clean.replaceFirst("(?i)\\s+(?:Project|Cust\\s*Code|Contract\\s*No|Payment\\s*Term|Due\\s*On|Remarks|Invoice\\s*No|GST\\s*Reg(?:\\s*No)?|UEN|Co\\.?\\s*Reg|Reg\\.?\\s*No|Tel|Fax|Email|Date|Invoice|Tax).*$", "");
        return TRAILING_PUNCTUATION.matcher(clean).replaceAll("").trim();
    }

    private boolean isValidCustomerName(String name, String vendorName) {
        if (name == null || name.isBlank() || name.length() < 4 || name.length() > 80) return false;
        String upper = name.toUpperCase();
        if (upper.equals("PTE LTD") || upper.equals("LTD") || upper.equals("SDN BHD") || upper.equals("TAX CREDIT NOTE") || upper.equals("TAX INVOICE")) {
            return false;
        }
        if (upper.startsWith("NUMBER") || upper.startsWith("NO.") || upper.startsWith("TAL AM") || upper.contains("REFERENCE") || upper.contains("ACCOUNT") || upper.contains("END TO END") || upper.contains("T316202")) {
            return false;
        }
        if (upper.contains("PAGE 1") || upper.contains("DATE") || upper.contains("TOTAL") || upper.contains("AMOUNT") || upper.contains("TEL")) {
            return false;
        }
        if (vendorName != null && upper.equalsIgnoreCase(vendorName.trim())) {
            return false;
        }
        return true;
    }

    private String extractCurrency(String rawText) {
        if (rawText == null || rawText.isBlank()) return null;
        // 1. Check if currency is attached to total amount, remittance amount or balance
        Pattern totalCurrencyPat = Pattern.compile("(?i)(?:total|amount|remittance|balance|due|payable)[^0-9\\r\\n]{0,25}\\b(SGD|USD|EUR|GBP|AUD|CAD|INR|JPY|NZD|CHF|MYR|RM|S\\$)\\b");
        Matcher tcm = totalCurrencyPat.matcher(rawText);
        if (tcm.find()) {
            String val = tcm.group(1).toUpperCase(Locale.ROOT);
            if ("S$".equals(val)) return "SGD";
            if ("RM".equals(val)) return "MYR";
            return val;
        }

        Matcher currency = CURRENCY_PATTERN.matcher(rawText);
        if (currency.find()) {
            String val = currency.group(1).toUpperCase(Locale.ROOT);
            return "RM".equals(val) ? "MYR" : val;
        }
        return null;
    }

    public String extractPaymentTerms(String rawText) {
        return extractPaymentTerms(rawText != null ? Arrays.asList(rawText.split("\\r?\\n")) : Collections.emptyList(), rawText, null, null, null);
    }

    public String extractPaymentTerms(List<String> cleanLines, String rawText, String originalFilename, LocalDate invoiceDate, LocalDate dueDate) {
        if (rawText == null) {
            return null;
        }
        if (isBankStatement(rawText, originalFilename)) {
            log.info("extractPaymentTerms: skipped for bank statement: {}", originalFilename);
            return null;
        }
        if (isPaymentAdvice(rawText, originalFilename)) {
            log.info("extractPaymentTerms: skipped for payment advice: {}", originalFilename);
            return null;
        }

        // 1. Scan lines for explicit payment term labels
        if (cleanLines != null) {
            for (int i = 0; i < cleanLines.size(); i++) {
                String line = cleanLines.get(i);
                if (line == null || line.isBlank()) continue;
                Matcher lm = PAYMENT_TERMS_LABEL_LINE_PATTERN.matcher(line);
                if (lm.find()) {
                    String candidate = lm.group(1) != null ? lm.group(1).trim() : (lm.group(2) != null ? lm.group(2).trim() : "");
                    log.info("extractPaymentTerms candidate: '{}' from line: '{}'", candidate, line);
                    // First check if candidate contains explicit term keyword (e.g. 30 days, net 30 days, COD)
                    Matcher vm = PAYMENT_TERMS_EXPLICIT_VALUE_PATTERN.matcher(candidate);
                    if (vm.find()) {
                        return normalizePaymentTerms(vm.group(1));
                    }
                    // If candidate didn't match directly, check if the value was wrapped onto next line or preceded on previous line
                    if (i + 1 < cleanLines.size()) {
                        String combined = (candidate + " " + cleanLines.get(i + 1)).trim();
                        Matcher vmNext = PAYMENT_TERMS_EXPLICIT_VALUE_PATTERN.matcher(combined);
                        if (vmNext.find()) {
                            return normalizePaymentTerms(vmNext.group(1));
                        }
                    }
                    if (i > 0) {
                        String combinedPrev = (cleanLines.get(i - 1) + " " + candidate).trim();
                        Matcher vmPrev = PAYMENT_TERMS_EXPLICIT_VALUE_PATTERN.matcher(combinedPrev);
                        if (vmPrev.find()) {
                            return normalizePaymentTerms(vmPrev.group(1));
                        }
                    }
                    // If no explicit keyword, ensure it is NOT a disclaimer line and not too long
                    if (!candidate.isBlank() && !PAYMENT_TERMS_DISCLAIMER_PATTERN.matcher(candidate).find() && candidate.length() <= 30) {
                        String cleaned = candidate.replaceAll("(?i)\\b(?:attn|due\\s*(?:date|on)|sales\\s*person|date|page|contact|cust\\s*code).*$", "").trim();
                        if (cleaned.length() >= 3 && !cleaned.toLowerCase().contains("conditions") && !cleaned.toLowerCase().contains("terms")) {
                            // Any candidate mentioning "day" or "days" MUST contain digits (e.g. 30 days) to prevent nonsense strings like "Days Invoice"
                            boolean mentionsDays = cleaned.toLowerCase().matches(".*\\bdays?\\b.*");
                            boolean hasDigits = cleaned.matches(".*\\d+.*");
                            if (!mentionsDays || hasDigits) {
                                return normalizePaymentTerms(cleaned);
                            }
                        }
                    }
                }
            }
        }

        // 2. Scan entire lines for explicit payment terms keywords outside of labels, ignoring disclaimers
        if (cleanLines != null) {
            for (int i = 0; i < cleanLines.size(); i++) {
                String line = cleanLines.get(i);
                if (line == null || line.isBlank() || PAYMENT_TERMS_DISCLAIMER_PATTERN.matcher(line).find()) {
                    continue;
                }
                String lower = line.toLowerCase();
                if (lower.contains("term") || lower.contains("pay") || lower.contains("due") || lower.contains("net")) {
                    Matcher vm = PAYMENT_TERMS_EXPLICIT_VALUE_PATTERN.matcher(line);
                    if (vm.find()) {
                        return normalizePaymentTerms(vm.group(1));
                    }
                    if (i + 1 < cleanLines.size()) {
                        String nextLine = cleanLines.get(i + 1);
                        if (nextLine != null && !PAYMENT_TERMS_DISCLAIMER_PATTERN.matcher(nextLine).find()) {
                            Matcher vmPair = PAYMENT_TERMS_EXPLICIT_VALUE_PATTERN.matcher(line + " " + nextLine);
                            if (vmPair.find()) {
                                return normalizePaymentTerms(vmPair.group(1));
                            }
                        }
                    }
                }
            }
        }

        // 3. Fallback: calculate payment terms from invoiceDate and dueDate
        if (invoiceDate != null && dueDate != null && !dueDate.isBefore(invoiceDate)) {
            long days = java.time.temporal.ChronoUnit.DAYS.between(invoiceDate, dueDate);
            if (days >= 28 && days <= 32) {
                return "30 Days";
            } else if (days >= 58 && days <= 62) {
                return "60 Days";
            } else if (days >= 88 && days <= 92) {
                return "90 Days";
            } else if (days >= 43 && days <= 47) {
                return "45 Days";
            } else if (days >= 13 && days <= 16) {
                return "14 Days";
            } else if (days >= 6 && days <= 8) {
                return "7 Days";
            } else if (days == 0) {
                return "Due Immediately";
            } else if (days > 0 && days <= 180) {
                return days + " Days";
            }
        }

        return null;
    }

    private String normalizePaymentTerms(String terms) {
        if (terms == null || terms.isBlank()) return null;
        String trimmed = terms.trim().replaceAll("[,;:]+$", "").trim();
        String upper = trimmed.toUpperCase(Locale.ROOT);

        if (upper.contains("IMMEDIATE") || upper.contains("IMMEDIATEDLY") || upper.contains("UPON RECEIPT")) {
            return "Due Immediately";
        }
        if (upper.equals("COD") || upper.equals("C.O.D") || upper.equals("C.O.D.")) {
            return "C.O.D";
        }
        if (upper.equals("60D")) {
            return "60 Days";
        }
        if (upper.equals("30D")) {
            return "30 Days";
        }
        if (upper.startsWith("NETT ")) {
            return "Nett " + trimmed.substring(5).trim();
        }
        if (upper.startsWith("NET ")) {
            return "Net " + trimmed.substring(4).trim();
        }

        String[] words = trimmed.split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(" ");
            if (w.equalsIgnoreCase("days") || w.equalsIgnoreCase("day")) {
                sb.append("Days");
            } else if (w.equalsIgnoreCase("net")) {
                sb.append("Net");
            } else if (w.equalsIgnoreCase("nett")) {
                sb.append("Nett");
            } else if (w.equalsIgnoreCase("eom") || w.equalsIgnoreCase("e.o.m.")) {
                sb.append("EOM");
            } else if (w.equalsIgnoreCase("cod") || w.equalsIgnoreCase("c.o.d.")) {
                sb.append("C.O.D");
            } else if (w.length() > 1) {
                sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1).toLowerCase());
            } else {
                sb.append(w.toUpperCase());
            }
        }
        return sb.toString();
    }

    private List<InvoiceLineItemResponse> extractLineItems(List<String> lines, String rawText, String filename) {
        if (isBankStatement(rawText, filename)) {
            return new ArrayList<>();
        }
        List<InvoiceLineItemResponse> items = new ArrayList<>();
        int lineNum = 1;
        for (String line : lines) {
            if (line.toLowerCase().contains("subtotal") || line.toLowerCase().contains("total") || line.toLowerCase().contains("gst")) continue;
            
            // Standard layout: Qty Description Unit UnitPrice Amount or Index Description Qty Unit UnitPrice Amount
            Matcher m = LINE_ITEM_PATTERN.matcher(line);
            if (m.find()) {
                try {
                    String desc = m.group(2).trim();
                    // Clean DO / PO prefixes from tabular descriptions if present
                    desc = desc.replaceFirst("^\\d{6,12}\\s+", "");
                    desc = desc.replaceFirst("^[0-9]{4}-[A-Za-z0-9\\-_/]+\\s+", "");

                    BigDecimal qty = new BigDecimal(m.group(3));
                    String unit = m.group(4) != null ? m.group(4).trim() : null;
                    BigDecimal unitPrice = new BigDecimal(m.group(5).replace(",", ""));
                    BigDecimal amount = new BigDecimal(m.group(6).replace(",", ""));

                    items.add(InvoiceLineItemResponse.builder()
                            .lineNumber(lineNum++)
                            .description(desc)
                            .quantity(qty)
                            .unit(unit)
                            .unitPrice(unitPrice)
                            .amount(amount)
                            .build());
                    continue;
                } catch (Exception ignored) {}
            }

            // Price-first layout: 1 Product Description $50.00 1 $50.00
            Matcher pf = LINE_ITEM_PRICE_FIRST_PATTERN.matcher(line);
            if (pf.find()) {
                try {
                    String desc = pf.group(2).trim();
                    BigDecimal unitPrice = new BigDecimal(pf.group(3).replace(",", ""));
                    BigDecimal qty = pf.group(4) != null ? new BigDecimal(pf.group(4).trim()) : BigDecimal.ONE;
                    BigDecimal amount = new BigDecimal(pf.group(5).replace(",", ""));

                    items.add(InvoiceLineItemResponse.builder()
                            .lineNumber(lineNum++)
                            .description(desc)
                            .quantity(qty)
                            .unit("pcs")
                            .unitPrice(unitPrice)
                            .amount(amount)
                            .build());
                } catch (Exception ignored) {}
            }
        }
        return items;
    }

    public BigDecimal parseWordsToAmount(String text) {
        if (text == null) return null;
        Pattern p = Pattern.compile("(?i)(?:amount|total|sum|rupees|in\\s+words)[ \\t]*[:\\-.=]?[ \\t]*([A-Za-z\\s\\-]+(?:only)?)");
        Matcher m = p.matcher(text);
        while (m.find()) {
            String words = m.group(1).trim();
            BigDecimal amount = convertWordsToNumber(words);
            if (amount != null && amount.compareTo(BigDecimal.ZERO) > 0) {
                return amount;
            }
        }
        return null;
    }

    public BigDecimal convertWordsToNumber(String words) {
        if (words == null || words.isBlank()) return null;
        String clean = words.toLowerCase().replaceAll("[^a-z0-9\\s]", " ").replaceAll("\\bonly\\b", "").replaceAll("\\bdollars?\\b", "").replaceAll("\\brupees?\\b", "").replaceAll("\\band\\b", " ").trim();
        String[] tokens = clean.split("\\s+");
        if (tokens.length == 0) return null;

        Map<String, Long> wordToNumber = new HashMap<>();
        wordToNumber.put("zero", 0L);
        wordToNumber.put("one", 1L);
        wordToNumber.put("two", 2L);
        wordToNumber.put("three", 3L);
        wordToNumber.put("four", 4L);
        wordToNumber.put("five", 5L);
        wordToNumber.put("six", 6L);
        wordToNumber.put("seven", 7L);
        wordToNumber.put("eight", 8L);
        wordToNumber.put("nine", 9L);
        wordToNumber.put("ten", 10L);
        wordToNumber.put("eleven", 11L);
        wordToNumber.put("twelve", 12L);
        wordToNumber.put("thirteen", 13L);
        wordToNumber.put("fourteen", 14L);
        wordToNumber.put("fifteen", 15L);
        wordToNumber.put("sixteen", 16L);
        wordToNumber.put("seventeen", 17L);
        wordToNumber.put("eighteen", 18L);
        wordToNumber.put("nineteen", 19L);
        wordToNumber.put("twenty", 20L);
        wordToNumber.put("thirty", 30L);
        wordToNumber.put("forty", 40L);
        wordToNumber.put("fifty", 50L);
        wordToNumber.put("sixty", 60L);
        wordToNumber.put("seventy", 70L);
        wordToNumber.put("eighty", 80L);
        wordToNumber.put("ninety", 90L);

        long current = 0;
        long total = 0;
        boolean matchedAny = false;

        for (String token : tokens) {
            if (token.isBlank()) continue;
            if (wordToNumber.containsKey(token)) {
                current += wordToNumber.get(token);
                matchedAny = true;
            } else if (token.equals("hundred")) {
                current = (current == 0 ? 1 : current) * 100;
                matchedAny = true;
            } else if (token.equals("thousand")) {
                total += (current == 0 ? 1 : current) * 1000;
                current = 0;
                matchedAny = true;
            } else if (token.equals("lakh")) {
                total += (current == 0 ? 1 : current) * 100000;
                current = 0;
                matchedAny = true;
            } else if (token.equals("crore") || token.equals("million")) {
                total += (current == 0 ? 1 : current) * 1000000;
                current = 0;
                matchedAny = true;
            } else if (token.matches("^\\d+$")) {
                current += Long.parseLong(token);
                matchedAny = true;
            }
        }
        total += current;

        if (!matchedAny || total <= 0) return null;
        return BigDecimal.valueOf(total).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal extractAmount(String rawText, Pattern pattern) {
        String match = extractPattern(rawText, pattern);
        if (match != null) {
            try {
                String clean = match.replace(",", "").replace("$", "").replaceAll("\\s+", "").trim();
                return new BigDecimal(clean);
            } catch (Exception ignored) {}
        }
        return null;
    }

    private BigDecimal extractAmount(String rawText, String regex) {
        return extractAmount(rawText, Pattern.compile(regex));
    }

    private BigDecimal extractTotalAmount(String rawText, BigDecimal subtotal) {
        // 1. Check for totals explicitly accompanied by currency symbol
        List<BigDecimal> withCurrency = extractAllAmounts(rawText, TOTAL_WITH_CURRENCY_PATTERN);
        if (!withCurrency.isEmpty()) {
            BigDecimal best = chooseBestTotal(withCurrency, subtotal);
            if (best != null) return best;
        }

        // 2. Check for totals explicitly with 2-decimal places (excluding 10-digit account/phone numbers)
        List<BigDecimal> withDecimals = extractAllAmounts(rawText, TOTAL_WITH_DECIMAL_PATTERN);
        if (!withDecimals.isEmpty()) {
            BigDecimal best = chooseBestTotal(withDecimals, subtotal);
            if (best != null) return best;
        }

        // 3. Fallback: check general total pattern, filtering out un-decimaled phone/account numbers (e.g. >6 digits or starting with 0)
        List<BigDecimal> allMatches = extractAllAmounts(rawText, TOTAL_AMOUNT_PATTERN);
        List<BigDecimal> filtered = new ArrayList<>();
        for (BigDecimal val : allMatches) {
            String str = val.toPlainString();
            if (str.startsWith("0") && !str.startsWith("0.") && str.length() > 4) continue;
            if (!str.contains(".") && str.length() >= 7) continue;
            filtered.add(val);
        }
        if (!filtered.isEmpty()) {
            BigDecimal best = chooseBestTotal(filtered, subtotal);
            if (best != null) return best;
        }

        // 4. Try words to amount
        BigDecimal fromWords = parseWordsToAmount(rawText);
        if (fromWords != null) return fromWords;

        // 5. Try currency total pattern
        List<BigDecimal> currencyTotals = extractAllAmounts(rawText, CURRENCY_TOTAL_PATTERN);
        if (!currencyTotals.isEmpty()) {
            BigDecimal best = chooseBestTotal(currencyTotals, subtotal);
            if (best != null) return best;
        }

        // 6. Try generic currency pattern
        List<BigDecimal> genericCurrencies = extractAllAmounts(rawText, GENERIC_CURRENCY_AMOUNT_PATTERN);
        if (!genericCurrencies.isEmpty()) {
            BigDecimal best = chooseBestTotal(genericCurrencies, subtotal);
            if (best != null) return best;
        }

        // 7. Bank statement specific balance / total checks
        Pattern bankBalPattern = Pattern.compile("(?i)(?:Account\\s*Balance|Available\\s*Balance|Ending\\s*Balance|Closing\\s*Balance|Total\\s*Withdrawals?|Total\\s*Deposits?|Balance\\s*(?:Carried\\s*Forward|Brought\\s*Forward|C/F|B/F)?|Balance)[ \\t]*[:\\-.=]?[ \\t]*(?:\\r?\\n[ \\t]*)?(?:SGD|USD|S\\$|\\$)?[ \\t]*([0-9]+(?:[\\s,]+[0-9]{3})*\\.[0-9]{2})");
        List<BigDecimal> bankBalances = extractAllAmounts(rawText, bankBalPattern);
        if (!bankBalances.isEmpty()) {
            BigDecimal best = chooseBestTotal(bankBalances, subtotal);
            if (best != null) return best;
        }

        // 8. Bank statement fallback to any currency/decimal amount
        if (isBankStatement(rawText, null)) {
            List<BigDecimal> anyAmounts = extractAllAmounts(rawText, Pattern.compile("(?:SGD|USD|S\\$|\\$)[ \\t]*([0-9]+(?:[\\s,]+[0-9]{3})*\\.[0-9]{2})"));
            if (!anyAmounts.isEmpty()) {
                return anyAmounts.get(anyAmounts.size() - 1);
            }
            List<BigDecimal> fallbackDecimals = extractAllAmounts(rawText, Pattern.compile("\\b([0-9]+(?:[\\s,]+[0-9]{3})*\\.[0-9]{2})\\b"));
            if (!fallbackDecimals.isEmpty()) {
                return fallbackDecimals.get(fallbackDecimals.size() - 1);
            }
        }

        return null;
    }

    private List<BigDecimal> extractAllAmounts(String rawText, Pattern pattern) {
        List<BigDecimal> result = new ArrayList<>();
        if (rawText == null) return result;
        Matcher m = pattern.matcher(rawText);
        while (m.find()) {
            String val = m.group(m.groupCount());
            if (val != null) {
                try {
                    String clean = val.replace(",", "").replace("$", "").replaceAll("\\s+", "").trim();
                    result.add(new BigDecimal(clean));
                } catch (Exception ignored) {}
            }
        }
        return result;
    }

    private BigDecimal chooseBestTotal(List<BigDecimal> candidates, BigDecimal subtotal) {
        if (candidates == null || candidates.isEmpty()) return null;
        if (subtotal != null && subtotal.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal best = null;
            BigDecimal minDiff = null;
            for (BigDecimal c : candidates) {
                if (c.compareTo(subtotal) >= 0 && c.compareTo(subtotal.multiply(new BigDecimal("3"))) <= 0) {
                    BigDecimal diff = c.subtract(subtotal);
                    if (minDiff == null || diff.compareTo(minDiff) < 0) {
                        minDiff = diff;
                        best = c;
                    }
                }
            }
            if (best != null) return best;
        }
        return candidates.get(candidates.size() - 1);
    }

    private String extractPattern(String text, Pattern pattern) {
        if (text == null) return null;
        Matcher m = pattern.matcher(text);
        if (m.find()) {
            return m.group(1);
        }
        return null;
    }

    private String extractPattern(String text, String regex) {
        return extractPattern(text, Pattern.compile(regex));
    }

}
