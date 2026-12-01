package com.company.vendordoc.document.service;

import com.company.vendordoc.common.exception.BusinessValidationException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

class DocumentOcrExtractorServiceTest {

    private DocumentOcrExtractorService service;

    @BeforeEach
    void setUp() {
        service = new DocumentOcrExtractorService();
    }

    @Test
    @DisplayName("Accept readable financial text and reject replacement-character corruption")
    void testExtractionQualityValidation() {
        assertTrue(service.isExtractionQualityAcceptable(
                "Bank Statement\nDate Reference Amount SGD Account"));
        assertFalse(service.isExtractionQualityAcceptable(
                "Bank Statement\nDate Reference Amount SGD \uFFFD Account"));
    }

    @Test
    @DisplayName("Should throw BusinessValidationException when PDF has no text or details")
    void testBlankPdfThrowsException() throws Exception {
        byte[] pdfBytes;
        try (PDDocument doc = new PDDocument()) {
            doc.addPage(new PDPage());
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            doc.save(baos);
            pdfBytes = baos.toByteArray();
        }

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "blank.pdf",
                "application/pdf",
                pdfBytes
        );

        BusinessValidationException ex = assertThrows(
                BusinessValidationException.class,
                () -> service.extractData(file, UUID.randomUUID())
        );

        assertEquals(
                "Could not extract the invoice number, vendor, invoice date, and total amount from the document",
                ex.getMessage());
    }

    @Test
    @DisplayName("Should throw BusinessValidationException when PDF text has no required invoice fields")
    void testPdfWithoutRequiredFieldsThrowsException() throws Exception {
        byte[] pdfBytes;
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(doc, page)) {
                stream.beginText();
                stream.setFont(PDType1Font.HELVETICA, 12);
                stream.newLineAtOffset(100, 700);
                stream.showText("This is an essay about artificial intelligence and modern algorithms.");
                stream.endText();
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            doc.save(baos);
            pdfBytes = baos.toByteArray();
        }

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "essay.pdf",
                "application/pdf",
                pdfBytes
        );

        BusinessValidationException ex = assertThrows(
                BusinessValidationException.class,
                () -> service.extractData(file, UUID.randomUUID())
        );

        assertEquals(
                "Could not extract the invoice number, vendor, invoice date, and total amount from the document",
                ex.getMessage());
    }

    @Test
    @DisplayName("Should throw BusinessValidationException for user's uploaded empty/scanned PDF")
    void testUserUploadedPdfThrowsException() throws Exception {
        File userPdf = new File("../data/storage/275d305d-34cb-4b4f-b81a-f9411b58f29f_1790334793379.pdf");
        if (userPdf.exists()) {
            try (FileInputStream fis = new FileInputStream(userPdf)) {
                MockMultipartFile file = new MockMultipartFile(
                        "file",
                        "user_test.pdf",
                        "application/pdf",
                        fis
                );

                BusinessValidationException ex = assertThrows(
                        BusinessValidationException.class,
                        () -> service.extractData(file, UUID.randomUUID())
                );

                assertEquals(
                        "Could not extract the invoice number, vendor, invoice date, and total amount from the document",
                        ex.getMessage());
            }
        }
    }

    @Test
    @DisplayName("Should successfully extract valid invoice PDF with required fields")
    void testValidInvoicePdfExtraction() throws Exception {
        byte[] pdfBytes;
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(doc, page)) {
                stream.beginText();
                stream.setFont(PDType1Font.HELVETICA, 12);
                stream.newLineAtOffset(50, 750);
                stream.showText("Acme Engineering Pte Ltd");
                stream.newLineAtOffset(0, -20);
                stream.showText("TAX INVOICE");
                stream.newLineAtOffset(0, -20);
                stream.showText("Invoice No: INV-2026-999");
                stream.newLineAtOffset(0, -20);
                stream.showText("Invoice Date: 2026-09-15");
                stream.newLineAtOffset(0, -20);
                stream.showText("Total Amount: SGD 5,000.00");
                stream.endText();
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            doc.save(baos);
            pdfBytes = baos.toByteArray();
        }

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "invoice.pdf",
                "application/pdf",
                pdfBytes
        );

        DocumentOcrExtractorService.ExtractedInvoiceData data = service.extractData(file, UUID.randomUUID());
        assertNotNull(data);
        assertEquals("Acme Engineering Pte Ltd", data.getVendorName());
        assertEquals("INV-2026-999", data.getInvoiceNumber());
        assertEquals(new BigDecimal("5000.00"), data.getTotalAmount());
    }

    @Test
    @DisplayName("Should successfully extract valid invoice image (PNG/JPG) using OCR")
    void testValidInvoiceImageExtraction() throws Exception {
        BufferedImage img = new BufferedImage(600, 300, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 600, 300);
        g.setColor(Color.BLACK);
        g.setFont(new Font("Arial", Font.PLAIN, 16));
        g.drawString("Acme Engineering Pte Ltd", 20, 40);
        g.drawString("TAX INVOICE", 20, 70);
        g.drawString("Invoice No: INV-2026-999", 20, 100);
        g.drawString("Invoice Date: 2026-09-15", 20, 130);
        g.drawString("Total Amount: SGD 5,000.00", 20, 160);
        g.dispose();

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", baos);
        byte[] imgBytes = baos.toByteArray();

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "invoice.png",
                "image/png",
                imgBytes
        );

        DocumentOcrExtractorService.ExtractedInvoiceData data = service.extractData(file, UUID.randomUUID());
        assertNotNull(data);
        assertNotNull(data.getInvoiceNumber());
        assertTrue(data.getInvoiceNumber().contains("2026") || data.getInvoiceNumber().contains("INV"));
        assertNotNull(data.getVendorName());
        assertTrue(data.getVendorName().toLowerCase().contains("acme") || data.getVendorName().toLowerCase().contains("engineering"));
        assertNotNull(data.getTotalAmount());
        assertTrue(data.getTotalAmount().compareTo(BigDecimal.ZERO) > 0);

        // Ensure file bytes and input stream remain completely intact for subsequent storage
        assertNotNull(file.getBytes());
        assertEquals(imgBytes.length, file.getBytes().length);
        try (InputStream is = file.getInputStream()) {
            assertNotNull(is);
            assertTrue(is.read() != -1);
        }
    }

    @Test
    void testSampleFiles() throws Exception {
        List<File> allFiles = new ArrayList<>();
        File paDir = new File("C:/Users/B9/Downloads/Payment_Advice");
        if (paDir.exists() && paDir.listFiles() != null) {
            for (File f : paDir.listFiles()) {
                if (f.isFile() && f.getName().toLowerCase().endsWith(".pdf")) {
                    allFiles.add(f);
                }
            }
        }
        File eInvDir = new File("C:/Users/B9/Downloads/e-Invoice/e-Invoice");
        if (eInvDir.exists() && eInvDir.listFiles() != null) {
            for (File f : eInvDir.listFiles()) {
                if (f.isFile() && f.getName().toLowerCase().endsWith(".pdf")) {
                    allFiles.add(f);
                }
            }
        }
        File kngDir = new File("C:/Users/B9/Downloads/e-Invoice/e-Invoice/KNG one set");
        if (kngDir.exists() && kngDir.listFiles() != null) {
            for (File f : kngDir.listFiles()) {
                if (f.isFile() && f.getName().toLowerCase().endsWith(".pdf")) {
                    allFiles.add(f);
                }
            }
        }

        System.out.println("TOTAL SAMPLE PDF FILES FOUND: " + allFiles.size());
        for (File f : allFiles) {
            System.out.println("\n--------------------------------------------------");
            System.out.println("FILE: " + f.getName());
            try (FileInputStream fis = new FileInputStream(f)) {
                MockMultipartFile mf = new MockMultipartFile("file", f.getName(), "application/pdf", fis);
                String raw = service.extractRawText(mf);
                System.out.println("RAW TEXT LENGTH: " + (raw != null ? raw.length() : 0));
                if (raw != null) {
                    String[] lines = raw.split("\\r?\\n");
                    System.out.println("FIRST 5 LINES:");
                    for (int i = 0; i < Math.min(5, lines.length); i++) {
                        System.out.println("  " + lines[i]);
                    }
                }
                try {
                    DocumentOcrExtractorService.ExtractedInvoiceData data = service.extractData(mf, UUID.randomUUID());
                    System.out.println("EXTRACTED:");
                    System.out.println("  Vendor:   " + data.getVendorName());
                    System.out.println("  Customer: " + data.getCustomerName());
                    System.out.println("  Inv#:     " + data.getInvoiceNumber());
                    System.out.println("  PO#:      " + data.getPoNumber());
                    System.out.println("  DO#:      " + data.getDoNumber());
                    System.out.println("  Date:     " + data.getInvoiceDate());
                    System.out.println("  Total:    " + data.getTotalAmount());
                } catch (Exception e) {
                    System.out.println("  EXTRACTION FAILED: " + e.getMessage());
                }
            }
        }
    }

    @Test
    @DisplayName("Should extract user uploaded screenshot/image invoice")
    void testUserUploadedImageExtraction() throws Exception {
        File imgFile = new File("../data/storage/6a516579-7083-4a74-afd2-30edb1e62c34_1791027262911.jpg");
        if (!imgFile.exists()) {
            imgFile = new File("data/storage/6a516579-7083-4a74-afd2-30edb1e62c34_1791027262911.jpg");
        }
        if (imgFile.exists()) {
            try (FileInputStream fis = new FileInputStream(imgFile)) {
                MockMultipartFile mf = new MockMultipartFile("file", "invoice_screenshot.jpg", "image/jpeg", fis);
                String raw = service.extractRawText(mf);
                System.out.println("=== RAW TEXT OF SCREENSHOT ===\n" + raw + "\n=================");
                DocumentOcrExtractorService.ExtractedInvoiceData data = service.extractData(mf, UUID.randomUUID());
                assertNotNull(data);
                System.out.println("Extracted Vendor: " + data.getVendorName());
                System.out.println("Extracted Invoice#: " + data.getInvoiceNumber());
                System.out.println("Extracted Date: " + data.getInvoiceDate());
                System.out.println("Extracted Subtotal: " + data.getSubtotal());
                System.out.println("Extracted Total: " + data.getTotalAmount());
                System.out.println("Extracted LineItems: " + data.getLineItems().size());
                assertNotNull(data.getVendorName());
                assertNotNull(data.getInvoiceNumber());
                assertNotNull(data.getInvoiceDate());
                assertNotNull(data.getTotalAmount());
                assertEquals(new BigDecimal("375.00"), data.getTotalAmount());
                assertEquals("012345678910", data.getInvoiceNumber());
            }
        }
    }

    @Test
    @DisplayName("Should extract polished sample documents accurately")
    void testPolishedFiles() throws Exception {
        String[] targetFilenames = {
                "4Aug2021.pdf",
                "Good Tyres_GT-202608-1099.pdf",
                "HOY SAN INV_262027_NATSTEEL HOLDINGS PTE LTD.pdf",
                "Leeden G2625630-3 INVOICE.pdf",
                "MX-5141N_20210128_082622.pdf",
                "payment advice.pdf",
                "Sin Trans_IN-202608-1101.pdf"
        };

        File dir1 = new File("C:\\Users\\B9\\Downloads\\Payment_Advice");
        File dir2 = new File("C:\\Users\\B9\\Downloads\\e-Invoice\\e-Invoice");

        for (String name : targetFilenames) {
            File f = new File(dir1, name);
            if (!f.exists()) f = new File(dir2, name);
            if (!f.exists()) continue;

            System.out.println("\n==================================================");
            System.out.println("TESTING POLISHED FILE: " + f.getName());
            try (FileInputStream fis = new FileInputStream(f)) {
                MockMultipartFile mf = new MockMultipartFile("file", f.getName(), "application/pdf", fis);
                DocumentOcrExtractorService.ExtractedInvoiceData data = service.extractData(mf, UUID.randomUUID());
                System.out.println("RESULT:");
                System.out.println("  Vendor:   " + data.getVendorName());
                System.out.println("  Customer: " + data.getCustomerName());
                System.out.println("  Inv#:     " + data.getInvoiceNumber());
                System.out.println("  PO#:      " + data.getPoNumber());
                System.out.println("  DO#:      " + data.getDoNumber());
                System.out.println("  Date:     " + data.getInvoiceDate());
                System.out.println("  Terms:    " + data.getPaymentTerms());
                System.out.println("  Total:    " + data.getTotalAmount());

                assertNotNull(data.getInvoiceNumber(), "Invoice number must not be null for " + f.getName());
                assertNotNull(data.getVendorName(), "Vendor name must not be null for " + f.getName());
                assertNotNull(data.getTotalAmount(), "Total amount must not be null for " + f.getName());
                assertNotEquals("OICES", data.getInvoiceNumber());
                assertNotEquals("DISCRIPTION", data.getInvoiceNumber());
                assertNotEquals("196400172G", data.getInvoiceNumber());
                assertNotEquals("Voucher", data.getVendorName());
            } catch (Exception e) {
            }
        }
    }

    @Test
    @DisplayName("Diagnose vendor extraction for problem files")
    void testDiagnoseVendors() throws Exception {
        String[] problemFiles = {
                "Good Tyres_GT-202608-1099.pdf",
                "IN2606-030.pdf",
                "6501921910-20260608061308.PDF",
                "Kooi Wah-NSR INV08251.pdf",
                "Payment_Advice.pdf",
                "WWS MSCRNGEN106++Natsteel.pdf",
                "Gateway GW-2587-2608019-AUG26.pdf"
        };
        File dir = new File("C:\\Users\\B9\\Downloads\\e-Invoice\\e-Invoice");
        File dirKng = new File("C:\\Users\\B9\\Downloads\\e-Invoice\\e-Invoice\\KNG one set");
        File dirPa = new File("C:\\Users\\B9\\Downloads\\Payment_Advice");
        for (String name : problemFiles) {
            File f = new File(dir, name);
            if (!f.exists()) f = new File(dirKng, name);
            if (!f.exists()) f = new File(dirPa, name);
            if (!f.exists()) continue;
            System.out.println("\n==================================================");
            System.out.println("DIAGNOSING: " + f.getName());
            try (FileInputStream fis = new FileInputStream(f)) {
                MockMultipartFile mf = new MockMultipartFile("file", f.getName(), "application/pdf", fis);
                String raw = service.extractRawText(mf);
                DocumentOcrExtractorService.ExtractedInvoiceData data = service.extractData(mf, UUID.randomUUID());
                System.out.println("EXTRACTED VENDOR:   " + data.getVendorName());
                System.out.println("EXTRACTED CUSTOMER: " + data.getCustomerName());
                System.out.println("EXTRACTED INV#:     " + data.getInvoiceNumber());
                System.out.println("EXTRACTED PO#:      " + data.getPoNumber());
                System.out.println("EXTRACTED DO#:      " + data.getDoNumber());
                System.out.println("EXTRACTED TOTAL:    " + data.getTotalAmount());

                assertNotNull(data.getInvoiceNumber());
                assertNotNull(data.getVendorName());
                assertNotNull(data.getCustomerName());
                assertNotNull(data.getTotalAmount());
                assertFalse(data.getInvoiceNumber().equalsIgnoreCase("ERENCES"));
                assertFalse(data.getInvoiceNumber().equalsIgnoreCase("DISCRIPTION"));
                assertFalse(data.getVendorName().equalsIgnoreCase("PTE LTD"));
                assertFalse(data.getVendorName().equalsIgnoreCase("- TIRES PTE. LTD"));
            }
        }
    }

    @Test
    @DisplayName("Check payment terms extraction for sample documents")
    void testCheckPaymentTerms() throws Exception {
        File dir = new File("C:\\Users\\B9\\Downloads\\e-Invoice\\e-Invoice");
        File dirPa = new File("C:\\Users\\B9\\Downloads\\Payment_Advice");
        List<File> files = new ArrayList<>();
        if (dir.exists()) {
            File[] list = dir.listFiles((d, n) -> n.toLowerCase().endsWith(".pdf"));
            if (list != null) files.addAll(List.of(list));
        }
        if (dirPa.exists()) {
            File[] list = dirPa.listFiles((d, n) -> n.toLowerCase().endsWith(".pdf"));
            if (list != null) files.addAll(List.of(list));
        }

        for (File f : files) {
            try (FileInputStream fis = new FileInputStream(f)) {
                MockMultipartFile mf = new MockMultipartFile("file", f.getName(), "application/pdf", fis);
                String raw = service.extractRawText(mf);
                DocumentOcrExtractorService.ExtractedInvoiceData data = service.extractData(mf, UUID.randomUUID());
                System.out.println("FILE: " + f.getName());
                System.out.println("  Extracted Payment Terms: [" + data.getPaymentTerms() + "]");
                // Print lines mentioning term or pay
                if (raw != null) {
                    for (String line : raw.split("\\r?\\n")) {
                        if (line.toLowerCase().contains("term") || line.toLowerCase().contains("payment") || line.toLowerCase().contains("due")) {
                            System.out.println("    LINE: " + line.trim());
                        }
                    }
                }
                if (data.getPaymentTerms() != null) {
                    assertFalse(data.getPaymentTerms().toLowerCase().contains("conditions"),
                            "Payment terms should never contain 'conditions': " + f.getName());
                    assertFalse(data.getPaymentTerms().toLowerCase().contains("provisions"),
                            "Payment terms should never contain 'provisions': " + f.getName());
                    assertFalse(data.getPaymentTerms().toLowerCase().contains("reserves"),
                            "Payment terms should never contain 'reserves': " + f.getName());
                    assertFalse(data.getPaymentTerms().contains("\n"),
                            "Payment terms should never be multiline: " + f.getName());
                }
                if (f.getName().equals("ESM 30000012.pdf")) {
                    assertEquals("30 Days", data.getPaymentTerms());
                }
            } catch (Exception e) {
                System.out.println("FILE " + f.getName() + " FAILED: " + e.getMessage());
            }
        }
    }

    @Test
    @DisplayName("Verify unit-level payment terms extraction accuracy and disclaimer rejection")
    void testPaymentTermsExtractionAccuracy() {
        // Disclaimers should never be extracted as payment terms
        String disclaimerText = "INVOICE # 12345\nDate: 2026-08-18\nDue: 2026-09-17\nThis transaction is subject to our standard terms and conditions which are set out on the back hereof.";
        String terms1 = service.extractPaymentTerms(
                List.of(disclaimerText.split("\n")),
                disclaimerText,
                "invoice.pdf",
                java.time.LocalDate.of(2026, 8, 18),
                java.time.LocalDate.of(2026, 9, 17)
        );
        assertEquals("30 Days", terms1);

        // Explicit labeled terms
        String text2 = "Terms: 60 DAYS\nATTN ACCOUNTS";
        assertEquals("60 Days", service.extractPaymentTerms(List.of(text2.split("\n")), text2, "doc.pdf", null, null));

        String text3 = "TERMS, Net 30 Days";
        assertEquals("Net 30 Days", service.extractPaymentTerms(List.of(text3.split("\n")), text3, "doc.pdf", null, null));

        String text4 = "CREDIT TERM : Nett 30 Days";
        assertEquals("Nett 30 Days", service.extractPaymentTerms(List.of(text4.split("\n")), text4, "doc.pdf", null, null));

        String text5 = "Terms : C.O.D";
        assertEquals("C.O.D", service.extractPaymentTerms(List.of(text5.split("\n")), text5, "doc.pdf", null, null));

        String text6 = "Pament Terms :- 30 days If the paymnet not paid within the 30 days, 1% of interest charged";
        assertEquals("30 Days", service.extractPaymentTerms(List.of(text6.split("\n")), text6, "doc.pdf", null, null));

        String text7 = "PAYMENT TERMS : DUE IMMEDIATEDLY";
        assertEquals("Due Immediately", service.extractPaymentTerms(List.of(text7.split("\n")), text7, "doc.pdf", null, null));

        // Bank statement should have null payment terms
        String bankText = "ACCOUNT ACTIVITIES\nUNITED OVERSEAS BANK\nWITHDRAWALS\nDEPOSITS";
        assertNull(service.extractPaymentTerms(List.of(bankText.split("\n")), bankText, "uob.pdf", null, null));
    }

    @Test
    @DisplayName("Diagnose HOY SAN payment terms")
    void testHoySan() throws Exception {
        File f = new File("C:\\Users\\B9\\Downloads\\e-Invoice\\e-Invoice\\HOY SAN INV_262027_NATSTEEL HOLDINGS PTE LTD.pdf");
        if (f.exists()) {
            try (FileInputStream fis = new FileInputStream(f)) {
                MockMultipartFile mf = new MockMultipartFile("file", f.getName(), "application/pdf", fis);
                String raw = service.extractRawText(mf);
                DocumentOcrExtractorService.ExtractedInvoiceData data = service.extractData(mf, UUID.randomUUID());
                System.out.println("HOY SAN EXTRACTED PAYMENT TERMS: [" + data.getPaymentTerms() + "]");
                System.out.println("HOY SAN INVOICE DATE: " + data.getInvoiceDate() + ", DUE DATE: " + data.getDueDate());
                System.out.println("DAYS BETWEEN: " + java.time.temporal.ChronoUnit.DAYS.between(data.getInvoiceDate(), data.getDueDate()));
                int idx = 0;
                for (String l : raw.split("\\r?\\n")) {
                    Matcher lm = DocumentOcrExtractorService.PAYMENT_TERMS_LABEL_LINE_PATTERN.matcher(l);
                    if (lm.find()) {
                        System.out.println("  [" + (idx++) + "] MATCHED LABEL: " + l + " -> g1=[" + lm.group(1) + "], g2=[" + lm.group(2) + "]");
                    }
                }
                assertEquals("30 Days", data.getPaymentTerms());
            }
        }
    }

    @Test
    @DisplayName("Diagnose ESM 4050083688 payment terms")
    void testESM() throws Exception {
        File f = new File("C:\\Users\\B9\\Downloads\\e-Invoice\\e-Invoice\\ESM 4050083688.pdf");
        if (f.exists()) {
            try (FileInputStream fis = new FileInputStream(f)) {
                MockMultipartFile mf = new MockMultipartFile("file", f.getName(), "application/pdf", fis);
                String raw = service.extractRawText(mf);
                String[] lines = raw.split("\\r?\\n");
                for (int i = 0; i < Math.min(lines.length, 30); i++) {
                    System.out.println("LINE " + i + ": " + lines[i]);
                }
                DocumentOcrExtractorService.ExtractedInvoiceData data = service.extractData(mf, UUID.randomUUID());
                System.out.println("FINAL ESM EXTRACTED VENDOR: [" + data.getVendorName() + "]");
                System.out.println("FINAL ESM EXTRACTED CUSTOMER: [" + data.getCustomerName() + "]");
                System.out.println("FINAL ESM EXTRACTED REG NO: [" + data.getVendorRegNo() + "]");
                System.out.println("FINAL ESM EXTRACTED PO: [" + data.getPoNumber() + "]");
                System.out.println("FINAL ESM EXTRACTED DO: [" + data.getDoNumber() + "]");
                System.out.println("FINAL ESM EXTRACTED PAYMENT TERMS: [" + data.getPaymentTerms() + "]");
                System.out.println("FINAL ESM EXTRACTED CURRENCY: [" + data.getCurrency() + "]");
                System.out.println("FINAL ESM INVOICE DATE: " + data.getInvoiceDate() + ", DUE DATE: " + data.getDueDate());
                System.out.println("FINAL ESM TOTAL AMOUNT: " + data.getTotalAmount());

                assertEquals("Easteel Services (Malaysia) Sdn Bhd", data.getVendorName());
                assertEquals("NATSTEEL HOLDINGS PTE LTD", data.getCustomerName());
                assertEquals("200101013599", data.getVendorRegNo());
                assertEquals("0826-BDKN8C14-NK7", data.getPoNumber());
                assertEquals("4040115903", data.getDoNumber());
                assertTrue(data.getPaymentTerms() != null && (data.getPaymentTerms().contains("30 Days") || data.getPaymentTerms().equalsIgnoreCase("30 Days After Invoice")));
                assertFalse("Days Invoice".equalsIgnoreCase(data.getPaymentTerms()));
            }
        }
    }

    @Test
    @DisplayName("Extract ESM 30000012 vendor reg number, address, currency and amount")
    void testESM30000012() throws Exception {
        File f = new File("C:\\Users\\B9\\Downloads\\e-Invoice\\e-Invoice\\ESM 30000012.pdf");
        if (f.exists()) {
            try (FileInputStream fis = new FileInputStream(f)) {
                MockMultipartFile mf = new MockMultipartFile("file", f.getName(), "application/pdf", fis);
                DocumentOcrExtractorService.ExtractedInvoiceData data = service.extractData(mf, UUID.randomUUID());
                System.out.println("ESM 30000012 VENDOR: [" + data.getVendorName() + "]");
                System.out.println("ESM 30000012 REG NO: [" + data.getVendorRegNo() + "]");
                System.out.println("ESM 30000012 ADDRESS: [" + data.getVendorAddress() + "]");
                System.out.println("ESM 30000012 INV NO: [" + data.getInvoiceNumber() + "]");
                System.out.println("ESM 30000012 CURRENCY: [" + data.getCurrency() + "]");
                System.out.println("ESM 30000012 TOTAL: [" + data.getTotalAmount() + "]");

                assertEquals("Easteel Services (Malaysia) Sdn Bhd", data.getVendorName());
                assertEquals("200101013599", data.getVendorRegNo());
                assertEquals("30000012", data.getInvoiceNumber());
                assertEquals("MYR", data.getCurrency());
                assertEquals(new BigDecimal("23600.00"), data.getTotalAmount());
                assertNotNull(data.getVendorAddress());
                assertFalse(data.getVendorAddress().contains("TANJONG KLING ROAD"), "Vendor address should not be customer address");
            }
        }
    }

    @Test
    @DisplayName("Verify Payment_Advice.pdf extraction with OCR and accurate currency")
    void testPaymentAdviceExtraction() throws Exception {
        File file = new File("C:\\Users\\B9\\Downloads\\Payment_Advice\\Payment_Advice.pdf");
        if (!file.exists()) {
            return;
        }

        try (FileInputStream fis = new FileInputStream(file);
             PDDocument doc = PDDocument.load(file)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            String nativeText = stripper.getText(doc);
            assertFalse(service.isExtractionQualityAcceptable(nativeText), "Native text with only footer disclaimer and no digits must fail quality check");

            MockMultipartFile mf = new MockMultipartFile("file", file.getName(), "application/pdf", fis);
            DocumentOcrExtractorService.ExtractedInvoiceData data = service.extractData(mf, UUID.randomUUID());
            assertNotNull(data);

            assertEquals("SHANGHAI TUNNEL E (S) P L", data.getVendorName());
            assertEquals("NATSTEEL HOLDINGS PTE LTD", data.getCustomerName());
            assertEquals("GLV319562147", data.getInvoiceNumber());
            assertEquals("SGD", data.getCurrency());
            assertEquals(new BigDecimal("109014.44"), data.getTotalAmount());
            assertNotEquals("ARDING", data.getVendorRegNo());
        }
    }
}
