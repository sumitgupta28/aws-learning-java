# C4 Architecture Diagrams

All diagrams use standard Mermaid flowcharts for GitHub rendering compatibility.

## Level 1 — System Context

```mermaid
flowchart TB
    customer(["Customer / Operator<br/>[Person]<br/>Submits and reads orders"])
    developer(["Developer<br/>[Person]<br/>Runs and tests pattern scenarios"])

    subgraph system["Order Pattern Platform [Software System]"]
        platform["Order Processing System<br/>[Spring Boot]<br/>Checkout, inventory, payment"]
    end

    payment["Payment Gateway<br/>[External System]<br/>Charges and refunds"]
    erp["Legacy ERP<br/>[External System]<br/>Receives order records"]
    channels["Notification Channels<br/>[External System]<br/>Email, SMS, webhooks"]

    customer -->|"Sends orders [HTTPS]"| platform
    developer -->|"Runs tests [CLI]"| platform
    platform -->|"Charges order [Adapter]"| payment
    platform -->|"Exports order [ERP]"| erp
    platform -->|"Delivers notices [Bridge]"| channels

    classDef person fill:#0b3d91,color:#fff,stroke:#06285e
    classDef system fill:#2563eb,color:#fff,stroke:#1e40af
    classDef external fill:#64748b,color:#fff,stroke:#475569
    classDef datastore fill:#334155,color:#fff,stroke:#1e293b
    class customer,developer person
    class platform system
    class payment,erp,channels external
```

## Level 2 — Container Diagram

```mermaid
flowchart TB
    user(["API Client<br/>[Person]<br/>Checks out and retrieves"])

    subgraph app["Order Pattern Platform [Software System]"]
        api["Backend Service<br/>[Java 25 / Spring Boot]<br/>REST and domain workflow"]
        actuator["Actuator Endpoints<br/>[Spring Boot Actuator]<br/>Health and metrics"]
        store[("In-Memory Stores<br/>[Concurrent Maps]<br/>Orders and reservations")]
        cache[("Catalog Cache<br/>[Bounded In-Process Cache]<br/>Product specifications")]
        events["Lifecycle Events<br/>[Spring Events]<br/>Observer notifications"]
    end

    payment["Payment Provider<br/>[External System]<br/>Charge/refund adapter"]
    erp["Legacy ERP<br/>[External System]<br/>Order adapter target"]
    channels["Delivery Providers<br/>[External System]<br/>Notification outputs"]

    user -->|"Calls API [HTTPS]"| api
    api -->|"Reads and writes [In-process]"| store
    api -->|"Resolves metadata [Proxy]"| cache
    api -->|"Publishes [Events]"| events
    actuator -.->|"Monitors [Metrics]"| api
    api -->|"Charges and refunds"| payment
    api -->|"Exports order"| erp
    api -->|"Delivers documents"| channels

    classDef person fill:#0b3d91,color:#fff,stroke:#06285e
    classDef system fill:#2563eb,color:#fff,stroke:#1e40af
    classDef external fill:#64748b,color:#fff,stroke:#475569
    classDef datastore fill:#334155,color:#fff,stroke:#1e293b
    class user person
    class api,actuator,events system
    class store,cache datastore
    class payment,erp,channels external
```

## Level 3 — Component Diagram

```mermaid
flowchart TB
    client(["HTTP Client<br/>[Person]<br/>Sends JSON requests"])

    subgraph backend["Backend Service [Spring Boot Container]"]
        subgraph order["Order Feature [Package]"]
            controller["Order Controller<br/>[Spring MVC]<br/>HTTP contracts"]
            facade["Order Checkout Facade<br/>[Service]<br/>Single entry point"]
            workflow["Checkout Workflow<br/>[Service]<br/>Template orchestration"]
            mediator["Workflow Mediator<br/>[Service]<br/>Coordinates domains"]
            validation["Validation Chain<br/>[Validation]<br/>Ordered policies"]
            commands["Order Commands<br/>[Command]<br/>Execute and undo"]
            domain["Order Domain<br/>[Domain]<br/>Builder, composite, state"]
            patterns["Strategy / Visitor / Memento<br/>[Behavioral Components]<br/>Rules and traversal"]
            repository["Order Repository<br/>[Repository]<br/>Thread-safe storage"]
            mapper["Order Mapper<br/>[Mapper]<br/>Domain and DTO mapping"]
            dto["Order DTOs<br/>[Records]<br/>Immutable API contracts"]
            exceptions["Global and Order Exceptions<br/>[Exception]<br/>Standard failures"]
        end

        subgraph inventory["Inventory Feature [Package]"]
            inv["Inventory Service<br/>[Service]<br/>Reserve and release"]
            proxy["Catalog Proxy<br/>[Proxy]<br/>Guard and cache"]
            flyweight["Product Flyweight Factory<br/>[Singleton Bean]<br/>Share specifications"]
        end

        subgraph payment["Payment Feature [Package]"]
            pay["Payment Service<br/>[Service]<br/>Core processor"]
            decorators["Payment Decorators<br/>[Decorator]<br/>Retry, logging, audit"]
            adapter["ERP / Gateway Adapter<br/>[Adapter]<br/>External translation"]
            regional["Regional Fulfillment Factory<br/>[Abstract Factory]<br/>Region components"]
        end

        events["Lifecycle Events<br/>[Observer]<br/>Publish and listen"]
        bridge["Document / Notification Bridge<br/>[Bridge]<br/>Abstraction and channel"]
    end

    client -->|"Sends JSON"| controller
    controller -->|"Calls"| facade
    facade --> mapper
    facade --> workflow
    workflow --> mediator
    mediator --> validation
    mediator --> commands
    mediator --> inv
    mediator --> pay
    mediator --> events
    commands --> domain
    domain --> patterns
    domain --> repository
    controller --> dto
    exceptions -.->|"Handles"| controller
    inv --> proxy
    proxy --> flyweight
    pay --> decorators
    decorators --> adapter
    mediator --> regional
    events --> bridge

    classDef person fill:#0b3d91,color:#fff,stroke:#06285e
    classDef system fill:#2563eb,color:#fff,stroke:#1e40af
    classDef external fill:#64748b,color:#fff,stroke:#475569
    classDef datastore fill:#334155,color:#fff,stroke:#1e293b
    class client person
    class controller,facade,workflow,mediator,validation,commands,domain,patterns,repository,mapper,dto,exceptions,inv,proxy,flyweight,pay,decorators,adapter,regional,events,bridge system
```

## Level 4 — Code Diagram

```mermaid
classDiagram
    class OrderCheckoutFacade {
        +checkout(OrderCheckoutRequest) OrderResponse
        +findById(String) Optional~OrderResponse~
    }

    class AbstractCheckoutWorkflow {
        +execute(OrderCheckoutRequest) OrderResponse
        #validate(OrderCheckoutRequest) void
        #buildOrder(OrderCheckoutRequest) Order
        #afterPayment(Order) void
    }

    class OrderWorkflowMediator {
        +coordinate(CheckoutContext) CheckoutResult
    }

    class OrderCommand {
        <<interface>>
        +execute() CommandResult
        +undo() void
    }

    class ReserveInventoryCommand {
        +execute() CommandResult
        +undo() void
    }

    class ChargePaymentCommand {
        +execute() CommandResult
        +undo() void
    }

    class OrderLineComponent {
        <<interface>>
        +calculateTotal() BigDecimal
        +calculateWeight() BigDecimal
        +iterator() Iterator~OrderLineComponent~
        +accept(OrderVisitor) Object
    }

    class OrderBundle {
        -children: List~OrderLineComponent~
    }

    class OrderLineItem

    class OrderVisitor {
        <<interface>>
        +visitItem(OrderLineItem) Object
        +visitBundle(OrderBundle) Object
    }

    class Order {
        -state: OrderState
        +pay() void
        +ship() void
        +cancel() void
        +snapshot() OrderMemento
        +restore(OrderMemento) void
    }

    class PaymentProcessor {
        <<interface>>
        +charge(PaymentRequest) PaymentResult
        +refund(String) RefundResult
    }

    class PaymentProcessorDecorator {
        <<abstract>>
        #delegate: PaymentProcessor
    }

    OrderCheckoutFacade --> AbstractCheckoutWorkflow
    AbstractCheckoutWorkflow --> OrderWorkflowMediator
    OrderWorkflowMediator --> OrderCommand
    OrderCommand <|.. ReserveInventoryCommand
    OrderCommand <|.. ChargePaymentCommand
    OrderLineComponent <|.. OrderBundle
    OrderLineComponent <|.. OrderLineItem
    OrderBundle o-- OrderLineComponent
    OrderLineComponent --> OrderVisitor
    Order o-- OrderLineComponent
    PaymentProcessor <|.. PaymentProcessorDecorator
    ChargePaymentCommand --> PaymentProcessor
```

## Critical Pattern Interaction

```mermaid
flowchart LR
    Facade["Facade"] --> Template["Template Method"]
    Template --> Chain["Chain of Responsibility"]
    Template --> Mediator["Mediator"]
    Mediator --> Command["Command"]
    Command --> Reserve["Inventory Reserve"]
    Command --> Decorator["Payment Decorator"]
    Decorator --> Adapter["Gateway Adapter"]
    Reserve --> Proxy["Catalog Proxy"]
    Proxy --> Flyweight["Flyweight"]
    Template --> Builder["Builder"]
    Builder --> Composite["Composite"]
    Composite --> Iterator["Iterator"]
    Composite --> Visitor["Visitor"]
    Mediator --> State["State"]
    Mediator --> Memento["Memento"]
    Mediator --> Observer["Observer"]
    Observer --> Bridge["Bridge"]
```
