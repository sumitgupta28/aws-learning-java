package com.example.filterdemo.fintech.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Startup identifiers for the fintech screening filter.
 *
 * @param seededItems merchant and card identifiers to block on startup
 */
@ConfigurationProperties(prefix = "app.fintech")
public record FintechSeedProperties(@DefaultValue List<String> seededItems) {
    public FintechSeedProperties {
        seededItems = List.copyOf(seededItems);
    }
}
