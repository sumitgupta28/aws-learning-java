# spring-temporal

Trip booking demo built on [Temporal](https://temporal.io) and Spring Boot. A single REST call starts a durable
workflow that books a flight, a hotel and ground transport as a **Saga**: if any step fails, the steps that already
succeeded are undone in reverse order. If all bookings succeed, the workflow waits up to 2 minutes for a user
confirmation **signal** before it confirms or cancels the trip.

Unlike the other demos in this repository, it uses no AWS services and does not need Floci.

## Decision: problem / alternatives / chosen approach

- **Problem:** A multi-step trip booking must survive process failures and compensate earlier steps if a later booking
  fails.
- **Alternatives:** Imperative rollback code in one request transaction, message choreography, or a database job queue.
- **Chosen approach:** Model the booking as a durable Temporal workflow using a Saga, retryable activities, and a
  confirmation signal, keeping workflow state and replay semantics managed by Temporal.

## Stack

| Piece | Version / value |
|---|---|
| Java | 21 (Gradle toolchain) |
| Spring Boot | 3.5.4 (`spring-boot-starter-web`) |
| Temporal Java SDK | `io.temporal:temporal-sdk:1.22.2` (plain SDK, no Temporal Spring Boot starter) |
| API docs | springdoc-openapi 2.8.9 (Swagger UI) |
| Temporal server | `temporalio/auto-setup:1.28.1` + Postgres 13 (`docker-compose.yml`) |
| Task queue | `TRAVEL_TASK_QUEUE` |

## Ports

| Service | Port |
|---|---|
| Spring Boot app | `9191` |
| Swagger UI | http://localhost:9191/swagger-ui.html |
| Temporal frontend (gRPC, used by the SDK) | `7233` |
| Temporal Web UI | http://localhost:8089 (8088 is taken by the `outbox-pattern-cdc` Jenkins) |
| Postgres (Temporal persistence) | `5432` |

## Architecture

```mermaid
flowchart LR
    client([HTTP client / Swagger UI])

    subgraph app["Spring Boot app :9191"]
        ctrl["TravelWorkflowController<br/>/travel/book<br/>/travel/confirm/{userId}"]
        starter["TravelBookingWorkflowStarter<br/>(WorkflowClient)"]
        subgraph worker["Temporal Worker (TRAVEL_TASK_QUEUE)"]
            wf["TravelWorkflowImpl<br/>(Saga + signal)"]
            act["TravelActivitiesImpl<br/>(flight / hotel / transport)"]
        end
    end

    subgraph temporal["docker compose"]
        server["Temporal server :7233"]
        pg[(Postgres :5432)]
        ui["Temporal Web UI :8089"]
    end

    client --> ctrl --> starter
    starter -- "start workflow / signal" --> server
    server <-- "poll tasks / report results" --> worker
    wf --> act
    server --> pg
    ui --> server
```

The same Spring Boot process is both the **client** (starts workflows and sends signals) and the **worker** (runs
workflow and activity code). Temporal stores the workflow history in Postgres, so a running workflow survives an
application restart and resumes where it stopped.

## Workflow flow

```mermaid
flowchart TD
    start([POST /travel/book]) --> flight[bookFlight]
    flight -->|ok| addF[register cancelFlight] --> hotel[bookHotel]
    hotel -->|ok| addH[register cancelHotel] --> transport[arrangeTransport]
    transport -->|ok| addT[register cancelTransport] --> wait{"Workflow.await<br/>confirmation signal<br/>(timeout 2 min)"}

    wait -->|"signal received<br/>POST /travel/confirm/{userId}"| confirm[confirmBooking]
    wait -->|timeout| cancel[cancelBooking]

    flight -->|"fails after 3 attempts"| comp
    hotel -->|"fails after 3 attempts"| comp
    transport -->|"fails after 3 attempts"| comp

    comp["saga.compensate()<br/>run registered compensations<br/>in reverse order, sequentially"]
    comp --> failed([Workflow fails: ActivityFailure rethrown])
    confirm --> done
    cancel --> done
    done([Workflow completes])
```

Each activity runs with a 10 s start-to-close timeout and up to 3 attempts (Temporal default exponential backoff).
A compensation is registered only **after** its activity succeeds, so a failed step is not compensated itself.
After compensating, the workflow rethrows the `ActivityFailure`, so a rolled-back booking shows as *Failed* in the
Temporal UI.

### Default run: compensation path

`TravelActivitiesImpl.arrangeTransport` throws a `RuntimeException("Simulated transport arrangement failure ...")`
whenever the `userId` contains the keyword from `travel.transport-failure-keyword` (default `failed`, case-insensitive),
so a booking for e.g. `userId=failed-u1` takes the compensation path:

```mermaid
sequenceDiagram
    autonumber
    participant C as Client
    participant API as Spring Boot (controller + starter)
    participant T as Temporal server
    participant W as Worker (workflow + activities)

    C->>API: POST /travel/book {userId, destination, travelDate}
    API->>T: start workflow "travel_" + userId on TRAVEL_TASK_QUEUE
    API-->>C: 200 "Travel booking workflow travel_... started ..."
    T->>W: workflow task
    W->>W: bookFlight ✔ (register cancelFlight)
    W->>W: bookHotel ✔ (register cancelHotel)
    loop 3 attempts
        W->>W: arrangeTransport ✘ RuntimeException
    end
    W->>W: saga.compensate(): cancelHotel, then cancelFlight
    W->>T: workflow failed (ActivityFailure)
```

To try the confirmation path, start a booking with a `userId` that does not contain the keyword (e.g. `u1`) and
send the signal within 2 minutes.

## Code map

| Class | Role |
|---|---|
| `controller/TravelWorkflowController` | REST endpoints `/travel/book` and `/travel/confirm/{userId}` |
| `controller/GlobalExceptionHandler` | RFC 7807 `ProblemDetail`: `WorkflowExecutionAlreadyStarted` becomes 409, `WorkflowNotFoundException` 404 |
| `starter/TravelBookingWorkflowStarter` | Uses the injected `WorkflowClient` to start the workflow (ID `travel_<userId>`) and send the signal |
| `workflow/TravelWorkflow` | `@WorkflowInterface`: `bookTrip` (`@WorkflowMethod`) and `sendConfirmationSignal` (`@SignalMethod`) |
| `workflow/TravelWorkflowImpl` | Saga orchestration, retry/timeout options, `Workflow.await` with a 2-minute timeout. Not a Spring bean (Temporal creates one instance per execution); logs through the replay-aware `Workflow.getLogger` |
| `activities/TravelActivities(Impl)` | Booking and cancel activities, a Spring `@Service` (log only; comments mark where REST, gRPC and Kafka calls would go) |
| `config/TemporalConfig` | Beans for `WorkflowServiceStubs` (`temporal.target`), `WorkflowClient` and `WorkerFactory`; Spring starts the worker and shuts it down with the context |
| `dto/TravelRequest` | `userId`, `destination`, `travelDate` |

## Running

```bash
cd spring-temporal

# 1. Temporal server + Postgres + Web UI
docker compose up -d

# 2. App (worker + REST API) on :9191
./gradlew bootRun
# or, with a different failure keyword:
./gradlew bootRun --args='--travel.transport-failure-keyword=boom'
```

Gradle 8.14 cannot run on JDK 25; if that is your default JDK, prefix commands with
`JAVA_HOME=$(/usr/libexec/java_home -v 21)` (macOS).

Configuration (`application.properties`):

| Property | Default | Meaning |
|---|---|---|
| `temporal.target` | `127.0.0.1:7233` | Temporal frontend gRPC address |
| `travel.transport-failure-keyword` | `failed` | `arrangeTransport` fails for any `userId` containing this keyword (case-insensitive) to show the Saga compensation; empty disables it |

Start a booking:

```bash
curl -X POST http://localhost:9191/travel/book \
  -H 'Content-Type: application/json' \
  -d '{"userId":"u1","destination":"Paris","travelDate":"2026-12-24"}'
```

Start a booking that fails in `arrangeTransport` and gets compensated:

```bash
curl -X POST http://localhost:9191/travel/book \
  -H 'Content-Type: application/json' \
  -d '{"userId":"failed-u2","destination":"Paris","travelDate":"2026-12-24"}'
```

Confirm it within 2 minutes (only reachable when the `userId` does not contain the failure keyword):

```bash
curl -X POST http://localhost:9191/travel/confirm/u1
```

Error responses are RFC 7807 problem details:

| Situation | Status |
|---|---|
| `POST /travel/book` while a booking for the same `userId` is still running | 409 Conflict |
| `POST /travel/confirm/{userId}` with no running booking for that user | 404 Not Found |

A new booking for the same user can be started once the previous workflow has closed.

Then open the Temporal Web UI at http://localhost:8089, namespace `default`, and look at workflow `travel_u1` to see
the event history, retries and compensations.

Stop everything with `docker compose down` (add `-v` to also drop the Postgres volume and all workflow history).

## Tests

```bash
./gradlew test
```

No Temporal server or Docker needed:

- `TravelWorkflowImplTest` runs the workflow in Temporal's `TestWorkflowEnvironment` (time skipping) with mocked
  activities: compensation in reverse order plus a failed workflow, confirmation by signal, and cancellation after the
  2-minute timeout.
- `TravelWorkflowControllerTest` (`@WebMvcTest`) covers the path variable on confirm and the 409/404 mappings.
