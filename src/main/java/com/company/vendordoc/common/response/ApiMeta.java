package com.company.vendordoc.common.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Page;

import java.time.Instant;
import java.util.Map;

/**
 * Metadata carrier for API responses including pagination and custom metadata.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiMeta {

    private Integer page;
    private Integer size;
    private Long totalElements;
    private Integer totalPages;
    private Boolean first;
    private Boolean last;
    private String sort;
    private Instant timestamp;
    private String traceId;
    private Map<String, Object> extra;

    public static ApiMeta fromPage(Page<?> page, String traceId) {
        return ApiMeta.builder()
                .page(page.getNumber())
                .size(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .first(page.isFirst())
                .last(page.isLast())
                .sort(page.getSort().isSorted() ? page.getSort().toString() : null)
                .timestamp(Instant.now())
                .traceId(traceId)
                .build();
    }

    public static ApiMeta simple(String traceId) {
        return ApiMeta.builder()
                .timestamp(Instant.now())
                .traceId(traceId)
                .build();
    }
}
