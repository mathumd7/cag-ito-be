package com.company.vendordoc.common.health;

import com.company.vendordoc.common.config.DocuMatchProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Actuator health indicator to monitor document storage accessibility.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StorageHealthIndicator implements HealthIndicator {

    private final DocuMatchProperties properties;

    @Override
    public Health health() {
        try {
            String basePath = properties.getStorage().getBasePath();
            Path path = Paths.get(basePath);

            if (!Files.exists(path)) {
                Files.createDirectories(path);
            }

            File dir = path.toFile();
            if (dir.canRead() && dir.canWrite()) {
                return Health.up()
                        .withDetail("storagePath", dir.getAbsolutePath())
                        .withDetail("usableSpaceBytes", dir.getUsableSpace())
                        .withDetail("status", "AVAILABLE")
                        .build();
            } else {
                return Health.down()
                        .withDetail("storagePath", dir.getAbsolutePath())
                        .withDetail("error", "Storage directory is not writable or readable")
                        .build();
            }
        } catch (Exception e) {
            log.warn("Storage health check failed: {}", e.getMessage());
            return Health.down(e)
                    .withDetail("error", e.getMessage())
                    .build();
        }
    }
}
