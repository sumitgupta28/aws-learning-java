package com.example.quickbite.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Application properties bound from the {@code app} prefix.
 *
 * @param auth authentication settings
 * @param cors CORS settings
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(Auth auth, Cors cors) {

    /**
     * Authentication settings.
     *
     * @param codeTtlSeconds lifetime of a one-time code in seconds
     */
    public record Auth(long codeTtlSeconds) {
    }

    /**
     * CORS settings.
     *
     * @param allowedOrigins origins allowed to call the API
     */
    public record Cors(List<String> allowedOrigins) {
    }
}
