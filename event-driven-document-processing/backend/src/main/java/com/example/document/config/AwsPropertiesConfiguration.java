package com.example.document.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Enables strongly typed AWS configuration properties.
 */
@Configuration
@EnableConfigurationProperties(AwsProperties.class)
public class AwsPropertiesConfiguration {
}
