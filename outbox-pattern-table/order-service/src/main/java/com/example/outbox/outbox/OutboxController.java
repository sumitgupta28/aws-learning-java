package com.example.outbox.outbox;

import java.util.Comparator;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;

@RestController
@RequestMapping("/api/outbox-events")
public class OutboxController {

    private static final int LIMIT = 100;

    private final DynamoDbTable<OutboxEvent> outboxTable;

    public OutboxController(DynamoDbTable<OutboxEvent> outboxEventTable) {
        this.outboxTable = outboxEventTable;
    }

    /** Demo view of the outbox table, newest first. A full scan is fine for a demo, not for production. */
    @GetMapping
    public List<OutboxEvent> list() {
        return outboxTable.scan().items().stream()
                .sorted(Comparator.comparing(OutboxEvent::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(LIMIT)
                .toList();
    }
}
