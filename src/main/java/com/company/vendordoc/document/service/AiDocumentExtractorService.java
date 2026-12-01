package com.company.vendordoc.document.service;

import com.company.vendordoc.bank.entity.BankStatement;
import com.company.vendordoc.bank.entity.BankTransaction;
import com.company.vendordoc.common.config.DocuMatchProperties;
import com.company.vendordoc.invoice.dto.response.InvoiceLineItemResponse;
import com.company.vendordoc.invoice.dto.response.ValidationResultResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Enterprise AI Document Extractor Service.
 * Supports:
 * 1. AWS Bedrock Runtime (Anthropic Claude Opus / Sonnet) with native SigV4 signing
 * 2. OpenAI / OpenAI-compatible Chat Completions
 * 3. Google Gemini Native REST
 *
 * Strict Security Guardrails:
 * - Credentials read only from DocuMatchProperties / environment variables
 * - API keys and secrets are never logged, exposed in client responses, or persisted in DB
 * - Graceful fallback to local OCR parser if AI is offline or credentials not yet configured
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiDocumentExtractorService {

    private final DocuMatchProperties docuMatchProperties;
    private final ObjectMapper objectMapper;

    public boolean isAiConfigured() {
        DocuMatchProperties.Ai ai = docuMatchProperties.getAi();
        if (ai == null || !ai.isEnabled()) {
            return false;
        }
        String provider = ai.getProvider() != null ? ai.getProvider().toLowerCase().trim() : "";
        if ("bedrock".equals(provider) || "aws".equals(provider)) {
            return ai.getApiKey() != null && !ai.getApiKey().isBlank()
                    && ai.getSecretKey() != null && !ai.getSecretKey().isBlank();
        }
        return ai.getApiKey() != null && !ai.getApiKey().isBlank();
    }

    /**
     * Extracts structured Bank Transactions from raw document text using AI.
     */
    public List<BankTransaction> extractBankTransactions(String rawText, String filename, BankStatement statement) {
        if (!isAiConfigured() || rawText == null || rawText.trim().isEmpty()) {
            return Collections.emptyList();
        }

        DocuMatchProperties.Ai ai = docuMatchProperties.getAi();
        log.info("Invoking AI extraction provider '{}' (model: {}) for bank statement: {}",
                ai.getProvider(), ai.getModel(), filename);

        String systemPrompt = "You are an expert financial auditor and data extraction engine. " +
                "Extract structured bank statement transactions from the provided document text into a JSON object. " +
                "The JSON MUST have a 'transactions' array where each item has:\n" +
                "- 'reference': string (transaction reference or payment ref, e.g. TXN-101, REF-2026-001)\n" +
                "- 'transactionDate': string in ISO-8601 YYYY-MM-DD format\n" +
                "- 'amount': number (positive decimal amount)\n" +
                "- 'debit': number (if payment/outflow, positive amount, else 0)\n" +
                "- 'credit': number (if deposit/inflow, positive amount, else 0)\n" +
                "- 'currency': string (e.g. 'SGD', 'USD', 'EUR')\n" +
                "- 'counterparty': string (vendor, beneficiary, or sender entity name)\n" +
                "- 'description': string (narrative or statement line description)\n" +
                "- 'invoiceReference': string or null (if description contains an invoice number like INV-2026-001 or INV1001, extract it here)\n\n" +
                "Do not invent missing values. Use null for fields not present in the document and return every transaction supported by the text.\n" +
                "Output ONLY valid JSON. No conversational text or markdown code blocks.";

        String userPrompt = "Document Filename: " + filename + "\n\nDocument Text:\n" + rawText;

        try {
            String aiResponseJson = callAiCompletion(systemPrompt, userPrompt);
            if (aiResponseJson == null || aiResponseJson.isBlank()) {
                log.warn("AI returned empty response for bank statement: {}", filename);
                return Collections.emptyList();
            }

            return parseBankTransactionsFromJson(aiResponseJson, statement);
        } catch (Exception e) {
            log.warn("AI bank transaction extraction failed: {}. Falling back to rule-based parser.", e.getMessage());
            return Collections.emptyList();
        }
    }

    /**
     * Extracts structured Invoice data from raw document text using AI.
     */
    public DocumentOcrExtractorService.ExtractedInvoiceData extractInvoiceData(String rawText, String filename) {
        if (!isAiConfigured() || rawText == null || rawText.trim().isEmpty()) {
            return null;
        }

        DocuMatchProperties.Ai ai = docuMatchProperties.getAi();
        log.info("Invoking AI extraction provider '{}' (model: {}) for invoice: {}",
                ai.getProvider(), ai.getModel(), filename);

        String systemPrompt = "You are an expert invoice OCR and financial data extraction engine. " +
                "Extract structured invoice data from the provided document text into a JSON object with the following fields:\n" +
                "- 'invoiceNumber': string (e.g. INV-2026-001)\n" +
                "- 'invoiceDate': string in YYYY-MM-DD format\n" +
                "- 'dueDate': string in YYYY-MM-DD format\n" +
                "- 'vendorName': string (company/supplier issuing the invoice)\n" +
                "- 'vendorRegNo': string (company registration number e.g. Co. Reg. No., UEN, SSM, ROC, BRN, or Tax ID/TIN of issuing vendor)\n" +
                "- 'vendorAddress': string (supplier physical address)\n" +
                "- 'vendorEmail': string (supplier contact email)\n" +
                "- 'vendorPhone': string (supplier phone number)\n" +
                "- 'bankName': string (remittance bank name)\n" +
                "- 'bankAccountNumber': string (bank account number)\n" +
                "- 'swiftCode': string (SWIFT/BIC code)\n" +
                "- 'customerName': string (client/buyer billed)\n" +
                "- 'poNumber': string (purchase order number)\n" +
                "- 'doNumber': string (delivery order number)\n" +
                "- 'currency': string (SGD, USD, EUR, etc.)\n" +
                "- 'paymentTerms': string (e.g. 30 days)\n" +
                "- 'subtotal': number\n" +
                "- 'gst': number (tax/GST amount)\n" +
                "- 'totalAmount': number (subtotal + tax)\n" +
                "- 'lineItems': array of line items, each with:\n" +
                "    - 'lineNumber': integer\n" +
                "    - 'description': string\n" +
                "    - 'grade': string (specification or standard)\n" +
                "    - 'quantity': number\n" +
                "    - 'unit': string\n" +
                "    - 'unitPrice': number\n" +
                "    - 'amount': number\n" +
                "Use null for fields not present in the document. Do not infer tax rates, dates, identifiers, vendors, addresses, or line items.\n\n" +
                "Output ONLY valid JSON. No conversational text or markdown code blocks.";

        String userPrompt = "Document Filename: " + filename + "\n\nDocument Text:\n" + rawText;

        try {
            String aiResponseJson = callAiCompletion(systemPrompt, userPrompt);
            if (aiResponseJson == null || aiResponseJson.isBlank()) {
                log.warn("AI returned empty response for invoice: {}", filename);
                return null;
            }

            return parseInvoiceFromJson(aiResponseJson, rawText);
        } catch (Exception e) {
            log.warn("AI invoice extraction failed: {}. Falling back to rule-based parser.", e.getMessage());
            return null;
        }
    }

    /**
     * Executes the HTTP request to the configured AI provider.
     */
    private String callAiCompletion(String systemPrompt, String userPrompt) throws Exception {
        DocuMatchProperties.Ai ai = docuMatchProperties.getAi();
        String provider = ai.getProvider() != null ? ai.getProvider().toLowerCase().trim() : "bedrock";
        int timeoutSeconds = ai.getTimeoutSeconds() > 0 ? ai.getTimeoutSeconds() : 45;

        if ("bedrock".equals(provider) || "aws".equals(provider)) {
            return callBedrockRuntime(systemPrompt, userPrompt, ai, timeoutSeconds);
        } else if ("gemini".equals(provider) || "google".equals(provider)) {
            return callGemini(systemPrompt, userPrompt, ai);
        } else {
            return callOpenAi(systemPrompt, userPrompt, ai);
        }
    }

    /**
     * Invokes AWS Bedrock Runtime with native AWS SigV4 authorization.
     */
    private String callBedrockRuntime(String systemPrompt, String userPrompt, DocuMatchProperties.Ai ai, int timeoutSeconds) throws Exception {
        String accessKey = ai.getApiKey() != null ? ai.getApiKey().trim() : "";
        String secretKey = ai.getSecretKey() != null ? ai.getSecretKey().trim() : "";
        String region = ai.getRegion() != null && !ai.getRegion().isBlank() ? ai.getRegion().trim() : "us-east-1";
        String modelId = ai.getModel() != null && !ai.getModel().isBlank() ? ai.getModel().trim() : "global.anthropic.claude-opus-4-6-v1";

        String host = "bedrock-runtime." + region + ".amazonaws.com";
        String endpoint = (ai.getApiUrl() != null && !ai.getApiUrl().isBlank())
                ? ai.getApiUrl()
                : "https://" + host + "/model/" + modelId + "/invoke";

        Map<String, Object> requestBody = Map.of(
                "anthropic_version", "bedrock-2023-05-31",
                "max_tokens", 4096,
                "system", systemPrompt,
                "messages", List.of(
                        Map.of("role", "user", "content", userPrompt)
                ),
                "temperature", 0.0
        );

        String payloadJson = objectMapper.writeValueAsString(requestBody);
        byte[] payloadBytes = payloadJson.getBytes(StandardCharsets.UTF_8);

        ZonedDateTime now = ZonedDateTime.now(ZoneOffset.UTC);
        String amzDate = now.format(DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'"));
        String dateStamp = now.format(DateTimeFormatter.ofPattern("yyyyMMdd"));

        String payloadHash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(payloadBytes));

        String canonicalUri = "/model/" + modelId + "/invoke";
        String canonicalHeaders = "content-type:application/json\nhost:" + host + "\nx-amz-date:" + amzDate + "\n";
        String signedHeaders = "content-type;host;x-amz-date";

        String canonicalRequest = "POST\n" + canonicalUri + "\n\n" + canonicalHeaders + "\n" + signedHeaders + "\n" + payloadHash;
        String canonicalRequestHash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonicalRequest.getBytes(StandardCharsets.UTF_8)));

        String algorithm = "AWS4-HMAC-SHA256";
        String service = "bedrock";
        String credentialScope = dateStamp + "/" + region + "/" + service + "/aws4_request";
        String stringToSign = algorithm + "\n" + amzDate + "\n" + credentialScope + "\n" + canonicalRequestHash;

        byte[] kDate = hmacSha256(("AWS4" + secretKey).getBytes(StandardCharsets.UTF_8), dateStamp);
        byte[] kRegion = hmacSha256(kDate, region);
        byte[] kService = hmacSha256(kRegion, service);
        byte[] kSigning = hmacSha256(kService, "aws4_request");

        String signature = HexFormat.of().formatHex(hmacSha256(kSigning, stringToSign));

        String authorizationHeader = algorithm + " Credential=" + accessKey + "/" + credentialScope +
                ", SignedHeaders=" + signedHeaders + ", Signature=" + signature;

        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(timeoutSeconds))
                .build();

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(endpoint))
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .header("Content-Type", "application/json")
                .header("x-amz-date", amzDate)
                .header("Authorization", authorizationHeader)
                .POST(HttpRequest.BodyPublishers.ofByteArray(payloadBytes))
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() >= 200 && response.statusCode() < 300) {
            return extractClaudeBedrockResponse(response.body());
        } else {
            throw new RuntimeException("Bedrock returned HTTP " + response.statusCode() + ": " + response.body());
        }
    }

    private String callGemini(String systemPrompt, String userPrompt, DocuMatchProperties.Ai ai) throws Exception {
        String apiKey = ai.getApiKey() != null ? ai.getApiKey().trim() : "";
        String model = (ai.getModel() != null && !ai.getModel().isBlank()) ? ai.getModel() : "gemini-1.5-pro";
        String url = (ai.getApiUrl() != null && !ai.getApiUrl().isBlank())
                ? ai.getApiUrl()
                : "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent?key=" + apiKey;

        Map<String, Object> body = Map.of(
                "contents", List.of(
                        Map.of("role", "user", "parts", List.of(Map.of("text", systemPrompt + "\n\n" + userPrompt)))
                ),
                "generationConfig", Map.of(
                        "temperature", 0.0,
                        "responseMimeType", "application/json"
                )
        );

        RestClient restClient = RestClient.builder()
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .build();

        String response = restClient.post()
                .uri(url)
                .body(body)
                .retrieve()
                .body(String.class);

        return extractGeminiResponseContent(response);
    }

    private String callOpenAi(String systemPrompt, String userPrompt, DocuMatchProperties.Ai ai) throws Exception {
        String apiKey = ai.getApiKey() != null ? ai.getApiKey().trim() : "";
        String url = (ai.getApiUrl() != null && !ai.getApiUrl().isBlank())
                ? ai.getApiUrl()
                : "https://api.openai.com/v1/chat/completions";
        String model = (ai.getModel() != null && !ai.getModel().isBlank()) ? ai.getModel() : "gpt-4o";

        Map<String, Object> body = Map.of(
                "model", model,
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userPrompt)
                ),
                "temperature", 0.0,
                "response_format", Map.of("type", "json_object")
        );

        RestClient restClient = RestClient.builder()
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .build();

        String response = restClient.post()
                .uri(url)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .body(body)
                .retrieve()
                .body(String.class);

        return extractOpenAiResponseContent(response);
    }

    private static byte[] hmacSha256(byte[] key, String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
    }

    private String extractClaudeBedrockResponse(String rawJson) throws Exception {
        JsonNode root = objectMapper.readTree(rawJson);
        JsonNode content = root.path("content");
        if (content.isArray() && !content.isEmpty()) {
            String text = content.get(0).path("text").asText();
            return cleanJsonText(text);
        }
        return cleanJsonText(rawJson);
    }

    private String extractOpenAiResponseContent(String rawJson) throws Exception {
        JsonNode root = objectMapper.readTree(rawJson);
        JsonNode choices = root.path("choices");
        if (choices.isArray() && !choices.isEmpty()) {
            JsonNode message = choices.get(0).path("message");
            String content = message.path("content").asText();
            return cleanJsonText(content);
        }
        return cleanJsonText(rawJson);
    }

    private String extractGeminiResponseContent(String rawJson) throws Exception {
        JsonNode root = objectMapper.readTree(rawJson);
        JsonNode candidates = root.path("candidates");
        if (candidates.isArray() && !candidates.isEmpty()) {
            JsonNode parts = candidates.get(0).path("content").path("parts");
            if (parts.isArray() && !parts.isEmpty()) {
                String text = parts.get(0).path("text").asText();
                return cleanJsonText(text);
            }
        }
        return cleanJsonText(rawJson);
    }

    private String cleanJsonText(String text) {
        if (text == null) return "{}";
        String trimmed = text.trim();
        if (trimmed.startsWith("```json")) {
            trimmed = trimmed.substring(7);
        } else if (trimmed.startsWith("```")) {
            trimmed = trimmed.substring(3);
        }
        if (trimmed.endsWith("```")) {
            trimmed = trimmed.substring(0, trimmed.length() - 3);
        }
        return trimmed.trim();
    }

    private List<BankTransaction> parseBankTransactionsFromJson(String json, BankStatement statement) {
        List<BankTransaction> transactions = new ArrayList<>();
        try {
            JsonNode root = objectMapper.readTree(json);
            JsonNode txArray = root.has("transactions") ? root.path("transactions") : root;

            if (txArray.isArray()) {
                for (JsonNode node : txArray) {
                    String ref = node.path("reference").asText("");
                    LocalDate date = parseDate(node.path("transactionDate").asText(null));
                    BigDecimal amount = decimalValue(node.get("amount"));
                    BigDecimal debit = decimalValue(node.get("debit"));
                    BigDecimal credit = decimalValue(node.get("credit"));
                    if (amount == null) {
                        amount = debit != null && debit.signum() != 0 ? debit.abs()
                                : credit != null && credit.signum() != 0 ? credit.abs() : null;
                    }
                    if (date == null || amount == null || amount.signum() <= 0) {
                        log.warn("Skipping AI-extracted bank row without a valid date and positive amount");
                        continue;
                    }
                    amount = amount.abs().setScale(2, RoundingMode.HALF_UP);
                    debit = debit != null ? debit.abs().setScale(2, RoundingMode.HALF_UP) : null;
                    credit = credit != null ? credit.abs().setScale(2, RoundingMode.HALF_UP) : null;
                    String currency = node.path("currency").asText("");
                    String counterparty = node.path("counterparty").asText("");
                    String desc = node.path("description").asText("");
                    String invRef = node.hasNonNull("invoiceReference") ? node.path("invoiceReference").asText() : null;

                    transactions.add(BankTransaction.builder()
                            .statement(statement)
                            .reference(ref)
                            .transactionDate(date)
                            .amount(amount)
                            .debit(debit)
                            .credit(credit)
                            .currency(currency)
                            .counterparty(counterparty)
                            .description(desc)
                            .invoiceReference(invRef)
                            .status("Unmatched")
                            .build());
                }
            }
        } catch (Exception e) {
            log.warn("Failed to parse bank transactions from AI JSON: {}", e.getMessage());
        }
        return transactions;
    }

    private String textValue(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) return null;
        String text = value.asText().trim();
        return text.isEmpty() ? null : text;
    }

    private LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDate.parse(value.trim().substring(0, Math.min(10, value.trim().length())));
        } catch (Exception ignored) {
            return null;
        }
    }

    private BigDecimal decimalValue(JsonNode value) {
        if (value == null || value.isNull()) return null;
        String text = value.asText().replace(",", "").trim();
        if (text.isEmpty()) return null;
        try {
            return new BigDecimal(text);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private DocumentOcrExtractorService.ExtractedInvoiceData parseInvoiceFromJson(String json, String rawText) {
        try {
            JsonNode root = objectMapper.readTree(json);

            String invoiceNumber = textValue(root, "invoiceNumber");
            String vendorName = textValue(root, "vendorName");
            if (invoiceNumber == null || vendorName == null) {
                return null;
            }

            LocalDate invoiceDate = parseDate(textValue(root, "invoiceDate"));
            LocalDate dueDate = parseDate(textValue(root, "dueDate"));
            String vendorRegNo = textValue(root, "vendorRegNo");
            String vendorAddress = textValue(root, "vendorAddress");
            String vendorEmail = textValue(root, "vendorEmail");
            String vendorPhone = textValue(root, "vendorPhone");
            String bankName = textValue(root, "bankName");
            String bankAccountNumber = textValue(root, "bankAccountNumber");
            String swiftCode = textValue(root, "swiftCode");
            String customerName = textValue(root, "customerName");
            String poNumber = textValue(root, "poNumber");
            String doNumber = textValue(root, "doNumber");
            String currency = textValue(root, "currency");
            String paymentTerms = textValue(root, "paymentTerms");
            BigDecimal totalAmount = decimalValue(root.get("totalAmount"));
            BigDecimal subtotal = decimalValue(root.get("subtotal"));
            BigDecimal gst = decimalValue(root.get("gst"));
            if (invoiceDate == null || totalAmount == null || totalAmount.signum() <= 0) {
                return null;
            }
            totalAmount = totalAmount.setScale(2, RoundingMode.HALF_UP);
            if (subtotal != null) subtotal = subtotal.setScale(2, RoundingMode.HALF_UP);
            if (gst != null) gst = gst.setScale(2, RoundingMode.HALF_UP);

            List<InvoiceLineItemResponse> lineItems = new ArrayList<>();
            JsonNode itemsArray = root.path("lineItems");
            if (itemsArray.isArray() && !itemsArray.isEmpty()) {
                int lineIdx = 1;
                for (JsonNode itemNode : itemsArray) {
                    String description = textValue(itemNode, "description");
                    BigDecimal quantity = decimalValue(itemNode.get("quantity"));
                    BigDecimal unitPrice = decimalValue(itemNode.get("unitPrice"));
                    BigDecimal lineAmount = decimalValue(itemNode.get("amount"));
                    if (description == null || lineAmount == null) continue;
                    lineItems.add(InvoiceLineItemResponse.builder()
                            .lineNumber(itemNode.path("lineNumber").asInt(lineIdx++))
                            .description(description)
                            .grade(textValue(itemNode, "grade"))
                            .specification(textValue(itemNode, "specification"))
                            .quantity(quantity)
                            .unit(textValue(itemNode, "unit"))
                            .unitPrice(unitPrice)
                            .amount(lineAmount)
                            .build());
                }
            }

            List<ValidationResultResponse> validationResults = new ArrayList<>();

            return DocumentOcrExtractorService.ExtractedInvoiceData.builder()
                    .rawText(rawText)
                    .vendorName(vendorName)
                    .vendorRegNo(vendorRegNo)
                    .vendorAddress(vendorAddress)
                    .vendorEmail(vendorEmail)
                    .vendorPhone(vendorPhone)
                    .bankName(bankName)
                    .bankAccountNumber(bankAccountNumber)
                    .swiftCode(swiftCode)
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
                    .discount(decimalValue(root.get("discount")))
                    .freight(decimalValue(root.get("freight")))
                    .confidence(root.path("confidence").asDouble(0.0))
                    .lineItems(lineItems)
                    .validationResults(validationResults)
                    .build();
        } catch (Exception e) {
            log.warn("Failed to parse invoice data from AI JSON: {}", e.getMessage());
            return null;
        }
    }
}
