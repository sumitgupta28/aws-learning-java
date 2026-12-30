# Payment Feature

The payment feature owns deterministic charge/refund processing, composable payment concerns, and the
legacy ERP adapter.

## Decision

Core payment behavior implements `PaymentProcessor`. Logging, retry, and audit concerns decorate that
contract, while `LegacyErpAdapter` translates the order domain to a deliberately incompatible legacy
protocol.

```mermaid
flowchart LR
    OrderCommand["ChargePaymentCommand"] --> Logging["Logging Decorator"]
    Logging --> Retry["Retry Decorator"]
    Retry --> Audit["Audit Decorator"]
    Audit --> Core["CorePaymentProcessor"]
    Event["Paid Order Event"] --> Adapter["LegacyErpAdapter"]
```

The charge command supports undo through refund compensation. Deterministic tokens allow successful,
declined, transient, fraud, and post-payment failure scenarios to be tested without external credentials.

