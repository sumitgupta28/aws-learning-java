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
- Place cross-cutting concerns in top-level shared packages: `config`, `exception`, and `common`.

## Layering & Dependency Rules
- Enforce strict unidirectional flow: `Controller -> Service -> Repository`.
- Never expose `@Entity` classes in Controller signatures; always map to/from DTOs.
- Never inject a `Repository` directly into a `Controller`.
- Keep business logic inside `@Service` classes, never in Controllers or Entities.

## Coding Standards
- Always use constructor injection (`private final` fields with `@RequiredArgsConstructor` or explicit constructors). Never use field `@Autowired`.
- Annotate service classes with `@Transactional(readOnly = true)` and write methods with `@Transactional`.
- Apply Jakarta Validation (`@Valid`, `@NotNull`, `@NotBlank`) on request DTOs.
- Always include the exact `package` declaration at the top of every generated file.
- Use `record` classes for DTOs to ensure immutability and reduce boilerplate code.
- Use `@Slf4j` for logging and avoid using `System.out.println()` or `e.printStackTrace()`.
- Use `Optional` for return types in service methods when a value may be absent, instead of returning `null`.