---
applyTo: "**/*.java"
---

# Java Data-Oriented Programming (DOP) Standards

Follow these principles when writing or refactoring Java code:

- **Records for Data:** Default to Java `record`s for domain data, DTOs, events, and value objects instead of classes or Lombok annotations. Enforce invariants and perform defensive copies (`List.copyOf`, `Map.copyOf`) in compact constructors.
- **Sealed Interfaces for Variants:** Model closed sets of variants with distinct fields as a `sealed interface` implemented by `record`s. Co-locate small hierarchies inside the interface and omit `permits`. Use `enum` only when variants carry no differing data.
- **Strict Immutability:** Avoid mutators/setters. Model state changes as pure functions that return new immutable instances, and prefer unmodifiable collections (`Stream.toList()`, `List.of()`).
- **Disciplined `Optional`:** Use `Optional<T>` exclusively for method return types—never for `record` components, fields, or method parameters. Avoid `Optional.get()`; use functional combinators (`map`, `orElseThrow`).
- **Exhaustive `switch` Expressions:** Process `sealed interface` types using pattern-matching `switch` expressions (including record patterns) without a `default` branch so the compiler verifies all cases are handled.
- **Pure Functions:** Favor pure functions that do not produce side effects. This ensures predictability, easier testing, and safer concurrent execution.
- **Minimal Mutability:** When mutability is unavoidable, confine it to the smallest possible scope and clearly document its usage to prevent unintended side effects.
- **Encapsulation of State:** Keep internal state private and expose it through controlled accessors or methods that maintain invariants and immutability guarantees.
- **Defensive Copies:** When exposing collections or mutable objects, always return defensive copies to prevent external modification of internal state.
- **Avoid Leaking References:** Never expose internal mutable objects or collections directly; always provide controlled access through methods that return copies or immutable views.
- **Immutability by Default:** Prefer immutable types for fields, method parameters, and return types. Only use mutable types when absolutely necessary and clearly document their usage.
- **Controlled Side Effects:** When side effects are required, ensure they are well-documented, predictable, and confined to specific, controlled locations in the codebase.
- **Explicit Dependencies:** Make all dependencies explicit through constructor injection or method parameters, avoiding hidden dependencies that can lead to unpredictable behavior.
- **Separation of Concerns:** Ensure that each class or module has a single responsibility and that different concerns are clearly separated to maintain modularity and reduce coupling.
- **Explicit Contracts:** Define clear and explicit contracts for classes and methods, specifying preconditions, postconditions, and invariants to ensure correct usage and maintainability.
- **Fail-Fast Principle:** Detect and handle errors as early as possible, preferably at the point of failure, to prevent propagation of invalid state and simplify debugging. 
- **Consistency and Predictability:** Ensure that similar operations and methods behave consistently across the codebase, reducing surprises and making the system easier to understand and maintain.
- **Documentation of Intent:** Clearly document the intent and rationale behind design decisions, especially when deviating from standard practices, to aid future maintainers in understanding the code's purpose and constraints. 