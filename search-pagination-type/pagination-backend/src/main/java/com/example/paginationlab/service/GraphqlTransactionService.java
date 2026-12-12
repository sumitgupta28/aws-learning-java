package com.example.paginationlab.service;

import com.example.paginationlab.dto.GraphqlCursorPayload;
import com.example.paginationlab.dto.GraphqlPageInfo;
import com.example.paginationlab.dto.GraphqlPaginationInput;
import com.example.paginationlab.dto.GraphqlQueryDiagnostics;
import com.example.paginationlab.dto.GraphqlTransactionConnection;
import com.example.paginationlab.dto.GraphqlTransactionEdge;
import com.example.paginationlab.dto.SimulateInsertResponse;
import com.example.paginationlab.dto.SimulateTransactionPayload;
import com.example.paginationlab.dto.TransactionDto;
import com.example.paginationlab.dto.TransactionFilterInput;
import com.example.paginationlab.dto.TransactionSortInput;
import com.example.paginationlab.model.OrderTransaction;
import com.example.paginationlab.repository.GraphqlTransactionRepository;
import com.example.paginationlab.repository.GraphqlTransactionRepository.QueryResult;
import com.example.paginationlab.repository.OrderTransactionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Coordinates selection-driven GraphQL transaction queries. */
@Service
@Slf4j
@Transactional(readOnly = true)
public class GraphqlTransactionService {

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "ID", "id", "CREATED_AT", "created_at", "AMOUNT", "amount",
            "CUSTOMER_EMAIL", "customer_email");

    private final GraphqlTransactionRepository graphqlRepository;
    private final OrderTransactionRepository transactionRepository;
    private final PaginationService paginationService;
    private final CursorCodec cursorCodec;
    private final boolean explainAnalyze;

    /** Creates the GraphQL query coordinator. */
    public GraphqlTransactionService(final GraphqlTransactionRepository graphqlRepository,
                                     final OrderTransactionRepository transactionRepository,
                                     final PaginationService paginationService,
                                     final CursorCodec cursorCodec,
                                     @Value("${pagination.explain-analyze:true}") final boolean explainAnalyze) {
        this.graphqlRepository = graphqlRepository;
        this.transactionRepository = transactionRepository;
        this.paginationService = paginationService;
        this.cursorCodec = cursorCodec;
        this.explainAnalyze = explainAnalyze;
    }

    /** Resolves a Relay connection, optionally including a count query. */
    public GraphqlTransactionConnection findConnection(
            final TransactionFilterInput filter, final TransactionSortInput sort, final Integer first,
            final String after, final Integer last, final String before, final List<String> selectedColumns,
            final boolean countRequested) {
        if (first != null && last != null) {
            throw new IllegalArgumentException("Specify either first or last, not both");
        }
        final boolean backwards = last != null;
        final int limit = validateLimit(first != null ? first : last != null ? last : 20);
        final SortDefinition sortDefinition = sort(sort);
        final GraphqlCursorPayload afterCursor = decode(after);
        final GraphqlCursorPayload beforeCursor = decode(before);
        final long resolverStartedAt = System.nanoTime();
        final QueryResult result = graphqlRepository.findCursor(filter, selectedColumns,
                sortDefinition.column(), sortDefinition.field(), sortDefinition.direction(), afterCursor,
                beforeCursor, backwards, limit + 1);
        final long databaseTimeMs = result.databaseTimeMs();
        final boolean hasExtra = result.rows().size() > limit;
        final List<TransactionDto> rows = new ArrayList<>(result.rows());
        if (hasExtra) {
            rows.removeLast();
        }
        if (backwards) {
            Collections.reverse(rows);
        }
        final List<GraphqlTransactionEdge> edges = rows.stream()
                .map(row -> new GraphqlTransactionEdge(cursor(row, sortDefinition), row))
                .toList();
        final long countStartedAt = System.nanoTime();
        final Long totalCount = countRequested ? graphqlRepository.count(filter) : null;
        final long countTimeMs = countRequested ? (System.nanoTime() - countStartedAt) / 1_000_000 : 0L;
        final List<String> plan = explain(result);
        final String startCursor = edges.isEmpty() ? null : edges.getFirst().cursor();
        final String endCursor = edges.isEmpty() ? null : edges.getLast().cursor();
        final boolean hasNextPage = backwards ? beforeCursor != null : hasExtra;
        final boolean hasPreviousPage = backwards ? hasExtra : afterCursor != null;
        final long elapsedMs = (System.nanoTime() - resolverStartedAt) / 1_000_000;
        final GraphqlQueryDiagnostics diagnostics = new GraphqlQueryDiagnostics(
                elapsedMs, elapsedMs, databaseTimeMs + countTimeMs, "GRAPHQL_CURSOR",
                selectedColumns.size(), result.selectedColumns(), result.sql(), plan, countRequested);
        return new GraphqlTransactionConnection(edges,
                new GraphqlPageInfo(hasNextPage, hasPreviousPage, startCursor, endCursor),
                totalCount, diagnostics);
    }

    /** Resolves the flexible offset/keyset/cursor list query. */
    public List<TransactionDto> search(final TransactionFilterInput filter, final TransactionSortInput sort,
                                       final GraphqlPaginationInput pagination,
                                       final List<String> selectedColumns) {
        final String strategy = pagination == null || pagination.strategy() == null
                ? "CURSOR" : pagination.strategy().toUpperCase(Locale.ROOT);
        final int limit = validateLimit(pagination == null
                ? 20 : pagination.limit() != null ? pagination.limit()
                : pagination.first() != null ? pagination.first() : 20);
        final SortDefinition requestedSort = sort(sort);
        final QueryResult result;
        if ("OFFSET".equals(strategy)) {
            final long offset = pagination == null || pagination.offset() == null ? 0L : pagination.offset();
            if (offset < 0) {
                throw new IllegalArgumentException("offset must be zero or greater");
            }
            result = graphqlRepository.findOffset(filter, selectedColumns, requestedSort.column(),
                    requestedSort.direction(), limit, offset);
        } else if ("KEYSET".equals(strategy)) {
            if (!"ID".equals(requestedSort.field())) {
                throw new IllegalArgumentException("KEYSET pagination requires sorting by ID");
            }
            final GraphqlCursorPayload boundary = pagination == null || pagination.sinceId() == null
                    ? null : new GraphqlCursorPayload("ID", requestedSort.direction(), pagination.sinceId(),
                    Long.valueOf(pagination.sinceId()));
            result = graphqlRepository.findCursor(filter, selectedColumns, "id", "ID",
                    requestedSort.direction(), "ASC".equals(requestedSort.direction()) ? boundary : null,
                    "DESC".equals(requestedSort.direction()) ? boundary : null, false, limit);
        } else if ("CURSOR".equals(strategy)) {
            result = graphqlRepository.findCursor(filter, selectedColumns, requestedSort.column(),
                    requestedSort.field(), requestedSort.direction(), decode(pagination == null ? null : pagination.after()),
                    decode(pagination == null ? null : pagination.before()), false, limit);
        } else {
            throw new IllegalArgumentException("pagination strategy must be CURSOR, KEYSET, or OFFSET");
        }
        return result.rows();
    }

    /** Persists a simulated transaction and returns the selected GraphQL shape. */
    @Transactional
    public SimulateTransactionPayload simulateInsert(final com.example.paginationlab.dto.SimulateInsertRequest input) {
        final SimulateInsertResponse inserted = paginationService.simulateInsert(input);
        final OrderTransaction transaction = transactionRepository.findById(inserted.id())
                .orElseThrow(() -> new IllegalStateException("Inserted transaction could not be reloaded"));
        return new SimulateTransactionPayload(toDto(transaction));
    }

    private GraphqlCursorPayload decode(final String cursor) {
        return cursor == null || cursor.isBlank() ? null : cursorCodec.decodeGraphql(cursor);
    }

    private String cursor(final TransactionDto row, final SortDefinition sort) {
        final String value = switch (sort.field()) {
            case "ID" -> String.valueOf(row.id());
            case "CREATED_AT" -> row.createdAt().toString();
            case "AMOUNT" -> row.amount().toPlainString();
            case "CUSTOMER_EMAIL" -> row.customerEmail();
            default -> throw new IllegalStateException("Unsupported sort field");
        };
        return cursorCodec.encodeGraphql(new GraphqlCursorPayload(
                sort.field(), sort.direction(), value, row.id()));
    }

    private SortDefinition sort(final TransactionSortInput input) {
        final String field = input == null || input.field() == null ? "CREATED_AT"
                : input.field().trim().toUpperCase(Locale.ROOT);
        final String direction = input == null || input.direction() == null ? "DESC"
                : input.direction().trim().toUpperCase(Locale.ROOT);
        if (!SORT_COLUMNS.containsKey(field)) {
            throw new IllegalArgumentException("sort field is not supported");
        }
        if (!"ASC".equals(direction) && !"DESC".equals(direction)) {
            throw new IllegalArgumentException("sort direction must be ASC or DESC");
        }
        return new SortDefinition(field, SORT_COLUMNS.get(field), direction);
    }

    private int validateLimit(final int value) {
        if (value < 1 || value > 100) {
            throw new IllegalArgumentException("first, last, and limit must be between 1 and 100");
        }
        return value;
    }

    private List<String> explain(final QueryResult result) {
        if (!explainAnalyze) {
            return List.of("EXPLAIN ANALYZE disabled by configuration");
        }
        try {
            return graphqlRepository.explain(result.sql(), result.parameters());
        } catch (Exception exception) {
            log.debug("Could not collect GraphQL EXPLAIN ANALYZE", exception);
            return List.of("EXPLAIN ANALYZE unavailable: " + exception.getClass().getSimpleName());
        }
    }

    private TransactionDto toDto(final OrderTransaction transaction) {
        return new TransactionDto(transaction.getId(), transaction.getPublicId(), transaction.getCustomerEmail(),
                transaction.getCategory(), transaction.getStatus(), transaction.getAmount(), transaction.getDescription(),
                transaction.getCreatedAt());
    }

    private record SortDefinition(String field, String column, String direction) {
    }
}
