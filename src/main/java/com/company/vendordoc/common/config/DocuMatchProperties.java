package com.company.vendordoc.common.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

/**
 * Strongly-typed application properties for DocuMatch backend.
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "documatch")
public class DocuMatchProperties {

    private Cors cors = new Cors();
    private Storage storage = new Storage();
    private Processing processing = new Processing();
    private Ai ai = new Ai();

    @Data
    public static class Cors {
        private List<String> allowedOrigins = new ArrayList<>(List.of(
                "http://localhost:*",
                "http://127.0.0.1:*",
                "https://*.devopslabs.tech",
                "https://inv.devopslabs.tech",
                "*"
        ));
        private List<String> allowedMethods = new ArrayList<>(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        private List<String> allowedHeaders = new ArrayList<>(List.of("*"));
        private List<String> exposedHeaders = new ArrayList<>(List.of("X-Correlation-ID", "Content-Disposition"));
        private boolean allowCredentials = true;
        private long maxAge = 3600L;
    }

    @Data
    public static class Storage {
        private String basePath = "./data/storage";
        private long maxFileSizeMb = 25;
        private List<String> allowedMimeTypes = new ArrayList<>(List.of(
                "application/pdf",
                "image/png",
                "image/jpeg",
                "image/tiff",
                "text/csv",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        ));
    }

    @Data
    public static class Processing {
        private boolean asyncEnabled = true;
        private int corePoolSize = 4;
        private int maxPoolSize = 10;
        private int queueCapacity = 100;
    }

    @Data
    public static class Ai {
        private boolean enabled = true;
        private String provider = "bedrock";
        @lombok.ToString.Exclude
        private String apiKey = "";
        @lombok.ToString.Exclude
        private String secretKey = "";
        private String region = "us-east-1";
        private String apiUrl = "";
        private String model = "global.anthropic.claude-opus-4-6-v1";
        private int timeoutSeconds = 45;
    }
}
