package com.company.vendordoc.email.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmailDto {

    private String id;
    private String sender;
    private String senderName;
    private String recipient;
    private String subject;
    private String receivedDate;
    private String bodyPreview;
    @Builder.Default
    private List<EmailAttachmentDto> attachments = new ArrayList<>();
    private String processingStatus;
    private String invoiceNumber;
    private String vendorName;
    private Boolean isRead;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EmailAttachmentDto {
        private String id;
        private String filename;
        private String fileType;
        private String size;
        private String processingStatus;
        private String extractedInvoiceId;
        private String url;
        private String extractedDate;
    }
}
