package com.example.paginationlab.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;

import java.util.Map;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.Map;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Integration coverage for every pagination endpoint against PostgreSQL. */
@SpringBootTest(properties = "pagination.explain-analyze=false")
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class PaginationApiIT {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("pagination_lab_test")
            .withUsername("pagination")
            .withPassword("pagination");

    @DynamicPropertySource
    static void databaseProperties(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void returnsAllFivePaginationShapes() throws Exception {
        mockMvc.perform(get("/api/v1/transactions/offset").param("offset", "50000").param("limit", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(10)))
                .andExpect(jsonPath("$.pagination.totalElements").value(100000))
                .andExpect(jsonPath("$.diagnostics.countQueryExecuted").value(true));

        mockMvc.perform(get("/api/v1/transactions/page").param("page", "2").param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(10)))
                .andExpect(jsonPath("$.pagination.currentPage").value(2));

        final String firstCursorPage = mockMvc.perform(get("/api/v1/transactions/cursor").param("limit", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(5)))
                .andExpect(jsonPath("$.diagnostics.countQueryExecuted").value(false))
                .andReturn().getResponse().getContentAsString();
        final JsonNode cursorJson = objectMapper.readTree(firstCursorPage);
        final String nextCursor = cursorJson.path("pagination").path("nextCursor").asText();
        mockMvc.perform(get("/api/v1/transactions/cursor").param("cursor", nextCursor).param("limit", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(5)))
                .andExpect(jsonPath("$.pagination.hasPrevious").value(true));

        mockMvc.perform(get("/api/v1/transactions/keyset").param("sinceId", "99900").param("limit", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(99901))
                .andExpect(jsonPath("$.pagination.hasMore").value(true));

        mockMvc.perform(get("/api/v1/transactions/time")
                        .param("startTime", Instant.now().minusSeconds(172800).toString())
                        .param("limit", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(10)))
                .andExpect(jsonPath("$.pagination.nextTieBreakerId", greaterThan(0)));
    }

    @Test
    void executesGraphqlConnectionAndMutation() throws Exception {
        final String query = """
                query {
                  transactions(first: 5) {
                    edges { cursor node { id customerEmail category status } }
                    pageInfo { hasNextPage endCursor }
                    totalCount
                    diagnostics { queryStrategy countQueryExecuted selectedColumns }
                  }
                }
                """;

        mockMvc.perform(post("/graphql")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("query", query))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.transactions.edges", hasSize(5)))
                .andExpect(jsonPath("$.data.transactions.totalCount").value(100000))
                .andExpect(jsonPath("$.data.transactions.diagnostics.countQueryExecuted").value(true));
    }

    @Test
    void rejectsTamperedCursorAndSimulatesLiveInsert() throws Exception {
        mockMvc.perform(get("/api/v1/transactions/cursor").param("cursor", "not-a-valid-cursor"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid cursor"));

        mockMvc.perform(post("/api/v1/transactions/simulate-insert"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id", greaterThan(100000)));
    }

    @Test
    void graphqlConnectionSupportsProjectionFiltersCountAndFlexibleQueries() throws Exception {
        final String connectionQuery = """
                query Transactions($filter: TransactionFilter!) {
                  transactions(filter: $filter, sort: {field: CREATED_AT, direction: DESC}, first: 4) {
                    edges { cursor node { id category status createdAt } }
                    pageInfo { hasNextPage hasPreviousPage startCursor endCursor }
                    totalCount
                    diagnostics {
                      queryStrategy requestedFieldCount selectedColumns generatedSqlHint
                      explainAnalyze countQueryExecuted databaseTimeMs
                    }
                  }
                }
                """;
        final String connectionBody = objectMapper.writeValueAsString(Map.of(
                "query", connectionQuery,
                "variables", Map.of("filter", Map.of(
                        "categories", new String[]{"CLOUD"},
                        "statuses", new String[]{"COMPLETED"},
                        "minAmount", "100.00"))));

        final String firstPage = mockMvc.perform(post("/graphql")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(connectionBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.transactions.edges", hasSize(4)))
                .andExpect(jsonPath("$.data.transactions.edges[0].node.category").value("CLOUD"))
                .andExpect(jsonPath("$.data.transactions.totalCount", greaterThan(4)))
                .andExpect(jsonPath("$.data.transactions.diagnostics.queryStrategy").value("GRAPHQL_CURSOR"))
                .andExpect(jsonPath("$.data.transactions.diagnostics.countQueryExecuted").value(true))
                .andReturn().getResponse().getContentAsString();
        final String endCursor = objectMapper.readTree(firstPage)
                .path("data").path("transactions").path("pageInfo").path("endCursor").asText();
        final String cursorQuery = """
                query Next($cursor: String!) {
                  forward: transactions(first: 2, after: $cursor) { edges { node { id } } }
                  backward: transactions(last: 2, before: $cursor) { edges { node { id } } }
                }
                """;
        final String cursorBody = objectMapper.writeValueAsString(
                Map.of("query", cursorQuery, "variables", Map.of("cursor", endCursor)));
        mockMvc.perform(post("/graphql").contentType(MediaType.APPLICATION_JSON).content(cursorBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.forward.edges", hasSize(2)))
                .andExpect(jsonPath("$.data.backward.edges", hasSize(2)));

        final String flexibleBody = objectMapper.writeValueAsString(Map.of("query", """
                query {
                  searchTransactions(
                    filter: {statuses: [PENDING]}
                    sort: {field: ID, direction: ASC}
                    pagination: {strategy: OFFSET, offset: 20, limit: 3}
                  ) { id status }
                }
                """));
        mockMvc.perform(post("/graphql")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(flexibleBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.searchTransactions", hasSize(3)))
                .andExpect(jsonPath("$.data.searchTransactions[0].status").value("PENDING"));
    }

    @Test
    void graphqlMutationReturnsInsertedTransaction() throws Exception {
        final String body = objectMapper.writeValueAsString(Map.of("query", """
                mutation {
                  simulateTransactionInsert(input: {
                    customerEmail: "graphql@example.com"
                    category: CLOUD
                    status: COMPLETED
                    amount: "77.25"
                  }) { transaction { id customerEmail category amount createdAt } }
                }
                """));

        mockMvc.perform(post("/graphql").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.simulateTransactionInsert.transaction.customerEmail")
                        .value("graphql@example.com"))
                .andExpect(jsonPath("$.data.simulateTransactionInsert.transaction.category").value("CLOUD"));
    }
}
