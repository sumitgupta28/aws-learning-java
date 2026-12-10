package com.example.search.product.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Application properties bound from the {@code app} prefix.
 *
 * @param cors CORS settings
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(Cors cors) {

    /**
     * CORS settings.
     *
     * @param allowedOrigins origins allowed to call the API
     */
    public record Cors(List<String> allowedOrigins) {
    }
}
