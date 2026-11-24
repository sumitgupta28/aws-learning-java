# spring-temporal

Trip booking demo built on [Temporal](https://temporal.io) and Spring Boot. A single REST call starts a durable
workflow that books a flight, a hotel and ground transport as a **Saga**: if any step fails, the steps that already
succeeded are undone in reverse order. If all bookings succeed, the workflow waits up to 2 minutes for a user
confirmation **signal** before it confirms or cancels the trip.

Unlike the other demos in this repository, it uses no AWS services and does not need Floci.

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
    comp --> done
    confirm --> done
    cancel --> done
    done([Workflow completes])
```

Each activity runs with a 10 s start-to-close timeout and up to 3 attempts (Temporal default exponential backoff).
A compensation is registered only **after** its activity succeeds, so a failed step is not compensated itself.

### Default run: compensation path

`TravelActivitiesImpl.arrangeTransport` deliberately throws `RuntimeException("Simulated transport arrangement
failure!")`, so out of the box every run takes the compensation path:

```mermaid
sequenceDiagram
    autonumber
    participant C as Client
    participant API as Spring Boot (controller + starter)
    participant T as Temporal server
    participant W as Worker (workflow + activities)

    C->>API: POST /travel/book {userId, destination, travelDate}
    API->>T: start workflow "travel_" + userId on TRAVEL_TASK_QUEUE
    API-->>C: 200 "Travel booking workflow started ..."
    T->>W: workflow task
    W->>W: bookFlight ✔ (register cancelFlight)
    W->>W: bookHotel ✔ (register cancelHotel)
    loop 3 attempts
        W->>W: arrangeTransport ✘ RuntimeException
    end
    W->>W: saga.compensate(): cancelHotel, then cancelFlight
    W->>T: workflow completed
```

To try the confirmation path, comment out the `throw` in `arrangeTransport`, restart the app, start a booking and
send the signal within 2 minutes.

## Code map

| Class | Role |
|---|---|
| `controller/TravelWorkflowController` | REST endpoints `/travel/book` and `/travel/confirm/{userId}` |
| `starter/TravelBookingWorkflowStarter` | Builds a `WorkflowClient`, starts the workflow (ID `travel_<userId>`) and sends the signal |
| `workflow/TravelWorkflow` | `@WorkflowInterface`: `bookTrip` (`@WorkflowMethod`) and `sendConfirmationSignal` (`@SignalMethod`) |
| `workflow/TravelWorkflowImpl` | Saga orchestration, retry/timeout options, `Workflow.await` with a 2-minute timeout |
| `activities/TravelActivities(Impl)` | Booking and cancel activities (log only; comments mark where REST, gRPC and Kafka calls would go) |
| `config/TemporalConfig` | `WorkflowServiceStubs` (defaults to `localhost:7233`), `WorkerFactory`, worker registration and start |
| `dto/TravelRequest` | `userId`, `destination`, `travelDate` |

## Running

```bash
cd spring-temporal

# 1. Temporal server + Postgres + Web UI
docker compose up -d

# 2. App (worker + REST API) on :9191
./gradlew bootRun
```

Start a booking:

```bash
curl -X POST http://localhost:9191/travel/book \
  -H 'Content-Type: application/json' \
  -d '{"userId":"u1","destination":"Paris","travelDate":"2026-12-24"}'
```

Confirm it (within 2 minutes, only reachable when `arrangeTransport` does not throw). The handler binds `userId` with
`@RequestParam`, so it must be passed as a query parameter; the path segment is required by the mapping but ignored:

```bash
curl -X POST 'http://localhost:9191/travel/confirm/u1?userId=u1'
```

Then open the Temporal Web UI at http://localhost:8089, namespace `default`, and look at workflow `travel_u1` to see
the event history, retries and compensations.

Stop everything with `docker compose down` (add `-v` to also drop the Postgres volume and all workflow history).

## Known issues and caveats

These are present in the current code; they are documented here, not fixed.

- **`/travel/confirm/{userId}` uses `@RequestParam`** instead of `@PathVariable`, so `userId` is read from the query
  string. Calling `/travel/confirm/u1` without `?userId=u1` returns 400.
- **Workflow ID is `travel_<userId>`**: starting a second booking for the same user while the first one is still
  running fails with `WorkflowExecutionAlreadyStarted` (surfaces as HTTP 500).
- **Failures are swallowed**: `bookTrip` catches `Exception`, compensates and then completes normally, so a
  compensated booking shows as *Completed* (not *Failed*) in the Temporal UI.
- **Logging**: the workflow uses the Lombok `@Slf4j` logger instead of `Workflow.getLogger(...)`, so its log lines are
  repeated when Temporal replays the workflow history.
- **Spring wiring**: `TravelWorkflowImpl` is annotated `@Service` although Temporal instantiates workflows itself;
  the worker registers `new TravelActivitiesImpl()` rather than the Spring bean; and `TemporalConfig` starts the
  worker from `@PostConstruct` by calling its own `@Bean` methods, which is why
  `spring.main.allow-circular-references=true` is set. The worker is never shut down explicitly.
- **No tests** exist yet. Temporal's `temporal-testing` module (`TestWorkflowEnvironment`) would allow testing the
  Saga and the signal timeout without a server.
