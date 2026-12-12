package com.example.paginationlab.service;

import com.example.paginationlab.dto.CursorPaginationDto;
import com.example.paginationlab.dto.CursorPayload;
import com.example.paginationlab.dto.DiagnosticsDto;
import com.example.paginationlab.dto.KeysetPaginationDto;
import com.example.paginationlab.dto.OffsetPaginationDto;
import com.example.paginationlab.dto.PagePaginationDto;
import com.example.paginationlab.dto.PaginationResponse;
import com.example.paginationlab.dto.SimulateInsertRequest;
import com.example.paginationlab.dto.SimulateInsertResponse;
import com.example.paginationlab.dto.TimePaginationDto;
import com.example.paginationlab.dto.TransactionDto;
import com.example.paginationlab.model.OrderTransaction;
import com.example.paginationlab.repository.OrderTransactionRepository;
import com.example.paginationlab.repository.PaginationTransactionRepository;
import com.example.paginationlab.repository.PaginationTransactionRepository.QueryResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Coordinates all pagination strategies and their query diagnostics.
 */
@Service
@Slf4j
@Transactional(readOnly = true)
public class PaginationService {

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "id",
            "createdAt", "created_at",
            "amount", "amount",
            "customerEmail", "customer_email"
    );

    private final OrderTransactionRepository transactionRepository;
    private final PaginationTransactionRepository paginationRepository;
    private final CursorCodec cursorCodec;
    private final boolean explainAnalyze;

    /**
     * Creates the pagination service.
     *
     * @param transactionRepository Spring Data repository
     * @param paginationRepository strategy-specific native repository
     * @param cursorCodec cursor authentication codec
     * @param explainAnalyze whether to run PostgreSQL EXPLAIN ANALYZE for responses
     */
    public PaginationService(final OrderTransactionRepository transactionRepository,
                             final PaginationTransactionRepository paginationRepository,
                             final CursorCodec cursorCodec,
                             @Value("${pagination.explain-analyze:true}") final boolean explainAnalyze) {
        this.transactionRepository = transactionRepository;
        this.paginationRepository = paginationRepository;
        this.cursorCodec = cursorCodec;
        this.explainAnalyze = explainAnalyze;
    }

    /**
     * Retrieves transactions using direct SQL LIMIT/OFFSET pagination.
     *
     * @return offset response envelope
     */
    public PaginationResponse<TransactionDto, OffsetPaginationDto> findOffset(
            final long offset, final int limit, final String search, final String category, final String status,
            final String sortBy, final String sortDir) {
        validateLimit(limit);
        if (offset < 0) {
            throw new IllegalArgumentException("offset must be zero or greater");
        }
        final String sortColumn = sortColumn(sortBy);
        final String direction = sortDirection(sortDir);
        final long startedAt = System.nanoTime();
        final QueryResult result = paginationRepository.findOffset(
                offset, limit, search, category, status, sortColumn, direction);
        final long total = paginationRepository.count(search, category, status);
        final List<String> plan = explain(() -> paginationRepository.explainOffset(
                offset, limit, search, category, status, sortColumn, direction));
        final OffsetPaginationDto pagination = new OffsetPaginationDto(
                offset, limit, total, offset + limit < total, offset > 0);
        return response(result.rows(), pagination, elapsed(startedAt),
                "OFFSET", result.sql(), true, plan);
    }

    /**
     * Retrieves a one-indexed logical page using Spring Data Page and Pageable.
     *
     * @return page response envelope
     */
    public PaginationResponse<TransactionDto, PagePaginationDto> findPage(
            final int page, final int pageSize, final String search, final String category, final String status,
            final String sortBy, final String sortDir) {
        validateLimit(pageSize);
        if (page < 1) {
            throw new IllegalArgumentException("page must be one or greater");
        }
        final String sortColumn = databaseSortColumn(sortBy);
        final Sort.Direction direction = sortDirection(sortDir).equals("ASC")
                ? Sort.Direction.ASC : Sort.Direction.DESC;
        final long startedAt = System.nanoTime();
        final Page<OrderTransaction> result = transactionRepository.searchPage(
                search, category, status, PageRequest.of(page - 1, pageSize, Sort.by(direction, sortColumn)));
        final String hint = "SELECT ... LIMIT %d OFFSET %d; separate COUNT(*)".formatted(
                pageSize, (long) (page - 1) * pageSize);
        final List<String> plan = explain(() -> paginationRepository.explainOffset(
                (long) (page - 1) * pageSize, pageSize, search, category, status,
                databaseSortColumn(sortBy), direction.name()));
        final PagePaginationDto pagination = new PagePaginationDto(
                page, pageSize, result.getTotalPages(), result.getTotalElements(), result.isFirst(), result.isLast());
        return response(result.map(this::toDto).getContent(), pagination, elapsed(startedAt),
                "SPRING_DATA_PAGE", hint, true, plan);
    }

    /**
     * Retrieves a cursor page without running COUNT(*).
     *
     * @return cursor response envelope
     */
    public PaginationResponse<TransactionDto, CursorPaginationDto> findCursor(
            final String cursor, final String direction, final int limit, final String search,
            final String category, final String status) {
        validateLimit(limit);
        final String normalizedDirection = direction == null ? "NEXT" : direction.trim().toUpperCase(Locale.ROOT);
        if (!"NEXT".equals(normalizedDirection) && !"PREV".equals(normalizedDirection)) {
            throw new IllegalArgumentException("direction must be NEXT or PREV");
        }
        final CursorPayload payload = cursor == null || cursor.isBlank() ? null : cursorCodec.decode(cursor);
        if (payload == null && "PREV".equals(normalizedDirection)) {
            throw new IllegalArgumentException("A cursor is required when direction is PREV");
        }
        final long startedAt = System.nanoTime();
        final QueryResult result = paginationRepository.findCursor(
                payload == null ? null : payload.createdAt(), payload == null ? null : payload.id(),
                "PREV".equals(normalizedDirection), limit + 1, search, category, status);
        final boolean hasExtra = result.rows().size() > limit;
        List<TransactionDto> rows = trim(new ArrayList<>(result.rows()), limit);
        if ("PREV".equals(normalizedDirection)) {
            Collections.reverse(rows);
        }
        final boolean hasNext = "NEXT".equals(normalizedDirection) ? hasExtra : payload != null;
        final boolean hasPrevious = "PREV".equals(normalizedDirection) ? hasExtra : payload != null;
        final String nextCursor = rows.isEmpty() || !hasNext ? null
                : cursorCodec.encode(rows.getLast().createdAt(), rows.getLast().id(), "NEXT");
        final String previousCursor = rows.isEmpty() || !hasPrevious ? null
                : cursorCodec.encode(rows.getFirst().createdAt(), rows.getFirst().id(), "PREV");
        final CursorPaginationDto pagination = new CursorPaginationDto(
                nextCursor, previousCursor, hasNext, hasPrevious, limit);
        return response(rows, pagination, elapsed(startedAt), "CURSOR_TUPLE", result.sql(), false,
                explain(result));
    }

    /**
     * Retrieves transactions using an indexed id seek.
     *
     * @return keyset response envelope
     */
    public PaginationResponse<TransactionDto, KeysetPaginationDto> findKeyset(
            final Long sinceId, final Long beforeId, final int limit, final String search,
            final String category, final String status) {
        validateLimit(limit);
        if (sinceId != null && beforeId != null) {
            throw new IllegalArgumentException("Use either sinceId or beforeId, not both");
        }
        final long boundary = beforeId != null ? beforeId : (sinceId == null ? 0L : sinceId);
        if (boundary < 0) {
            throw new IllegalArgumentException("Keyset id boundary must be zero or greater");
        }
        final long startedAt = System.nanoTime();
        final QueryResult result = paginationRepository.findKeyset(
                sinceId == null ? boundary : sinceId, beforeId, limit + 1, search, category, status);
        final boolean hasMore = result.rows().size() > limit;
        List<TransactionDto> rows = trim(new ArrayList<>(result.rows()), limit);
        if (beforeId != null) {
            Collections.reverse(rows);
        }
        final KeysetPaginationDto pagination = new KeysetPaginationDto(
                rows.isEmpty() ? null : rows.getLast().id(),
                rows.isEmpty() ? null : rows.getFirst().id(),
                hasMore,
                limit);
        return response(rows, pagination, elapsed(startedAt), "KEYSET_ID", result.sql(), false, explain(result));
    }

    /**
     * Retrieves a descending chronological window with tuple tie-breaking.
     *
     * @return time response envelope
     */
    public PaginationResponse<TransactionDto, TimePaginationDto> findTimeWindow(
            final Instant startTime, final Instant endTime, final Long tieBreakerId, final int limit,
            final String search, final String category, final String status) {
        validateLimit(limit);
        final Instant windowEnd = endTime == null ? Instant.now() : endTime;
        final Instant windowStart = startTime == null ? windowEnd.minus(24, ChronoUnit.HOURS) : startTime;
        if (windowStart.isAfter(windowEnd)) {
            throw new IllegalArgumentException("startTime must be before or equal to endTime");
        }
        final Instant cursorTime = windowEnd;
        final long startedAt = System.nanoTime();
        final QueryResult result = paginationRepository.findTimeWindow(
                windowStart, windowEnd, cursorTime, tieBreakerId, limit + 1, search, category, status);
        final boolean hasMore = result.rows().size() > limit;
        final List<TransactionDto> rows = trim(new ArrayList<>(result.rows()), limit);
        final TransactionDto last = rows.isEmpty() ? null : rows.getLast();
        final TimePaginationDto pagination = new TimePaginationDto(
                windowStart, windowEnd,
                last == null ? null : last.createdAt(),
                last == null ? null : last.id(),
                hasMore);
        return response(rows, pagination, elapsed(startedAt), "TIME_WINDOW_TUPLE", result.sql(), false,
                explain(result));
    }

    /**
     * Inserts a current transaction so users can observe live pagination behavior.
     *
     * @param request optional simulation values
     * @return persisted transaction identity
     */
    @Transactional
    public SimulateInsertResponse simulateInsert(final SimulateInsertRequest request) {
        final OrderTransaction transaction = OrderTransaction.builder()
                .publicId(UUID.randomUUID())
                .customerEmail(request == null || request.customerEmail() == null
                        ? "live.customer." + UUID.randomUUID() + "@example.com" : request.customerEmail())
                .category(request == null || request.category() == null ? "CLOUD" : request.category())
                .status(request == null || request.status() == null ? "COMPLETED" : request.status())
                .amount(request == null || request.amount() == null ? BigDecimal.valueOf(42.00) : request.amount())
                .description("Simulated live insert")
                .createdAt(Instant.now())
                .build();
        final OrderTransaction saved = transactionRepository.saveAndFlush(transaction);
        log.info("Simulated transaction id={} publicId={}", saved.getId(), saved.getPublicId());
        return new SimulateInsertResponse(saved.getId(), "Live transaction inserted", saved.getCreatedAt());
    }

    private List<String> explain(final QueryResult result) {
        if (!explainAnalyze) {
            return List.of("EXPLAIN ANALYZE disabled by configuration");
        }
        try {
            return paginationRepository.explainAnalyze(result.sql(), result.parameters());
        } catch (Exception exception) {
            log.debug("Could not collect EXPLAIN ANALYZE", exception);
            return List.of("EXPLAIN ANALYZE unavailable: " + exception.getClass().getSimpleName());
        }
    }

    private List<String> explain(final PlanSupplier supplier) {
        if (!explainAnalyze) {
            return List.of("EXPLAIN ANALYZE disabled by configuration");
        }
        try {
            return supplier.get();
        } catch (Exception exception) {
            log.debug("Could not collect EXPLAIN ANALYZE for offset/page query", exception);
            return List.of("EXPLAIN ANALYZE unavailable: " + exception.getClass().getSimpleName());
        }
    }

    private <T, P> PaginationResponse<T, P> response(final List<T> rows, final P pagination,
                                                      final long executionTimeMs, final String strategy,
                                                      final String sqlHint, final boolean countQueryExecuted,
                                                      final List<String> plan) {
        return new PaginationResponse<>(rows, pagination, new DiagnosticsDto(
                executionTimeMs, strategy, sqlHint, countQueryExecuted, plan));
    }

    private TransactionDto toDto(final OrderTransaction transaction) {
        return new TransactionDto(transaction.getId(), transaction.getPublicId(), transaction.getCustomerEmail(),
                transaction.getCategory(), transaction.getStatus(), transaction.getAmount(),
                transaction.getDescription(), transaction.getCreatedAt());
    }

    private String sortColumn(final String sortBy) {
        return databaseSortColumn(sortBy);
    }

    private String sortProperty(final String sortBy) {
        final String property = sortBy == null || sortBy.isBlank() ? "createdAt" : sortBy;
        if (!SORT_COLUMNS.containsKey(property)) {
            throw new IllegalArgumentException("sortBy must be id, createdAt, amount, or customerEmail");
        }
        return property;
    }

    private String databaseSortColumn(final String sortBy) {
        final String column = SORT_COLUMNS.get(sortProperty(sortBy));
        if (column == null) {
            throw new IllegalArgumentException("sortBy must be id, createdAt, amount, or customerEmail");
        }
        return column;
    }

    private String sortDirection(final String sortDir) {
        final String direction = sortDir == null || sortDir.isBlank() ? "DESC" : sortDir.trim().toUpperCase(Locale.ROOT);
        if (!"ASC".equals(direction) && !"DESC".equals(direction)) {
            throw new IllegalArgumentException("sortDir must be ASC or DESC");
        }
        return direction;
    }

    private void validateLimit(final int limit) {
        if (limit < 1 || limit > 100) {
            throw new IllegalArgumentException("limit or pageSize must be between 1 and 100");
        }
    }

    private <T> List<T> trim(final List<T> rows, final int limit) {
        return rows.size() > limit ? rows.subList(0, limit) : rows;
    }

    private long elapsed(final long startedAt) {
        return (System.nanoTime() - startedAt) / 1_000_000;
    }

    @FunctionalInterface
    private interface PlanSupplier {
        List<String> get();
    }
}
