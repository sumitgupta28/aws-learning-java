# Payment Service Backend

Spring Boot 3.5 backend for event-sourced payment commands, transactional outbox delivery, ordered CQRS projection,
time travel, and administrative replay. PostgreSQL/Flyway are the persistence source of truth.

Run from this directory:

```bash
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./gradlew test
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./gradlew bootRun
```

The backend expects PostgreSQL on `localhost:5432` and listens on `8080`. Use the project-level
[`README.md`](../README.md) for the architecture and full-stack commands.

