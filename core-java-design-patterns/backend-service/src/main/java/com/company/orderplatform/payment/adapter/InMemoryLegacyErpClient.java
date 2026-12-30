package com.company.orderplatform.payment.adapter;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Deterministic stand-in for a legacy ERP transport.
 */
@Slf4j
@Component
public final class InMemoryLegacyErpClient implements LegacyErpClient {

    private final List<String> payloads = new CopyOnWriteArrayList<>();

    @Override
    public void sendLegacyOrder(final String payload) {
        payloads.add(payload);
        log.info("Legacy ERP order synchronized size={}", payload.length());
    }

    /**
     * Returns captured payloads for tests.
     *
     * @return immutable payload list
     */
    public List<String> payloads() {
        return List.copyOf(payloads);
    }
}
