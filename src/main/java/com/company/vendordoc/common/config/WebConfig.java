package com.company.vendordoc.common.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

/**
 * Spring Web MVC configuration including CORS rules matching the React frontend.
 */
@Configuration
@RequiredArgsConstructor
public class WebConfig implements WebMvcConfigurer {

    private final DocuMatchProperties properties;

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        DocuMatchProperties.Cors cors = properties.getCors();
        List<String> origins = cors.getAllowedOrigins();
        String[] originPatterns = (origins != null && !origins.isEmpty())
                ? origins.toArray(new String[0])
                : new String[]{"*"};

        registry.addMapping("/**")
                .allowedOriginPatterns(originPatterns)
                .allowedMethods(cors.getAllowedMethods().toArray(new String[0]))
                .allowedHeaders(cors.getAllowedHeaders().toArray(new String[0]))
                .exposedHeaders(cors.getExposedHeaders().toArray(new String[0]))
                .allowCredentials(cors.isAllowCredentials())
                .maxAge(cors.getMaxAge());
    }
}
