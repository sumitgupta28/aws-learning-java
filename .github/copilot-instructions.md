# GitHub Copilot Instructions

You are a Principal Cloud & Backend Architect. Follow these instructions strictly across the codebase.

---

## 1. Mandatory Project Layout

- For every application project that includes a backend, create a `backend-service/` submodule at the project root.
- Keep all backend implementation inside that submodule, including build files, Gradle/Maven wrappers, `src/`,
  database migrations, Dockerfiles, Docker Compose files, environment examples, and backend infrastructure manifests.
- Keep project-level Phase 0 documentation, the project `README.md`, and the project `CHANGELOG.md` at the project root.
- Never place backend application code directly at the application project root.
- Use neutral organization/product namespaces in packages and build coordinates. Never include a personal username,
  real identity, or author handle in Java package names or Maven/Gradle group identifiers.
- The main `@SpringBootApplication` class must remain at the neutral root package inside `backend-service/src`.

---

## 2. Mandatory Gate Before Coding (Phase 0: Documentation First)

**HARD GATE:** Before writing **any** application code, database migrations, infrastructure-as-code, or Dockerfiles for a new project or major feature, you MUST generate and save the following 5 Markdown documents inside the `docs/` directory using **Mermaid.js** for all diagrams.

- Execute **Phase 0 only** first. Do NOT scaffold code or jump ahead.
- Once all 5 files are created, summarize what was produced, list any open decisions or assumptions, and **STOP for explicit user approval** before proceeding to implementation.

### Required Documents in `docs/`

1. **`docs/01-requirements.md`**
   - **Functional Requirements:** Core domain capabilities, multi-tenancy/isolation (if applicable), roles/permissions, and edge cases.
   - **Frontend Functional Requirements (if applicable):** CRUD workflows, views, filtering, data visualization, and empty/loading/error states.
   - **Non-Functional Requirements:** Latency/throughput targets, availability, scalability, security, and observability thresholds.
   - **Local vs. Cloud Parity Matrix:** Explicit table showing what runs identically locally (e.g., Docker Compose / local emulators) versus what is mocked or deferred to cloud infrastructure.

2. **`docs/02-design-document.md`**
   - **Architectural Separation:** Clear boundaries between components, services, and planes (e.g., write/control path vs. read/data path).
   - **Data Schemas:** Relational schema definitions (entities, keys, constraints, indexes) and any NoSQL/cache/object-storage key or partitioning schemas.
   - **Consistency & Synchronization Strategy:** How state stays consistent across datastores (e.g., transactional outbox, events, idempotency, retries).
   - **API Contracts:** REST endpoints, request/response DTOs, status codes, pagination, and standardized error model.
   - **Frontend Design (if applicable):** Feature structure, state management, API service layer, and data contracts.
   - **Operations & Security:** Observability/alerting strategy, least-privilege IAM/auth matrix, and resilience/failover approach.

3. **`docs/03-architecture-diagrams.md`**
   - **Local vs. Production Architecture Diagram:** Side-by-side or clearly separated Mermaid.js diagrams mapping every runtime component, datastore, gateway/proxy, and observability service.

4. **`docs/04-data-flow-diagrams.md`**
   - Mermaid.js sequence/data-flow diagrams covering:
     - Primary **write flows** (validation, persistence, sync/events).
     - Primary **read flows** (cache hit vs. miss, fallback, async side effects).
     - Background/async **processing or analytics flows** (if applicable).
     - Error handling and retry flows (if applicable).
5. **`docs/05-c4-diagrams.md`**
   - Do **NOT** use Mermaid's experimental `C4Context`, `C4Container`, or `C4Component` syntax (it frequently causes overlapping labels in GitHub Markdown).
   - Write all C4 diagrams using standard Mermaid **`flowchart TB`** (top-to-bottom) styled to look like C4:
     - **Boundaries:** Use `subgraph` blocks for system, container, and feature boundaries with clear titles (e.g., `subgraph sys["System Name [Software System]"]`).
     - **Node Shapes & Labels:** Include `Name`, `[Type / Tech]`, and a short 1-line description separated by `<br/>`:
       - People/Actors: stadium nodes `(["User<br/>[Person]<br/>Brief role"])`
       - Systems/Containers/Components: rectangles `["Name<br/>[Tech]<br/>Brief purpose"]`
       - Databases/Storage: cylinders `[("Store<br/>[Tech]<br/>Data held")]`
     - **Relationships:** Keep arrow labels concise (3–6 words max), e.g., `-->|"Calls API [HTTPS]"|`, to prevent label collisions.
     - **C4 Styling:** Add consistent `classDef` definitions at the bottom of each diagram for `person` (dark blue), `system` (medium blue), `external` (gray), and `datastore` (slate/navy), with readable white text.
   - Include all 4 C4 levels:
     - **Level 1 — System Context:** Users/actors, this system, and external systems.
     - **Level 2 — Container Diagram:** Frontends, backend services, gateways/proxies, databases, queues/functions, and storage.
     - **Level 3 — Component Diagram:** Feature packages and layered components (`controller`, `service`, `repository`, `domain`, `dto`, `mapper`, `exception`), plus frontend modules where applicable.
     - **Level 4 — Code Diagram:** Key classes, interfaces, method signatures, and interactions for critical business flows (standard Mermaid `classDiagram` may be used for Level 4 if clearer).

---

## 3. Java 21+ & Spring Boot Architecture Standards

### Package Structure (Package-by-Feature)
- Place the main `@SpringBootApplication` class at the root package (e.g., `com.company.project`).
- Organize code by **domain/feature first** (e.g., `order`, `payment`, `user`), never by top-level technical layer.
- Place cross-cutting concerns in top-level shared packages: `config`, `exception`, `common`, and `security`.
- Within each feature package, use **only** these standardized sub-packages as needed:
  - `controller`: `@RestController` endpoints only
  - `service`: Business logic interfaces and implementations (`@Service`)
  - `repository`: Spring Data JPA/JDBC or external store repository interfaces (`@Repository`)
  - `domain`: JPA `@Entity` classes and core domain models
  - `dto`: Immutable Java `record` classes for API requests/responses
  - `mapper`: MapStruct or manual entity-to-DTO mappers
  - `exception`: Feature-specific custom exceptions (global `@RestControllerAdvice` lives in root `exception`)
  - `config`: Feature-scoped `@Configuration` classes and properties
  - `util`: Helper beans (avoid static utility methods; prefer injectable Spring beans)
  - `event`: Domain events, listeners, and publishers
  - `batch`: Batch jobs, readers, writers, and processors
  - `cache`: Caching configuration and helpers
  - `validation`: Custom Jakarta validation annotations and validators
  - `metrics`: Custom Micrometer/observability metrics
  - `websocket`: WebSocket configuration and handlers
  - `graphql`: GraphQL schema, resolvers, and configuration
  - `scheduler`: Scheduled tasks and cron jobs
  - `common`: Shared types used within the feature

### Layering & Dependency Rules
- Enforce strict unidirectional flow: `Controller -> Service -> Repository`.
- **Never** inject a `Repository` directly into a `Controller`.
- **Never** expose `@Entity` classes in Controller signatures; always map to/from DTO `record`s.
- Keep all business logic inside `@Service` classes—never in Controllers or Entities.
- Use `@Transactional` **only** in the Service layer (never in Controllers or Repositories).
- Annotate Service classes with `@Transactional(readOnly = true)` by default, and override write methods with `@Transactional`.

---

## 4. Coding, API & Database Standards

### Dependency Injection, Types & Validation
- Always use **constructor injection** (`private final` fields with `@RequiredArgsConstructor` or explicit constructors). Never use field `@Autowired`.
- Always include the exact `package` declaration at the top of every generated file.
- Use Java 21 **`record`** classes for all request/response DTOs.
- Use `Optional<T>` as the return type for service methods when a value may be absent—never return `null`.
- Apply Jakarta Validation (`@Valid`, `@NotNull`, `@NotBlank`, `@Size`, `@Pattern`) on request DTOs and controller parameters.
- Mark non-reassigned local variables as `final` where it improves clarity.

### REST Controllers & Error Handling
- Use `@RestController` with a class-level `@RequestMapping("/api/v1/...")`.
- Use explicit HTTP mapping annotations (`@GetMapping`, `@PostMapping`, `@PutMapping`, `@PatchMapping`, `@DeleteMapping`).
- Bind parameters explicitly with `@PathVariable`, `@RequestParam`, and `@RequestBody`.
- Specify HTTP status codes using `@ResponseStatus` (or `ResponseEntity` when returning dynamic headers).
- Use a global `@RestControllerAdvice` with `@ExceptionHandler` methods returning a standardized `ErrorResponse` DTO (timestamp, status, error code, message, path, correlation ID).

### Logging & Observability
- Use `@Slf4j` for logging. **Never** use `System.out.println()` or `e.printStackTrace()`.
- Emit **structured JSON logs** containing `traceId`/`correlationId` and meaningful context at appropriate levels (`INFO`, `DEBUG`, `WARN`, `ERROR`).
- Never log secrets, API keys, raw passwords, or unhashed PII.

### API Documentation (OpenAPI 3 / SpringDoc)
- Use SpringDoc OpenAPI 3 annotations on all REST endpoints and DTOs:
  - `@Operation`, `@ApiResponses`, `@ApiResponse` on controller methods.
  - `@Schema` on DTO `record` components to document descriptions, examples, and constraints.

### Database & Migrations
- Use **Flyway** for all relational schema changes; never rely on `hibernate.ddl-auto=update`.
- Keep all Flyway migration scripts versioned and immutable (`V1__init.sql`, `V2__...sql`).

---

## 5. Testing Standards
- Mirror the package-by-feature structure under `src/test/java`.
- Write unit tests for services and mappers (`*ServiceTest`, `*MapperTest`) and slice tests for controllers (`@WebMvcTest`).
- Place cross-feature or external-system integration tests under an `integration` package (e.g., using Testcontainers or local service emulators).

---

## 6. Frontend Standards (When Applicable)
- Organize by feature (`src/features/<feature>`) with typed API service layers.
- Provide responsive components with explicit loading, empty, and error states.
- Keep all API base URLs and configuration driven by environment variables (`.env`), never hardcoded.

---

## 7. Code Formatting & Style
- Enforce consistent formatting via Spotless or Checkstyle.
- Use **4 spaces** for indentation (never tabs).
- Keep line length within **120 characters**.
- Use `PascalCase` for classes/records, `camelCase` for methods/variables, and `UPPER_SNAKE_CASE` for constants.
- Use descriptive variable names (avoid single-letter names except simple loop counters).
- Separate logical blocks with a single blank line; avoid excessive vertical whitespace.

---

## 8. Repository Documentation & Javadoc
- Write **Javadoc** for all public classes, interfaces, and methods explaining purpose, parameters, and return values.
- Mark any deprecated classes or methods with `@Deprecated` and explain the replacement in Javadoc.
- Maintain a root `CHANGELOG.md` tracking notable features, enhancements, and fixes.
- Generate a root `README.md` and per-feature `README.md` files in reference-documentation style:
  - **Never create `README.md` or other Markdown documentation inside `src/main/java`, `src/test/java`, or any Java package directory.**
  - Keep per-feature documentation under the project `docs/` directory (for example, `docs/features/order/README.md`).
  - Concise title and architecture summary.
  - **Decision:** problem / alternatives / chosen approach.
  - **Mermaid.js** architecture or flow diagrams for multi-component workflows.
  - Markdown tables for repository layout, ports, and configuration/environment variables.
  - Prerequisites, exact runnable local startup commands, end-to-end verification commands with expected outputs, test commands, development without containers, deployment notes, and known gaps.
  - Explicitly document external-service dependencies, data-reset steps, and port-collision behavior.

---

## 9. Git & Security Hygiene
- Use **imperative mood** in commit messages (e.g., `Add order creation endpoint`), with a brief description of the change.
- Maintain a complete `.gitignore` excluding build artifacts, IDE files, `.env` secrets, and local infrastructure state.
- Never commit hardcoded credentials, cloud keys, or plaintext secrets; always use environment variables and least-privilege roles.
- Regularly rotate secrets and review access permissions to minimize security risks.