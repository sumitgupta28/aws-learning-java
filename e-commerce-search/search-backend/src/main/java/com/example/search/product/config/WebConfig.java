package com.example.search.product.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Configures CORS so the React dev server can call the API. */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final AppProperties properties;

    /**
     * Creates the configuration.
     *
     * @param properties application properties
     */
    public WebConfig(final AppProperties properties) {
        this.properties = properties;
    }

    @Override
    public void addCorsMappings(final CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(properties.cors().allowedOrigins().toArray(String[]::new))
                .allowedMethods("GET", "OPTIONS");
    }
}
