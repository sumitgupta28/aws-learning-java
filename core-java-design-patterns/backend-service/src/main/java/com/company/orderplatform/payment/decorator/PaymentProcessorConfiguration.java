package com.company.orderplatform.payment.decorator;

import com.company.orderplatform.payment.service.CorePaymentProcessor;
import com.company.orderplatform.payment.service.PaymentProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * Composes payment decorators around the core processor.
 */
@Configuration
public class PaymentProcessorConfiguration {

    /**
     * Builds the application payment processor.
     *
     * @param core core payment processor
     * @return decorated processor
     */
    @Bean
    @Primary
    public PaymentProcessor decoratedPaymentProcessor(final CorePaymentProcessor core) {
        return new LoggingPaymentDecorator(new RetryPaymentDecorator(new AuditPaymentDecorator(core)));
    }
}
