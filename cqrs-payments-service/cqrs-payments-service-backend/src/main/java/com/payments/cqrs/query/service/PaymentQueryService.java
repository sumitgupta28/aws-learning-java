package com.payments.cqrs.query.service;

import com.payments.cqrs.query.dto.PaymentPageResponse;
import com.payments.cqrs.query.dto.PaymentSummaryResponse;
import com.payments.cqrs.query.exceptions.PaymentNotFoundException;
import com.payments.cqrs.query.model.PaymentCursor;
import com.payments.cqrs.query.model.PaymentSummary;
import com.payments.cqrs.query.repository.PaymentQueryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Serves payment read models and stable keyset pages.
 */
@Service
@Transactional(readOnly = true)
public class PaymentQueryService {

    private final PaymentQueryRepository repository;
    private final PaymentCursorCodec cursorCodec;

    /**
     * Creates the query service.
     *
     * @param repository read-model repository
     * @param cursorCodec pagination cursor codec
     */
    public PaymentQueryService(
            PaymentQueryRepository repository,
            PaymentCursorCodec cursorCodec) {
        this.repository = repository;
        this.cursorCodec = cursorCodec;
    }

    /**
     * Finds one projected payment.
     *
     * @param paymentId payment identifier
     * @return projected API state
     */
    public PaymentSummaryResponse findById(UUID paymentId) {
        return repository.findById(paymentId)
                .map(PaymentSummaryResponse::from)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId));
    }

    /**
     * Lists one keyset page for a merchant.
     *
     * @param merchantId merchant identifier
     * @param limit page size
     * @param encodedCursor opaque previous position
     * @return payment page
     */
    public PaymentPageResponse findByMerchant(
            String merchantId,
            int limit,
            String encodedCursor) {
        final PaymentCursor cursor = cursorCodec.decode(encodedCursor, merchantId);
        final List<PaymentSummary> fetched = repository.findByMerchant(
                merchantId,
                cursor,
                limit + 1);
        final boolean hasNextPage = fetched.size() > limit;
        final List<PaymentSummaryResponse> items = fetched.stream()
                .limit(limit)
                .map(PaymentSummaryResponse::from)
                .toList();
        final String nextCursor = hasNextPage && !fetched.isEmpty()
                ? cursorCodec.encode(toCursor(fetched.get(limit - 1)))
                : null;
        return new PaymentPageResponse(items, nextCursor, hasNextPage);
    }

    private PaymentCursor toCursor(PaymentSummary summary) {
        return new PaymentCursor(
                summary.merchantId(),
                summary.createdAt(),
                summary.paymentId());
    }
}
