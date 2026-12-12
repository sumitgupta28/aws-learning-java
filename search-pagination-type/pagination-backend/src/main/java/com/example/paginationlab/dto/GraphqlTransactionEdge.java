package com.example.paginationlab.dto;

/** One cursor-addressable transaction in a GraphQL connection. */
public record GraphqlTransactionEdge(String cursor, TransactionDto node) {
}
