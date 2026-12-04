package com.example.order.config;

import com.example.order.service.PaymentGrpcClient;
import io.grpc.Channel;
import java.util.List;
import java.util.Map;
import net.devh.boot.grpc.client.channelfactory.GrpcChannelConfigurer;
import net.devh.boot.grpc.client.channelfactory.GrpcChannelFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Channel to payment-service. Address, plaintext and round_robin come from {@code grpc.client.payment.*};
 * the retry policy is attached here as a gRPC service config, so retries happen inside grpc-java
 * (transparently to {@link PaymentGrpcClient}) with exponential backoff, and only for UNAVAILABLE.
 */
@Configuration
public class PaymentGrpcConfig {

    public static final String CLIENT_NAME = "payment";

    @Bean
    GrpcChannelConfigurer paymentRetryConfigurer(AppProperties properties) {
        Map<String, ?> serviceConfig = retryServiceConfig(properties.payment().retry());
        return (builder, name) -> {
            if (CLIENT_NAME.equals(name)) {
                builder.defaultServiceConfig(serviceConfig).enableRetry();
            }
        };
    }

    @Bean
    Channel paymentChannel(GrpcChannelFactory channelFactory) {
        return channelFactory.createChannel(CLIENT_NAME);
    }

    /** grpc-java expects JSON-like maps: numbers as Double, durations as "1.5s" strings. */
    public static Map<String, ?> retryServiceConfig(AppProperties.Retry retry) {
        Map<String, Object> retryPolicy = Map.of(
                "maxAttempts", (double) retry.maxAttempts(),
                "initialBackoff", seconds(retry.initialBackoff().toMillis()),
                "maxBackoff", seconds(retry.maxBackoff().toMillis()),
                "backoffMultiplier", retry.backoffMultiplier(),
                "retryableStatusCodes", List.of("UNAVAILABLE"));
        Map<String, Object> methodConfig = Map.of(
                "name", List.of(Map.of("service", "payment.v1.PaymentService")),
                "retryPolicy", retryPolicy);
        return Map.of("methodConfig", List.of(methodConfig));
    }

    private static String seconds(long millis) {
        return (millis / 1000.0) + "s";
    }
}
