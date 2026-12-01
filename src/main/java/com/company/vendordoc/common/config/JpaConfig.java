package com.company.vendordoc.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * Dedicated JPA configuration enabling auditing.
 */
@Configuration
@EnableJpaAuditing
public class JpaConfig {
}
