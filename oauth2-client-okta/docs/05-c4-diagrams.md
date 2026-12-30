# C4 Diagrams

The diagrams use standard Mermaid flowcharts rather than experimental C4 Mermaid syntax.

## Level 1: System Context

```mermaid
flowchart TB
    classDef person fill:#0b3d91,color:#ffffff,stroke:#082f6c
    classDef system fill:#2563a6,color:#ffffff,stroke:#174a7e
    classDef external fill:#6b7280,color:#ffffff,stroke:#4b5563
    classDef datastore fill:#334155,color:#ffffff,stroke:#1e293b

    user(["Shopper<br/>[Person]<br/>Creates and views own orders"])

    subgraph orderSystem["OAuth2 Order Learning System [Software System]"]
        app["Order application<br/>[React + Spring Boot]<br/>BFF-secured order workflow"]
    end

    okta["Okta<br/>[External System]<br/>OIDC identity and JWT issuer"]

    user -->|"Uses in browser"| app
    user -->|"Signs in"| okta
    app -->|"OAuth2 protocol"| okta

    class user person
    class app system
    class okta external
```

## Level 2: Container Diagram

```mermaid
flowchart TB
    classDef person fill:#0b3d91,color:#ffffff,stroke:#082f6c
    classDef system fill:#2563a6,color:#ffffff,stroke:#174a7e
    classDef external fill:#6b7280,color:#ffffff,stroke:#4b5563
    classDef datastore fill:#334155,color:#ffffff,stroke:#1e293b

    shopper(["Shopper<br/>[Person]<br/>Uses the order UI"])
    okta["Okta<br/>[External System]<br/>Authorization and token endpoint"]

    subgraph system["OAuth2 Order Learning System [Software System]"]
        frontend["Frontend<br/>[React + Vite + Tailwind]<br/>Authentication and order UX"]
        bff["BFF Service<br/>[Spring Boot 4]<br/>Session and token custodian"]
        session[("Session<br/>[Servlet Session]<br/>OAuth2 authorized clients")]
        orders["Order Service<br/>[Spring Boot Resource Server]<br/>Owns order operations"]
        store[("Order Store<br/>[In-memory Repository]<br/>Orders grouped by owner")]

        frontend -->|"Cookie API [HTTPS/HTTP]"| bff
        bff -->|"Stores session"| session
        bff -->|"Bearer orders [HTTP]"| orders
        orders -->|"Persists locally"| store
    end

    shopper -->|"Uses browser"| frontend
    shopper -->|"Signs in"| okta
    bff -->|"OIDC protocol"| okta
    orders -->|"Validates issuer"| okta

    class shopper person
    class frontend,bff,orders system
    class okta external
    class session,store datastore
```

## Level 3: Component Diagram

```mermaid
flowchart TB
    classDef person fill:#0b3d91,color:#ffffff,stroke:#082f6c
    classDef system fill:#2563a6,color:#ffffff,stroke:#174a7e
    classDef external fill:#6b7280,color:#ffffff,stroke:#4b5563
    classDef datastore fill:#334155,color:#ffffff,stroke:#1e293b

    frontend["Frontend Features<br/>[React TypeScript]<br/>Auth, profile, order form and list"]

    subgraph bffFeature["BFF Service [Container]"]
        bffController["API Controllers<br/>[Spring MVC]<br/>User, order proxy, logout"]
        bffService["BFF Services<br/>[Spring Services]<br/>Proxy and identity orchestration"]
        authConfig["Security Config<br/>[Spring Security]<br/>OIDC, CORS, CSRF, cookie"]
        tokenClient["Token Client<br/>[Authorized Client Manager]<br/>Refresh and clock skew"]
        restClient["Downstream Client<br/>[RestClient]<br/>Bearer attachment and retry"]
        bffErrors["Exception Handler<br/>[RestControllerAdvice]<br/>Standard BFF errors"]
        bffDto["API DTOs<br/>[Java Records]<br/>Requests and responses"]

        bffController --> bffService
        bffController --> bffDto
        bffService --> tokenClient
        bffService --> restClient
        bffErrors -.->|"Maps errors"| bffController
        authConfig -.->|"Protects"| bffController
    end

    subgraph orderFeature["Order Feature [Container]"]
        orderController["Order Controller<br/>[Spring MVC]<br/>Internal create and list API"]
        orderService["Order Service<br/>[Spring Service]<br/>Validation and business logic"]
        ownerResolver["Owner Resolver<br/>[JWT Claim Mapper]<br/>Email with sub fallback"]
        orderRepository["Order Repository<br/>[Repository Interface]<br/>Owner-filtered operations"]
        memoryRepo["Memory Repository<br/>[Concurrent Implementation]<br/>Thread-safe snapshots"]
        orderStore[("Order Store<br/>[In-memory]<br/>Owner-keyed orders")]
        orderErrors["Exception Handler<br/>[RestControllerAdvice]<br/>Standard API errors"]
        orderDto["Order DTOs + Model<br/>[Java Records]<br/>Immutable contracts"]

        orderController --> orderService
        orderService --> ownerResolver
        orderService --> orderRepository
        orderRepository --> memoryRepo
        memoryRepo --> orderStore
        orderService --> orderDto
        orderErrors -.->|"Maps errors"| orderController
    end

    okta["Okta<br/>[External System]<br/>OIDC and JWT signing keys"]
    frontend -->|"BFF cookie API"| bffController
    tokenClient -->|"Code refresh"| okta
    restClient -->|"Bearer request"| orderController
    ownerResolver -->|"Validated JWT"| okta

    class frontend,bffController,bffService,authConfig,tokenClient,restClient,bffErrors,bffDto system
    class orderController,orderService,ownerResolver,orderRepository,memoryRepo,orderErrors,orderDto system
    class okta external
    class orderStore datastore
```

## Level 4: Code Diagram

```mermaid
classDiagram
    class UserController {
        -UserService userService
        +UserProfile currentUser()
    }

    class OrderBffController {
        -OrderProxyService orderProxyService
        +OrderResponse create(CreateOrderRequest request)
        +List~OrderResponse~ list()
    }

    class OrderProxyService {
        -OAuth2AuthorizedClientManager authorizedClientManager
        -OrderRestClient orderRestClient
        +OrderResponse create(CreateOrderRequest request)
        +List~OrderResponse~ list()
    }

    class OrderRestClient {
        -RestClient restClient
        +OrderResponse create(CreateOrderRequest request, String token)
        +List~OrderResponse~ list(String token)
    }

    class OrderController {
        -OrderService orderService
        +OrderResponse create(CreateOrderRequest request, Jwt jwt)
        +List~OrderResponse~ list(Jwt jwt)
    }

    class OrderService {
        -OrderRepository orderRepository
        -OrderOwnerResolver ownerResolver
        -Clock clock
        +OrderResponse create(CreateOrderRequest request, Jwt jwt)
        +List~OrderResponse~ list(Jwt jwt)
    }

    class OrderOwnerResolver {
        +String resolve(Jwt jwt)
    }

    class OrderRepository {
        <<interface>>
        +Order save(Order order)
        +List~Order~ findAllByOwner(String owner)
    }

    class InMemoryOrderRepository {
        -Map~String,List~Order~~ ordersByOwner
        +Order save(Order order)
        +List~Order~ findAllByOwner(String owner)
    }

    class CreateOrderRequest {
        <<record>>
        +String item
        +int quantity
    }

    class OrderResponse {
        <<record>>
        +UUID id
        +String item
        +int quantity
        +Instant createdAt
    }

    class Order {
        <<record>>
        +UUID id
        +String owner
        +String item
        +int quantity
        +Instant createdAt
    }

    OrderBffController --> OrderProxyService
    OrderProxyService --> OrderRestClient
    OrderRestClient --> OrderController
    OrderController --> OrderService
    OrderService --> OrderOwnerResolver
    OrderService --> OrderRepository
    OrderRepository <|.. InMemoryOrderRepository
    OrderService --> Order
    OrderBffController --> CreateOrderRequest
    OrderBffController --> OrderResponse
    OrderController --> CreateOrderRequest
    OrderController --> OrderResponse
```

## Critical Request Interaction

```mermaid
flowchart LR
    frontend["OrderForm<br/>[React Component]"]
    api["apiFetch<br/>[Frontend Service]"]
    controller["OrderBffController<br/>[BFF Controller]"]
    proxy["OrderProxyService<br/>[BFF Service]"]
    downstream["OrderRestClient<br/>[BFF Client]"]
    resource["OrderController<br/>[Resource Controller]"]
    service["OrderService<br/>[Domain Service]"]
    repository["OrderRepository<br/>[Repository]"]

    frontend -->|"submit"| api
    api -->|"POST cookie + CSRF"| controller
    controller -->|"validated DTO"| proxy
    proxy -->|"Attach/refresh token"| downstream
    downstream -->|"POST bearer"| resource
    resource -->|"derive owner"| service
    service -->|"save"| repository
```
