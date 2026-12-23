package com.example.eventsourcedpayment.service;

import com.example.eventsourcedpayment.dto.AuthorizePaymentRequest;
import com.example.eventsourcedpayment.dto.CancelPaymentRequest;
import com.example.eventsourcedpayment.dto.CapturePaymentRequest;
import com.example.eventsourcedpayment.dto.InitiatePaymentRequest;
import com.example.eventsourcedpayment.dto.PaymentInitiationResult;
import com.example.eventsourcedpayment.dto.RefundPaymentRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.UUID;

/**
 * Creates deterministic sample payments for visual lifecycle demonstrations.
 */
@Service
@Transactional(readOnly = true)
public class SampleDataService {

    private final PaymentCommandService commandService;
    private final Clock clock;

    /**
     * Creates the sample-data service.
     *
     * @param commandService payment lifecycle command service
     * @param clock sample authorization clock
     */
    public SampleDataService(PaymentCommandService commandService, Clock clock) {
        this.commandService = commandService;
        this.clock = clock;
    }

    /**
     * Seeds representative payment lifecycle states without duplicating existing keys.
     *
     * @return number of newly created payment aggregates
     */
    @Transactional
    public int seed() {
        int created = 0;
        created += seedInitiated("sample-initiated", "order-sample-001");
        created += seedAuthorized("sample-authorized", "order-sample-002");
        created += seedCaptured("sample-captured", "order-sample-003");
        created += seedPartiallyRefunded("sample-partially-refunded", "order-sample-004");
        created += seedCancelled("sample-cancelled", "order-sample-005");
        created += seedDeclined("sample-declined", "order-sample-006");
        return created;
    }

    private int seedInitiated(String key, String orderId) {
        return initiate(key, orderId).created() ? 1 : 0;
    }

    private int seedAuthorized(String key, String orderId) {
        final PaymentInitiationResult initiated = initiate(key, orderId);
        if (!initiated.created()) {
            return 0;
        }
        authorize(initiated.payment().paymentId(), false);
        return 1;
    }

    private int seedCaptured(String key, String orderId) {
        final PaymentInitiationResult initiated = initiate(key, orderId);
        if (!initiated.created()) {
            return 0;
        }
        final UUID paymentId = initiated.payment().paymentId();
        authorize(paymentId, false);
        capture(paymentId, 2, "sample-capture", "100.00");
        return 1;
    }

    private int seedPartiallyRefunded(String key, String orderId) {
        final PaymentInitiationResult initiated = initiate(key, orderId);
        if (!initiated.created()) {
            return 0;
        }
        final UUID paymentId = initiated.payment().paymentId();
        authorize(paymentId, false);
        capture(paymentId, 2, "sample-capture-full", "100.00");
        commandService.refund(paymentId, new RefundPaymentRequest(
                3,
                "sample-refund-partial",
                new BigDecimal("30.00"),
                "USD",
                "sample partial customer refund"));
        return 1;
    }

    private int seedCancelled(String key, String orderId) {
        final PaymentInitiationResult initiated = initiate(key, orderId);
        if (!initiated.created()) {
            return 0;
        }
        commandService.cancel(initiated.payment().paymentId(), new CancelPaymentRequest(
                1,
                "sample customer cancellation"));
        return 1;
    }

    private int seedDeclined(String key, String orderId) {
        final PaymentInitiationResult initiated = initiate(key, orderId);
        if (!initiated.created()) {
            return 0;
        }
        authorize(initiated.payment().paymentId(), true);
        return 1;
    }

    private PaymentInitiationResult initiate(String key, String orderId) {
        return commandService.initiate(new InitiatePaymentRequest(
                orderId,
                new BigDecimal("100.00"),
                "USD",
                key));
    }

    private void authorize(UUID paymentId, boolean simulateDecline) {
        commandService.authorize(paymentId, new AuthorizePaymentRequest(
                1,
                "sample-authorization",
                new BigDecimal("100.00"),
                clock.instant().plusSeconds(86_400),
                "USD",
                simulateDecline,
                simulateDecline ? "SAMPLE_DECLINE" : null,
                simulateDecline ? "Sample issuer decline" : null));
    }

    private void capture(UUID paymentId, long version, String reference, String amount) {
        commandService.capture(paymentId, new CapturePaymentRequest(
                version,
                reference,
                new BigDecimal(amount),
                "USD"));
    }
}
