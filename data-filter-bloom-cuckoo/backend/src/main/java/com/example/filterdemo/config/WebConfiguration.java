package com.example.filterdemo.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.time.Clock;

/** Configures cross-origin access and the application clock. */
@Configuration
public class WebConfiguration {

    private final String allowedOrigin;

    /**
     * Creates the web configuration.
     *
     * @param allowedOrigin origin permitted to call the API
     */
    public WebConfiguration(@Value("${app.cors.allowed-origin}") final String allowedOrigin) {
        this.allowedOrigin = allowedOrigin;
    }

    /**
     * Creates the MVC configuration used for browser access from the demo UI.
     *
     * @return CORS-aware MVC configuration
     */
    @Bean
    public WebMvcConfigurer webMvcConfigurer() {
        return new WebMvcConfigurer() {
            @Override
            public void addCorsMappings(final CorsRegistry registry) {
                registry.addMapping("/api/**")
                        .allowedOrigins(allowedOrigin)
                        .allowedMethods("GET", "POST", "DELETE", "OPTIONS");
            }
        };
    }

    /**
     * Provides the system UTC clock for timestamped reservation state.
     *
     * @return UTC system clock
     */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
