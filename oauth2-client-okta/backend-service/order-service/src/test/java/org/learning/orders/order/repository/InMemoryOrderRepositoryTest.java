package org.learning.orders.order.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.learning.orders.order.model.Order;

class InMemoryOrderRepositoryTest {

  @Test
  void keepsConcurrentWritesForOwner() {
    final InMemoryOrderRepository repository = new InMemoryOrderRepository();

    IntStream.range(0, 100)
        .parallel()
        .forEach(
            index ->
                repository.save(
                    new Order(
                        UUID.randomUUID(),
                        "owner@example.com",
                        "Item " + index,
                        1,
                        Instant.parse("2026-01-10T10:15:30Z"))));

    assertThat(repository.findAllByOwner("owner@example.com")).hasSize(100);
  }

  @Test
  void returnsDefensiveImmutableSnapshots() {
    final InMemoryOrderRepository repository = new InMemoryOrderRepository();
    repository.save(
        new Order(
            UUID.randomUUID(),
            "owner@example.com",
            "Keyboard",
            1,
            Instant.parse("2026-01-10T10:15:30Z")));

    final List<Order> snapshot = repository.findAllByOwner("owner@example.com");

    assertThat(snapshot).isUnmodifiable();
  }
}
