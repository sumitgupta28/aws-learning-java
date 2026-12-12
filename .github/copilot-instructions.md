# Java & Spring Boot Architecture Standards

## Package Structure (Package-by-Feature)
- Place the main `@SpringBootApplication` class at the root package (e.g., `com.company.project`).
- Organize code by domain/feature first (e.g., `com.company.project.order`, `com.company.project.payment`), never by top-level technical layer.
- Within each feature package, use only these sub-packages:
    - `controller`: `@RestController` endpoints only
    - `service`: Business logic interfaces and implementations (`@Service`)
    - `repository`: Spring Data JPA/JDBC interfaces (`@Repository`)
    - `domain`: JPA `@Entity` classes and domain models
    - `dto`: Immutable Java `record` classes for API requests/responses
    - `mapper`: MapStruct or manual entity-to-DTO mappers
    - `exception`: create exception package and Custom exception classes and `@ControllerAdvice` for global exception 
      handling
    - `config`: Spring `@Configuration` classes, beans, and properties
    - `util`: Utility classes and helpers (avoid static methods; prefer Spring beans)
    - `test`: Unit and integration tests for the feature (e.g., `OrderControllerTest`, `OrderServiceTest`)
    - `integration`: Integration tests that span multiple features or external systems (e.g., `OrderPaymentIntegrationTest`)
    - `common`: Shared classes used across multiple features (e.g., `BaseEntity`, `AuditFields`, `ErrorResponse`)
    - `security`: Security configuration, filters, and authentication/authorization classes
    - `event`: Domain events, event listeners, and event publishers
    - `batch`: Batch processing jobs, readers, writers, and processors
    - `cache`: Caching configuration and cache-related classes
    - `validation`: Custom validation annotations and validators
    - `metrics`: Custom metrics, monitoring, and Prometheus/Grafana integration
    - `websocket`: WebSocket configuration and handlers
    - `graphql`: GraphQL schema, resolvers, and configuration
    - `scheduler`: Scheduled tasks and cron jobs
- Place cross-cutting concerns in top-level shared packages: `config`, `exception`, and `common`.

## Layering & Dependency Rules
- Enforce strict unidirectional flow: `Controller -> Service -> Repository`.
- Never expose `@Entity` classes in Controller signatures; always map to/from DTOs.
- Never inject a `Repository` directly into a `Controller`.
- Keep business logic inside `@Service` classes, never in Controllers or Entities.
- Use `@Transactional` only in Service layer methods, never in Controllers or Repositories.
- 

# Documentation
- Use Javadoc for all public classes and methods.
- Use meaningful class and method names that clearly convey their purpose.
- Generate project and feature `README.md` files in the repository reference-documentation style: start with a concise
  title and architecture summary, then include a `Decision: problem / alternatives / chosen approach` section, Mermaid
  architecture or flow diagrams where the design has multiple components, and Markdown tables for layout, ports, and
  configuration. Document prerequisites, exact local startup commands, end-to-end verification commands with expected
  outcomes, tests, development without containers, deployment when applicable, and design notes/known gaps. Keep every
  command runnable from the documented working directory and explain external-service, data-reset, and port-collision
  behavior explicitly.
- Use `@ApiOperation` and `@ApiResponse` annotations for Swagger documentation on all REST endpoints.
- Use `@Schema` annotations for DTOs to provide clear API documentation.
- Use `README.md` files in each feature package to explain the purpose and structure of that package.
- In README.md files, include diagrams or flowcharts to illustrate complex workflows or relationships between 
  components. use Mermaid.js.
- Use `@Deprecated` annotation for any deprecated classes or methods, and provide a clear explanation in the Javadoc.
- Use `CHANGELOG.md` to document all changes, enhancements, and bug fixes in the project.

## Coding Standards
- Always use constructor injection (`private final` fields with `@RequiredArgsConstructor` or explicit constructors). Never use field `@Autowired`.
- Annotate service classes with `@Transactional(readOnly = true)` and write methods with `@Transactional`.
- Apply Jakarta Validation (`@Valid`, `@NotNull`, `@NotBlank`) on request DTOs.
- Always include the exact `package` declaration at the top of every generated file.
- Use `record` classes for DTOs to ensure immutability and reduce boilerplate code.
- Use `@Slf4j` for logging and avoid using `System.out.println()` or `e.printStackTrace()`. Ensure all log messages 
  are meaningful and provide context and application flow can be traced easily.
- ensure that all public methods have Javadoc comments explaining their purpose, parameters, and return values.
- Use `Optional` for return types in service methods when a value may be absent, instead of returning `null`.
- Use `@Transactional` on service methods that modify the database, and ensure that read-only methods are annotated with `@Transactional(readOnly = true)`.
- Use `@ControllerAdvice` to handle exceptions globally and return meaningful error responses to clients.
- Use `@RestController` for all REST endpoints and avoid using `@Controller` unless you are serving HTML views.
- Use `@RequestMapping` at the class level to define a common base path for all endpoints in a controller.
- Use `@GetMapping`, `@PostMapping`, `@PutMapping`, and `@DeleteMapping` for specific HTTP methods in controller methods.
- Use `@PathVariable` and `@RequestParam` annotations to bind URL parameters to method parameters in controller methods.
- Use `@RequestBody` annotation to bind request payloads to method parameters in controller methods.
- Use `@ResponseStatus` annotation to specify the HTTP status code for successful responses in controller methods.
- Use `@ExceptionHandler` methods in `@ControllerAdvice` classes to handle specific exceptions and return appropriate error responses.
- Use `@Valid` annotation on request DTOs to trigger validation and return meaningful error responses for invalid requests.
- Use `@Schema` annotations on DTO fields to provide clear API documentation and validation constraints.
- Use `@ApiOperation` and `@ApiResponse` annotations on controller methods to provide clear API documentation for Swagger.
- Use `@Slf4j` annotation on classes to enable logging and log meaningful messages at appropriate levels (INFO, DEBUG, ERROR).


## Code formatting
- Use a consistent code style and formatting across the project. Use an IDE formatter or a tool like Checkstyle or Spotless to enforce code style rules.
- Use 4 spaces for indentation, and avoid using tabs.
- Use a consistent naming convention for classes, methods, and variables (e.g., camelCase for methods and variables, PascalCase for classes).
- Keep lines of code within 120 characters for better readability.
- Use blank lines to separate logical blocks of code, and avoid excessive vertical whitespace.
- Use meaningful variable names that clearly convey their purpose, and avoid using single-letter variable names except for loop counters or temporary variables.
- Use `final` keyword for variables that are not intended to be reassigned, to improve code clarity and maintainability.

## Code Commit Guidelines
- Use imperative mood in commit messages (e.g., "Add feature" instead of "Added feature").
- Include a brief description of the change in the commit message.
- .gitignore should be used to exclude files that are not relevant to the project (e.g., IDE files, build artifacts).