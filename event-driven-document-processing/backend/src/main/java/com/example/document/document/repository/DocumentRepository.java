package com.example.document.document.repository;

import com.example.document.config.AwsProperties;
import com.example.document.document.domain.DocumentRecord;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;

import java.util.List;
import java.util.Optional;

/**
 * Persists document lifecycle records in DynamoDB.
 */
@Repository
public class DocumentRepository {

    private final DynamoDbTable<DocumentRecord> documents;

    /**
     * Creates the repository for the configured table.
     *
     * @param enhancedClient enhanced DynamoDB client
     * @param properties AWS resource configuration
     */
    public DocumentRepository(
            final DynamoDbEnhancedClient enhancedClient,
            final AwsProperties properties) {
        this.documents = enhancedClient.table(properties.documentsTable(),
                TableSchema.fromBean(DocumentRecord.class));
    }

    /**
     * Stores or replaces a document record.
     *
     * @param document record to persist
     * @return persisted record
     */
    public DocumentRecord save(final DocumentRecord document) {
        documents.putItem(document);
        return document;
    }

    /**
     * Finds a document by identifier.
     *
     * @param documentId partition key
     * @return matching document, if present
     */
    public Optional<DocumentRecord> findById(final String documentId) {
        return Optional.ofNullable(documents.getItem(Key.builder()
                .partitionValue(documentId)
                .build()));
    }

    /**
     * Lists all document records.
     *
     * @return all stored documents
     */
    public List<DocumentRecord> findAll() {
        return documents.scan().items().stream().toList();
    }

    /**
     * Deletes a document by identifier.
     *
     * @param documentId partition key
     */
    public void deleteById(final String documentId) {
        documents.deleteItem(Key.builder().partitionValue(documentId).build());
    }
}
