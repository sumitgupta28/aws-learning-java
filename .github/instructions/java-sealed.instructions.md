---
applyTo: "**/*.java"
---

# Java Sealed Interface Guidelines

Follow these standards whenever generating or modifying Java domain models, DTOs, state machines, or error/result types:

- **Algebraic Data Types (Sum Types):** Model closed hierarchies with variant-specific payloads as a `sealed interface` implemented by `record`s.
- **Avoid Nullable Discriminators:** Do not generate `enum`s with variant-specific nullable fields or classes with `switch`/`type` flags and optional properties. Replace them with a `sealed interface`.
- **Simplicity Check:** If subtypes require zero fields, generate a standard `enum` instead of a `sealed interface`.
- **Co-location:** For small hierarchies, declare permitted `record` subtypes inside the `sealed interface` body and omit the `permits` keyword.
- **Exhaustive Switching:** Always consume `sealed interface` types using pattern-matching `switch` expressions without a `default` clause to preserve compile-time exhaustiveness checking.
- **Immutability & Finality:** Keep all permitted subtypes `final` (or `record`). Never use `non-sealed` unless explicitly instructed.
- **Defensive Copies:** When exposing collections or mutable objects in subtypes, always return defensive copies to prevent external modification of internal state.
- **Avoid Leaking References:** Never expose internal mutable objects or collections directly; always provide controlled access through methods that return copies or immutable views.
- **Immutability by Default:** Prefer immutable types for fields, method parameters, and return types in subtypes. Only use mutable types when absolutely necessary and clearly document their usage.
- **Controlled Side Effects:** When side effects are required in subtypes, ensure they are well-documented, predictable, and confined to specific, controlled locations in the codebase.
- **Explicit Dependencies:** Make all dependencies explicit through constructor injection or method parameters in subtypes, avoiding hidden dependencies that can lead to unpredictable behavior.
- **Separation of Concerns:** Ensure that each subtype has a single responsibility and that different concerns are clearly separated to maintain modularity and reduce coupling.
- **Explicit Contracts:** Define clear and explicit contracts for subtypes, specifying preconditions, postconditions, and invariants to ensure correct usage and maintainability.
- **Fail-Fast Principle:** Detect and handle errors as early as possible in subtypes, preferably at the point of failure, to prevent propagation of invalid state and simplify debugging.
- **Consistency and Predictability:** Ensure that similar operations and methods behave consistently across subtypes, reducing surprises and making the system easier to understand and maintain.
- **Documentation of Intent:** Clearly document the intent and rationale behind design decisions in subtypes, especially when deviating from standard practices, to aid future maintainers in understanding the code's purpose and constraints.

## Idiomatic Example

```java
public sealed interface FetchResult<T> {
    record Success<T>(T payload) implements FetchResult<T> {}
    record NotFound<T>(String resourceId) implements FetchResult<T> {}
    record Failure<T>(int errorCode, String message) implements FetchResult<T> {}
}
```
