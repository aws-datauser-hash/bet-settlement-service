# Bet settlement service

A Spring Boot service that simulates settling sports bets. An event outcome is published to Kafka; the
service matches it to the pending bets on that event, sends one settlement request per bet through
RocketMQ, and a RocketMQ consumer settles each bet as won or lost.

Backend home assignment (Kafka & RocketMQ) by Hovhannes Chobanyan.

Built with Java 21, Spring Boot 4.2 (Web MVC, Validation, Data JPA, Spring for Apache Kafka, Actuator),
the Apache RocketMQ 5.5 client, an H2 in-memory database and Maven.

- [What it does](#what-it-does)
- [Run it](#run-it)
- [API](#api)
- [Configuration](#configuration)
- [Tests](#tests)
- [Design decisions and assumptions](#design-decisions-and-assumptions)
- [Limitations and next steps](#limitations-and-next-steps)
- [Troubleshooting](#troubleshooting)

## What it does

| # | Use case from the assignment | Where |
|---|------------------------------|-------|
| 1 | An API endpoint publishes an event outcome (event ID, event name, event winner ID) to the Kafka topic `event-outcomes` | `POST /api/v1/event-outcomes`: `EventOutcomeController` → `EventOutcomeService` → `KafkaEventOutcomePublisher` |
| 2 | A Kafka consumer listens to `event-outcomes` | `EventOutcomeKafkaListener` |
| 3 | The outcome is matched to the bets that need settling, by event ID, in an in-memory database | `BetMatchingService`, H2 in-memory database |
| 4 | A RocketMQ producer sends messages to `bet-settlements` | `RocketMqBetSettlementPublisher` (a real producer, not a mock) |
| 5 | A RocketMQ consumer listens to `bet-settlements` and settles the bets | `BetSettlementMessageListener` → `BetSettlementService` |

```mermaid
flowchart LR
    client([HTTP client]) -- "POST /api/v1/event-outcomes" --> api[EventOutcomeController]
    api --> outcomes[EventOutcomeService]
    outcomes --> kpub[KafkaEventOutcomePublisher]
    kpub -- "event-outcomes<br/>key = eventId" --> kafka[(Kafka)]
    kafka --> klistener[EventOutcomeKafkaListener]
    klistener --> matching[BetMatchingService]
    matching -- "pending bets<br/>of the event" --> db[(H2<br/>in-memory)]
    matching --> rpub[RocketMqBetSettlementPublisher]
    rpub -- "bet-settlements<br/>one message per bet<br/>key = betId" --> rocketmq[(RocketMQ)]
    rocketmq --> rlistener[BetSettlementMessageListener]
    rlistener --> settle[BetSettlementService]
    settle -- "WON / LOST" --> db
```

The code is split into a domain core and adapters around it (`src/main/java/com/sporty/betsettlement`):

| Package | Contents |
|---------|----------|
| `domain` | `Bet` (the aggregate that owns the settlement rule), `EventOutcome`, `BetSettlementMessage`, `BetStatus` |
| `application` | The use cases: `EventOutcomeService`, `BetMatchingService`, `BetSettlementService`, `BetService` |
| `application.port` | `EventOutcomePublisher` and `BetSettlementPublisher`, the interfaces the use cases send through |
| `controllers` | The REST controllers: `EventOutcomeController` and `BetController` |
| `payload.request` | Request bodies: `PublishEventOutcomeRequest` and `PlaceBetRequest` |
| `payload.response` | Response bodies: `EventOutcomeResponse` and `BetResponse` |
| `exceptions` | `BetNotFoundException`, `MessagePublishingException`, and `ApiExceptionHandler`, which turns errors into problem details |
| `infrastructure.kafka` | Kafka producer, listener, topic and error handling |
| `infrastructure.rocketmq` | RocketMQ producer, push consumer and message listener |
| `infrastructure.inmemory` | The alternative settlement transport that needs no broker |
| `persistence` | `BetRepository` (Spring Data JPA) and the demo data |

## Run it

### Prerequisites

- JDK 21. Maven is not needed: the Maven wrapper (`mvnw`, `mvnw.cmd`) downloads it.
- Docker with Compose v2, to run Kafka and RocketMQ.
- Free ports: 8080 (the service), 9092 (Kafka), 9876 (RocketMQ name server), 10909 and 10911 (RocketMQ broker).

### Start

```bash
docker compose up -d                  # Kafka, RocketMQ name server and broker
docker compose logs rocketmq-init     # repeat until it shows "Topic bet-settlements is ready"
./mvnw spring-boot:run                # Windows: .\mvnw.cmd spring-boot:run
```

The service starts on <http://localhost:8080>, creates the `event-outcomes` topic (3 partitions) and
loads five pending demo bets into the in-memory database:

| Bet | User | Event | Market | Backed winner | Amount |
|----:|------|-------|--------|---------------|-------:|
| 1 | USER-1 | EVT-1 | MATCH_WINNER | LIONS | 10.00 |
| 2 | USER-2 | EVT-1 | MATCH_WINNER | TIGERS | 25.50 |
| 3 | USER-3 | EVT-1 | MATCH_WINNER | LIONS | 5.00 |
| 4 | USER-1 | EVT-2 | MATCH_WINNER | WOLVES | 40.00 |
| 5 | USER-4 | EVT-2 | MATCH_WINNER | EAGLES | 15.00 |

### Try it

```bash
# The bets on EVT-1 are pending
curl -s 'http://localhost:8080/api/v1/bets?eventId=EVT-1'

# LIONS win EVT-1
curl -s -X POST http://localhost:8080/api/v1/event-outcomes \
  -H 'Content-Type: application/json' \
  -d '{"eventId": "EVT-1", "eventName": "Lions vs Tigers", "eventWinnerId": "LIONS"}'

# A moment later bets 1 and 3 are WON and bet 2 is LOST; the bets on EVT-2 are still pending
curl -s 'http://localhost:8080/api/v1/bets?eventId=EVT-1'
curl -s 'http://localhost:8080/api/v1/bets?eventId=EVT-2'
```

The outcome is answered with `202 Accepted` as soon as Kafka has stored it. Settlement then happens
asynchronously, usually within a second or two:

```json
[
  {"betId": 1, "userId": "USER-1", "eventId": "EVT-1", "eventMarketId": "MATCH_WINNER", "eventWinnerId": "LIONS",
   "betAmount": 10.00, "status": "WON", "settledAt": "2026-06-01T18:00:00.512Z"},
  {"betId": 2, "userId": "USER-2", "eventId": "EVT-1", "eventMarketId": "MATCH_WINNER", "eventWinnerId": "TIGERS",
   "betAmount": 25.50, "status": "LOST", "settledAt": "2026-06-01T18:00:00.519Z"},
  {"betId": 3, "userId": "USER-3", "eventId": "EVT-1", "eventMarketId": "MATCH_WINNER", "eventWinnerId": "LIONS",
   "betAmount": 5.00, "status": "WON", "settledAt": "2026-06-01T18:00:00.523Z"}
]
```

To try other scenarios, place a bet on a new event and then publish that event's outcome:

```bash
curl -s -X POST http://localhost:8080/api/v1/bets \
  -H 'Content-Type: application/json' \
  -d '{"userId": "USER-9", "eventId": "EVT-9", "eventMarketId": "MATCH_WINNER", "eventWinnerId": "EAGLES", "betAmount": 20}'
```

On Windows PowerShell, `Invoke-RestMethod` avoids the quoting rules of `curl`:

```powershell
Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/v1/event-outcomes -ContentType 'application/json' `
  -Body '{"eventId": "EVT-1", "eventName": "Lions vs Tigers", "eventWinnerId": "LIONS"}'
Invoke-RestMethod 'http://localhost:8080/api/v1/bets?eventId=EVT-1' | Format-Table
```

### What the logs show

Each step of the flow logs one line. Below, each line is cut down to the class name and the message;
the lines of different bets can interleave.

```text
KafkaEventOutcomePublisher     : Published outcome of event EVT-1 (winner LIONS) to event-outcomes-<partition> at offset <offset>
EventOutcomeKafkaListener      : Received outcome of event EVT-1 from event-outcomes-<partition> at offset <offset>
BetMatchingService             : Event EVT-1 was won by LIONS: dispatching settlement of 3 pending bet(s)
RocketMqBetSettlementPublisher : Sent settlement of bet 1 to RocketMQ topic bet-settlements (msgId <id>)
RocketMqBetSettlementPublisher : Sent settlement of bet 2 to RocketMQ topic bet-settlements (msgId <id>)
RocketMqBetSettlementPublisher : Sent settlement of bet 3 to RocketMQ topic bet-settlements (msgId <id>)
BetSettlementService           : Bet 1 settled as WON: user USER-1 backed LIONS on event EVT-1, winner was LIONS, stake 10.00
BetSettlementService           : Bet 2 settled as LOST: user USER-2 backed TIGERS on event EVT-1, winner was LIONS, stake 25.50
BetSettlementService           : Bet 3 settled as WON: user USER-3 backed LIONS on event EVT-1, winner was LIONS, stake 5.00
```

Publishing the same outcome again is safe: it logs `No pending bets on event EVT-1; nothing to settle`.

### Without RocketMQ

The assignment allows mocking the RocketMQ producer. The `in-memory` settlement transport does that: it
logs each settlement payload (`[in-memory transport] bet-settlements <- {...}`) and settles the bet
in-process. Kafka is still used for the outcomes.

```bash
docker compose up -d kafka
./mvnw spring-boot:run -Dspring-boot.run.arguments=--app.settlement.transport=in-memory
# PowerShell: .\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--app.settlement.transport=in-memory"
```

### Stop

Stop the service with Ctrl+C, then run `docker compose down`. The database is in-memory, so every start
begins with just the demo bets.

## API

| Method and path | Purpose | Success | Errors |
|-----------------|---------|---------|--------|
| `POST /api/v1/event-outcomes` | Publish an event outcome to Kafka | `202 Accepted`, echoes the outcome | `400` invalid body, `503` Kafka did not accept it |
| `POST /api/v1/bets` | Place a pending bet | `201 Created`, with a `Location` header pointing at the bet | `400` invalid body |
| `GET /api/v1/bets` | All bets, in the order they were placed; `?eventId=` keeps one event's bets | `200 OK` | |
| `GET /api/v1/bets/{betId}` | One bet | `200 OK` | `404` no such bet |
| `GET /actuator/health` | Health check | `200 OK` | |

Request bodies:

```jsonc
// POST /api/v1/event-outcomes: all fields are required; the IDs are at most 64 characters, the name 255
{"eventId": "EVT-1", "eventName": "Lions vs Tigers", "eventWinnerId": "LIONS"}

// POST /api/v1/bets: eventWinnerId is the selection the user backs;
// betAmount is positive, with at most 2 decimal places
{"userId": "USER-9", "eventId": "EVT-9", "eventMarketId": "MATCH_WINNER", "eventWinnerId": "EAGLES", "betAmount": 20}
```

A bet is returned as `betId`, `userId`, `eventId`, `eventMarketId`, `eventWinnerId`, `betAmount`,
`status` (`PENDING`, `WON` or `LOST`) and `settledAt` (ISO-8601, `null` while pending).

Errors use RFC 9457 problem details (`application/problem+json`). Validation errors list the failing
fields:

```json
{"title": "Bad Request", "status": 400, "detail": "Request validation failed", "errors": {"eventWinnerId": "must not be blank"}}
{"title": "Bet not found", "status": 404, "detail": "Bet 99 does not exist"}
{"title": "Message broker unavailable", "status": 503, "detail": "The message broker did not accept the message. Please retry later."}
```

## Configuration

The settings live in `src/main/resources/application.yml`. Any of them can be overridden with a
command-line argument (`--app.settlement.transport=in-memory`) or an environment variable
(`APP_SETTLEMENT_TRANSPORT=in-memory`).

| Property | Default | Meaning |
|----------|---------|---------|
| `app.settlement.transport` | `rocketmq` | `rocketmq` sends settlements through RocketMQ; `in-memory` logs them and settles in-process |
| `spring.kafka.bootstrap-servers` | `localhost:9092` | Kafka brokers |
| `app.kafka.event-outcomes.topic` | `event-outcomes` | Topic for outcomes, created at startup with `partitions` (3) and `replicas` (1) |
| `app.kafka.event-outcomes.send-timeout` | `15s` | How long the API waits for Kafka to acknowledge an outcome |
| `app.rocketmq.name-server` | `localhost:9876` | RocketMQ name server |
| `app.rocketmq.topic` | `bet-settlements` | Topic for settlement requests |
| `app.rocketmq.producer-group` / `consumer-group` | `bet-settlement-producer` / `bet-settlement-consumer` | RocketMQ groups. Messages that keep failing end up in `%DLQ%bet-settlement-consumer` |
| `app.rocketmq.send-timeout` | `3s` | How long a send waits for the broker |
| `app.demo-data.enabled` | `true` | Load the five demo bets at startup |
| `server.port` | `8080` | HTTP port |

## Tests

```bash
./mvnw verify      # Windows: .\mvnw.cmd verify
```

The build runs 50 tests and needs neither Docker nor running brokers:

| Level | What it covers |
|-------|----------------|
| Domain | `BetTest`: the settlement rule, idempotency, and the checks on IDs and amounts |
| Application | Matching, idempotent settlement and bet queries (`BetMatchingServiceTest`, `BetSettlementServiceTest`, `BetServiceTest`) |
| Web | `EventOutcomeControllerTest`, `BetControllerTest`: status codes, validation errors, problem details |
| Adapters | Kafka publisher; RocketMQ publisher, listener (retry and dead-letter decisions) and consumer start-up |
| Persistence | `BetRepositoryTest`: the queries and the mapping |
| Integration | With an embedded Kafka broker: the outcome on the wire (plain JSON, keyed by event ID), and the whole flow with the in-memory transport, including a malformed record that must not block the topic. With no broker at all: a `503` when Kafka is unreachable |
| End to end | `RocketMqSettlementFlowIntegrationTest` starts a real Kafka broker and a real RocketMQ name server and broker inside the test JVM, then places bets, publishes an outcome and waits for the settlement, all through the HTTP API |

The embedded RocketMQ needs `rocketmq-broker` and `rocketmq-namesrv`, on the test classpath only. The
pom excludes two of their dependencies: one would have changed a library version on the application's
classpath, and the other would have added a second SLF4J provider. The tests set `user.home` to
`target/`, so RocketMQ's logs end up in `target/logs/rocketmqlogs`.

The Docker Compose file follows the documented setup of the official Kafka and RocketMQ images. It
was not run while this service was being developed, because Docker was not available on that machine.
The flow it serves is the one the end-to-end test exercises against real brokers.

## Design decisions and assumptions

**Data model**
- A bet has the fields the assignment lists (bet ID, user ID, event ID, event market ID, event winner
  ID, bet amount) plus `status` (`PENDING`, `WON`, `LOST`), `settledAt`, and a `version` for optimistic
  locking.
- A bet's `eventWinnerId` is the selection the user backed. An outcome's `eventWinnerId` is the actual
  winner. The bet is won when the two are equal and lost otherwise.
- The outcome carries no market, so bets are matched by event ID alone, and every bet on the event is
  treated as a bet on its winner. The market ID travels in the settlement message so a consumer can
  tell markets apart later.
- There are no odds in the model, so settling decides only won or lost; no payout is computed.

**Delivery guarantees**
- Both brokers deliver at least once, so settlement is idempotent. An already-settled bet is left
  untouched, and optimistic locking stops two concurrent settlements of the same bet from both
  succeeding.
- Outcomes are keyed by event ID, so all outcomes of an event land on one Kafka partition, in order.
- Settlement messages are keyed by bet ID, so a bet's messages can be looked up in RocketMQ.

**Publishing**
- The API answers `202 Accepted` only after Kafka has acknowledged the outcome (`acks=all`). If Kafka
  is unreachable, the API answers `503` after about 5 seconds rather than hanging.
- Outcomes are plain JSON with no Java type headers, so other consumers need none of this service's
  classes.
- The RocketMQ send is synchronous. Anything but `SEND_OK` is an error, so the Kafka record is retried
  and the bets are matched again. Settlements already sent are then sent twice, which is harmless
  because settlement is idempotent.
- No step both writes to the database and publishes a message. The API publishes an outcome, matching
  only reads bets before publishing, and settlement only writes. So there is no dual write to keep
  consistent, and no outbox is needed.

**Failure handling**
- *Kafka consumer*: a record that is not valid JSON is not retried. The `ErrorHandlingDeserializer` hands
  it to the error handler, which logs and skips it, so it cannot block its partition. Other failures are
  retried four times with exponential backoff (0.5 s to 4 s); after that the record is logged and
  skipped. Publishing the outcome again replays it safely.
- *RocketMQ consumer*: messages arrive one at a time. A failed settlement is redelivered by RocketMQ up
  to 16 times with growing delays, then moved to the dead-letter queue `%DLQ%bet-settlement-consumer`.
  A message that cannot be read goes to the dead-letter queue at once, since retrying cannot help.

**Transport and startup**
- The settlement transport is selected with `app.settlement.transport`. `BetMatchingService` sends
  through the `BetSettlementPublisher` port and does not know which transport is behind it.
- If the RocketMQ name server is unreachable at startup, the service stops with a message saying how to
  fix it, rather than running half-working.

## Limitations and next steps

- **Skipped Kafka records.** Records that still fail after the retries are only logged. A dead-letter
  topic (`DeadLetterPublishingRecoverer`) would keep them for inspection and replay.
- **No memory of outcomes.** The service only settles the bets that are pending when an outcome
  arrives. A bet placed on an event after its outcome stays pending until the outcome is published
  again. Correcting a settled result (a changed winner) is out of scope.
- **Simplified betting model.** There is one market per event, there are no odds or payouts, and no
  wallet is credited.
- **Demo-grade storage and API.** The database is H2 in memory and is lost on restart. `GET /api/v1/bets`
  has no paging, and the endpoints have no authentication; publishing outcomes would be an internal,
  authorised operation in a real system.
- **Service not containerised.** The service runs on the host. Running it inside Compose as well would
  need a broker address that both the host and the containers can reach (the host's LAN IP, for
  example), because a RocketMQ broker gives all its clients the same address.

## Troubleshooting

- **`Could not start the RocketMQ consumer of topic 'bet-settlements' using name server localhost:9876`**
  at startup: RocketMQ is not running. Run `docker compose up -d`, or start with
  `--app.settlement.transport=in-memory`.
- **`No route info of this topic: bet-settlements`**, followed by `Giving up on record ...`: the
  service sent before the RocketMQ broker had registered with the name server. Wait for
  `Topic bet-settlements is ready` in `docker compose logs rocketmq-init`, then publish the outcome
  again.
- **Startup takes about a minute and logs `Timed out waiting for a node assignment`**: Kafka is not
  running. The service still starts, but publishing an outcome answers `503`. Start Kafka, then restart
  the service.
- **A port is already in use**: free the port, or change the published port in `docker-compose.yml`
  and the matching address (`spring.kafka.bootstrap-servers`, `app.rocketmq.name-server`).
- **RocketMQ client details**: the RocketMQ client writes its own log to
  `~/logs/rocketmqlogs/rocketmq_client.log`.
- **`[WARNING] 1 problem was encountered while building the effective model for org.javassist:javassist:jar:3.21.0-GA`**
  in the build output is harmless. It comes from an old POM among the RocketMQ client's dependencies.
