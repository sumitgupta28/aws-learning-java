package com.company.orderplatform.order.factory;

/**
 * Document produced by a factory method.
 *
 * @param type document type
 * @param orderId order identifier
 * @param content deterministic document body
 */
public record GeneratedDocument(String type, String orderId, String content) {
}
