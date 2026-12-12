package com.example.paginationlab.controller;

import com.example.paginationlab.dto.GraphqlPaginationInput;
import com.example.paginationlab.dto.GraphqlTransactionConnection;
import com.example.paginationlab.dto.SimulateInsertRequest;
import com.example.paginationlab.dto.SimulateTransactionPayload;
import com.example.paginationlab.dto.TransactionDto;
import com.example.paginationlab.dto.TransactionFilterInput;
import com.example.paginationlab.dto.TransactionSortInput;
import com.example.paginationlab.service.GraphqlTransactionService;
import graphql.schema.DataFetchingEnvironment;
import graphql.schema.DataFetchingFieldSelectionSet;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** GraphQL query and mutation resolvers for transaction pagination. */
@Controller
public class TransactionGraphqlController {

    private static final Map<String, String> FIELDS = new LinkedHashMap<>(Map.of(
            "id", "id",
            "publicId", "public_id",
            "customerEmail", "customer_email",
            "category", "category",
            "status", "status",
            "amount", "amount",
            "description", "description",
            "createdAt", "created_at"));

    private final GraphqlTransactionService graphQLService;

    /** Creates the GraphQL resolver controller. */
    public TransactionGraphqlController(final GraphqlTransactionService graphQLService) {
        this.graphQLService = graphQLService;
    }

    /** Resolves Relay connection pagination with projection-aware JDBC SQL. */
    @QueryMapping
    public GraphqlTransactionConnection transactions(
            @Argument final TransactionFilterInput filter,
            @Argument final TransactionSortInput sort,
            @Argument final Integer first,
            @Argument final String after,
            @Argument final Integer last,
            @Argument final String before,
            final DataFetchingEnvironment environment) {
        final DataFetchingFieldSelectionSet selection = environment.getSelectionSet();
        final List<String> columns = FIELDS.entrySet().stream()
                .filter(entry -> selection.contains("edges/node/" + entry.getKey()))
                .map(Map.Entry::getValue)
                .toList();
        return graphQLService.findConnection(filter, sort, first, after, last, before, columns,
                selection.contains("totalCount"));
    }

    /** Resolves flexible cursor, keyset, or offset lists. */
    @QueryMapping
    public List<TransactionDto> searchTransactions(
            @Argument final TransactionFilterInput filter,
            @Argument final TransactionSortInput sort,
            @Argument final GraphqlPaginationInput pagination,
            final DataFetchingEnvironment environment) {
        final DataFetchingFieldSelectionSet selection = environment.getSelectionSet();
        final List<String> columns = FIELDS.entrySet().stream()
                .filter(entry -> selection.contains(entry.getKey()))
                .map(Map.Entry::getValue)
                .toList();
        return graphQLService.search(filter, sort, pagination, columns);
    }

    /** Inserts a transaction through GraphQL. */
    @MutationMapping
    public SimulateTransactionPayload simulateTransactionInsert(@Argument final SimulateInsertRequest input) {
        return graphQLService.simulateInsert(input);
    }
}
