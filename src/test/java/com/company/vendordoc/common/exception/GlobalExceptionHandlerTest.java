package com.company.vendordoc.common.exception;

import com.company.vendordoc.common.config.DocuMatchProperties;
import com.company.vendordoc.common.logging.CorrelationIdFilter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = GlobalExceptionHandlerTest.TestController.class)
@Import({GlobalExceptionHandlerTest.TestController.class, GlobalExceptionHandler.class, CorrelationIdFilter.class, DocuMatchProperties.class})
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Should handle ResourceNotFoundException and return 404 with standard error structure")
    void testResourceNotFoundHandling() throws Exception {
        mockMvc.perform(get("/test/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.error.message").value("Resource was not found"))
                .andExpect(jsonPath("$.error.traceId").exists());
    }

    @Test
    @DisplayName("Should handle DuplicateResourceException and return 409 Conflict")
    void testDuplicateResourceHandling() throws Exception {
        mockMvc.perform(get("/test/duplicate"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_INVOICE"))
                .andExpect(jsonPath("$.error.message").value("Duplicate invoice detected"))
                .andExpect(jsonPath("$.error.traceId").exists());
    }

    @Test
    @DisplayName("Should handle validation errors on @Valid body and return 400 with details")
    void testValidationErrorHandling() throws Exception {
        mockMvc.perform(post("/test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.details").isArray())
                .andExpect(jsonPath("$.error.details[0].field").value("name"));
    }

    @Test
    @DisplayName("Should handle BusinessValidationException and return 422 Unprocessable Entity")
    void testBusinessValidationHandling() throws Exception {
        mockMvc.perform(get("/test/validation-error"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.message").value("The PDF does not have any details"))
                .andExpect(jsonPath("$.error.traceId").exists());
    }

    @Test
    @DisplayName("Should handle InvalidStateTransitionException and return 422 Unprocessable Entity")
    void testInvalidStateTransitionHandling() throws Exception {
        mockMvc.perform(get("/test/invalid-state"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATE_TRANSITION"))
                .andExpect(jsonPath("$.error.message").value("Cannot transition state"))
                .andExpect(jsonPath("$.error.traceId").exists());
    }

    @Test
    @DisplayName("Should handle FileStorageException and return 500 Internal Server Error")
    void testFileStorageHandling() throws Exception {
        mockMvc.perform(get("/test/file-storage-error"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error.code").value("FILE_STORAGE_ERROR"))
                .andExpect(jsonPath("$.error.message").value("Disk write failed"))
                .andExpect(jsonPath("$.error.traceId").exists());
    }

    @Test
    @DisplayName("Should handle HttpRequestMethodNotSupportedException and return 405 Method Not Allowed")
    void testMethodNotAllowedHandling() throws Exception {
        mockMvc.perform(post("/test/not-found"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error.code").value("METHOD_NOT_ALLOWED"))
                .andExpect(jsonPath("$.error.traceId").exists());
    }

    @Test
    @DisplayName("Should handle generic unexpected Exception and return 500 with safe error structure")
    void testGenericExceptionHandling() throws Exception {
        mockMvc.perform(get("/test/generic-error"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error.code").value("INTERNAL_SERVER_ERROR"))
                .andExpect(jsonPath("$.error.traceId").exists());
    }

    @RestController
    static class TestController {

        @GetMapping("/test/not-found")
        public void throwNotFound() {
            throw new ResourceNotFoundException("Resource was not found");
        }

        @GetMapping("/test/duplicate")
        public void throwDuplicate() {
            throw new DuplicateResourceException(ErrorCode.DUPLICATE_INVOICE, "Duplicate invoice detected");
        }

        @GetMapping("/test/validation-error")
        public void throwValidationError() {
            throw new BusinessValidationException("The PDF does not have any details");
        }

        @GetMapping("/test/invalid-state")
        public void throwInvalidState() {
            throw new InvalidStateTransitionException("Cannot transition state");
        }

        @GetMapping("/test/file-storage-error")
        public void throwFileStorageError() {
            throw new FileStorageException("Disk write failed");
        }

        @GetMapping("/test/generic-error")
        public void throwGenericError() {
            throw new RuntimeException("Unexpected database failure");
        }

        @PostMapping("/test/validate")
        public String validateInput(@Valid @RequestBody TestRequest request) {
            return "ok";
        }
    }

    @Data
    static class TestRequest {
        @NotBlank(message = "Name must not be blank")
        private String name;
    }
}
