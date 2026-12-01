package com.company.vendordoc.email.controller;

import com.company.vendordoc.common.response.ApiResponse;
import com.company.vendordoc.email.dto.EmailDto;
import com.company.vendordoc.email.service.EmailService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/emails")
@RequiredArgsConstructor
@Tag(name = "Email Processing", description = "Endpoints for email inbox, attachment retrieval, and workflow ingestion")
public class EmailController {

    private final EmailService emailService;

    @GetMapping
    @Operation(summary = "List ingested emails with search and status filtering")
    public ResponseEntity<ApiResponse<List<EmailDto>>> getEmails(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(ApiResponse.success(emailService.getEmails(search, status)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get email details by ID")
    public ResponseEntity<ApiResponse<EmailDto>> getEmailById(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.success(emailService.getEmailById(id)));
    }

    @PostMapping("/{id}/process-attachment")
    @Operation(summary = "Trigger document OCR extraction and matching for email attachment")
    public ResponseEntity<ApiResponse<Map<String, Object>>> processAttachment(
            @PathVariable String id,
            @RequestParam(required = false) String attachmentId) {
        String attId = attachmentId != null ? attachmentId : "att-003";
        return ResponseEntity.ok(ApiResponse.success(emailService.processEmailAttachment(id, attId)));
    }
}
