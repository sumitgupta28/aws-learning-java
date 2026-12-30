package com.company.orderplatform.payment.adapter;

/**
 * Legacy transport contract intentionally incompatible with the order domain.
 */
public interface LegacyErpClient {

    /**
     * Sends a semicolon-delimited legacy payload.
     *
     * @param payload legacy payload
     */
    void sendLegacyOrder(String payload);
}
