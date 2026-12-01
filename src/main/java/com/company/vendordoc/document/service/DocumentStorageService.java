package com.company.vendordoc.document.service;

import com.company.vendordoc.common.config.DocuMatchProperties;
import com.company.vendordoc.common.exception.ErrorCode;
import com.company.vendordoc.common.exception.FileStorageException;
import com.company.vendordoc.document.entity.Document;
import com.company.vendordoc.document.repository.DocumentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentStorageService {

    private final DocuMatchProperties properties;
    private final DocumentRepository documentRepository;

    @Transactional
    public Document storeDocument(MultipartFile file, String documentType) {
        if (file.isEmpty()) {
            throw new FileStorageException(ErrorCode.INVALID_FILE, "Uploaded document file is empty");
        }

        String originalFilename = file.getOriginalFilename() != null ? file.getOriginalFilename() : "unknown.pdf";
        String contentType = file.getContentType() != null ? file.getContentType() : "application/octet-stream";

        try {
            // Calculate SHA-256 Checksum
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] fileBytes = file.getBytes();
            byte[] hash = digest.digest(fileBytes);
            String checksum = HexFormat.of().formatHex(hash);

            // Generate Storage Key
            String fileExtension = originalFilename.contains(".") ? originalFilename.substring(originalFilename.lastIndexOf(".")) : ".dat";
            String storageKey = UUID.randomUUID() + "_" + System.currentTimeMillis() + fileExtension;

            // Ensure destination directory exists
            Path storageDir = Paths.get(properties.getStorage().getBasePath()).toAbsolutePath().normalize();
            if (!Files.exists(storageDir)) {
                Files.createDirectories(storageDir);
            }

            Path targetPath = storageDir.resolve(storageKey);
            Files.write(targetPath, fileBytes);

            // Create and persist Document metadata entity
            Document document = Document.builder()
                    .originalFilename(originalFilename)
                    .contentType(contentType)
                    .fileSize(file.getSize())
                    .storageKey(storageKey)
                    .checksum(checksum)
                    .documentType(documentType != null ? documentType : "INVOICE")
                    .storageStatus("STORED")
                    .build();

            return documentRepository.save(document);

        } catch (IOException e) {
            log.error("Failed to store file {}", originalFilename, e);
            throw new FileStorageException("Could not write file to storage path", e);
        } catch (Exception e) {
            log.error("File processing error", e);
            throw new FileStorageException("File upload failed", e);
        }
    }

    public byte[] loadDocumentContent(Document document) {
        try {
            Path storageDir = Paths.get(properties.getStorage().getBasePath()).toAbsolutePath().normalize();
            Path filePath = storageDir.resolve(document.getStorageKey());
            if (!Files.exists(filePath)) {
                filePath = Paths.get(properties.getStorage().getBasePath()).resolve(document.getStorageKey());
                if (!Files.exists(filePath)) {
                    throw new FileStorageException(ErrorCode.RESOURCE_NOT_FOUND, "Document file not found on disk");
                }
            }
            return Files.readAllBytes(filePath);
        } catch (IOException e) {
            throw new FileStorageException("Failed to read document file", e);
        }
    }
}
