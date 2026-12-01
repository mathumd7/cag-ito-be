package com.company.vendordoc.common.response;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ApiResponseTest {

    @Test
    @DisplayName("Should create success response with data")
    void testSuccessWithData() {
        String payload = "test-data";
        ApiResponse<String> response = ApiResponse.success(payload);

        assertThat(response.getData()).isEqualTo(payload);
        assertThat(response.getError()).isNull();
    }

    @Test
    @DisplayName("Should create paginated success response with correct metadata")
    void testPaginatedSuccess() {
        List<String> content = List.of("item1", "item2");
        PageImpl<String> page = new PageImpl<>(content, PageRequest.of(0, 10), 2);

        ApiResponse<List<String>> response = ApiResponse.success(page, "test-trace-123");

        assertThat(response.getData()).hasSize(2);
        assertThat(response.getMeta()).isNotNull();
        assertThat(response.getMeta().getPage()).isEqualTo(0);
        assertThat(response.getMeta().getSize()).isEqualTo(10);
        assertThat(response.getMeta().getTotalElements()).isEqualTo(2L);
        assertThat(response.getMeta().getTraceId()).isEqualTo("test-trace-123");
    }

    @Test
    @DisplayName("Should create error response with code, message and traceId")
    void testErrorResponse() {
        ApiResponse<Void> response = ApiResponse.error("INVOICE_NOT_FOUND", "Invoice missing", "trace-abc");

        assertThat(response.getData()).isNull();
        assertThat(response.getError()).isNotNull();
        assertThat(response.getError().getCode()).isEqualTo("INVOICE_NOT_FOUND");
        assertThat(response.getError().getMessage()).isEqualTo("Invoice missing");
        assertThat(response.getError().getTraceId()).isEqualTo("trace-abc");
    }
}
