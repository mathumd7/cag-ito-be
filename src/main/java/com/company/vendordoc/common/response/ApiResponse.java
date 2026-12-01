package com.company.vendordoc.common.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Page;

import java.util.List;

/**
 * Enterprise standard API response envelope.
 *
 * Success format:
 * {
 *   "data": ...,
 *   "meta": { ... }
 * }
 *
 * Error format:
 * {
 *   "error": {
 *     "code": "...",
 *     "message": "...",
 *     "details": [...],
 *     "traceId": "..."
 *   }
 * }
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiResponse<T> {

    private T data;
    private ApiMeta meta;
    private ApiError error;

    public static <T> ApiResponse<T> success(T data) {
        return ApiResponse.<T>builder()
                .data(data)
                .build();
    }

    public static <T> ApiResponse<T> success(T data, ApiMeta meta) {
        return ApiResponse.<T>builder()
                .data(data)
                .meta(meta)
                .build();
    }

    public static <T> ApiResponse<List<T>> success(Page<T> page, String traceId) {
        return ApiResponse.<List<T>>builder()
                .data(page.getContent())
                .meta(ApiMeta.fromPage(page, traceId))
                .build();
    }

    public static <T> ApiResponse<T> error(ApiError error) {
        return ApiResponse.<T>builder()
                .error(error)
                .build();
    }

    public static <T> ApiResponse<T> error(String code, String message, String traceId) {
        return ApiResponse.<T>builder()
                .error(ApiError.builder()
                        .code(code)
                        .message(message)
                        .traceId(traceId)
                        .build())
                .build();
    }
}
