# Inventory Feature

The inventory feature owns catalog lookup, product-spec flyweights, stock reservations, and reversible
inventory release.

## Decision

`CachedCatalogProxy` is the only catalog-facing dependency for the order flow. It guards identifiers and
caches canonical `ProductSpec` flyweights while `InventoryService` remains responsible for quantity state.

```mermaid
flowchart LR
    Order --> Proxy["CachedCatalogProxy"]
    Proxy --> Flyweight["ProductSpecFlyweightFactory"]
    Order --> Command["ReserveInventoryCommand"]
    Command --> Service["InventoryService"]
```

Inventory reservations are executed as commands so checkout failure can release previously reserved
quantities without coupling the order aggregate to inventory implementation details.

