package com.company.vendordoc.document.controller;

import com.company.vendordoc.common.exception.ResourceNotFoundException;
import com.company.vendordoc.document.entity.Document;
import com.company.vendordoc.document.repository.DocumentRepository;
import com.company.vendordoc.document.service.DocumentStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/documents")
@RequiredArgsConstructor
@Tag(name = "Document Management", description = "Endpoints for downloading and viewing document assets")
public class DocumentController {

    private final DocumentRepository documentRepository;
    private final DocumentStorageService storageService;

    @GetMapping("/{id}/file")
    @Operation(summary = "Download or stream document binary file")
    public ResponseEntity<byte[]> getDocumentFile(@PathVariable UUID id) {
        Document document = documentRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.forResource("Document", id));

        byte[] content = storageService.loadDocumentContent(document);

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(document.getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + document.getOriginalFilename() + "\"")
                .body(content);
    }
}
