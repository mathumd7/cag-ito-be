package com.company.vendordoc.common.logging;

import com.company.vendordoc.common.config.DocuMatchProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = CorrelationIdFilterTest.CorrelationTestController.class)
@Import({CorrelationIdFilterTest.CorrelationTestController.class, CorrelationIdFilter.class, DocuMatchProperties.class})
class CorrelationIdFilterTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Should generate X-Correlation-ID header if not present in request")
    void testGeneratesCorrelationId() throws Exception {
        mockMvc.perform(get("/test/correlation"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-ID", notNullValue()));
    }

    @Test
    @DisplayName("Should preserve X-Correlation-ID header if present in incoming request")
    void testPreservesCorrelationId() throws Exception {
        String existingId = "client-provided-correlation-999";
        mockMvc.perform(get("/test/correlation")
                        .header("X-Correlation-ID", existingId))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Correlation-ID", existingId));
    }

    @RestController
    static class CorrelationTestController {
        @GetMapping("/test/correlation")
        public String ping() {
            return "pong";
        }
    }
}
