package com.company.vendordoc.invoice.dto.response;

import com.company.vendordoc.invoice.entity.ValidationResult;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ValidationResultResponse {

    private UUID id;
    private String ruleCode;
    private String fieldName;
    private String status;
    private String severity;
    private String message;
    private String details;

    public static ValidationResultResponse fromEntity(ValidationResult result) {
        return ValidationResultResponse.builder()
                .id(result.getId())
                .ruleCode(result.getRuleCode())
                .fieldName(result.getFieldName())
                .status(result.getStatus())
                .severity(result.getSeverity())
                .message(result.getMessage())
                .details(result.getDetails())
                .build();
    }
}
