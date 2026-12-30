# Order Feature

The order feature owns aggregate construction, lifecycle transitions, API contracts, validation, pricing,
documents, traversal, events, and checkout orchestration.

## Decision

Use `OrderCheckoutFacade` as the application boundary, `AbstractCheckoutWorkflow` for invariant sequencing,
and `OrderWorkflowMediator` to keep order, inventory, and payment services from depending on one another.

## Key Flows

- Create: validation chain -> prototype clone -> pricing strategies/factories -> reserve/charge commands
- Failure: refund/release commands -> restore memento -> observer event
- Read: repository -> domain/DTO mapper -> visitor-flattened response

```mermaid
flowchart LR
    Client["REST Client"] --> Facade["OrderCheckoutFacade"]
    Facade --> Workflow["AbstractCheckoutWorkflow"]
    Workflow --> Chain["OrderValidationChain"]
    Workflow --> Mediator["OrderWorkflowMediator"]
    Mediator --> Reserve["ReserveInventoryCommand"]
    Mediator --> Charge["ChargePaymentCommand"]
    Mediator --> Memento["OrderMemento"]
    Mediator --> Events["Order Lifecycle Events"]
```

See the project [README](../../../README.md) for the complete pattern map and runnable commands.

