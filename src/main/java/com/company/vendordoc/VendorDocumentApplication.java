package com.company.vendordoc;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Main entry point for the Vendor Document Processing & Reconciliation Platform.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class VendorDocumentApplication {

    public static void main(String[] args) {

        SpringApplication.run(VendorDocumentApplication.class, args);
    }
}
