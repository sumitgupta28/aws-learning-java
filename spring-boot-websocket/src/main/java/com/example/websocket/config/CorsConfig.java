package com.example.websocket.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Configures browser CORS access for the React development server. */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    /**
     * Allows REST API calls from the configured React origins.
     * @param registry Spring MVC CORS registry
     */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins("http://localhost:5178", "http://127.0.0.1:5178")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS");
    }
}
