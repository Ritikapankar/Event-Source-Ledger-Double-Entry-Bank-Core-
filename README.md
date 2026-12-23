# Bank Core

Bank Core ek Spring Boot banking application hai jo event sourcing, CQRS, transactional outbox, Kafka aur double-entry ledger concepts ko practical banking problems solve karne ke liye use karti hai.

Project ka main goal sirf account balance update karna nahi, balki har financial operation ko traceable, recoverable aur duplicate-safe banana hai.

## Humne Kya Aur Kyun Banaya

Normal banking application mein balance directly update hota hai aur baad mein finding/debugging difficult ho sakti hai. Is project mein humne ye problems address ki:

- **Transactions ka complete history chahiye:** Har deposit aur withdrawal ko `AccountEvent` ke roop mein store kiya.
- **Balance ko verify karna hai:** Event history se balance replay karke stored balance ke saath reconciliation kiya ja sakta hai.
- **Reads aur writes ko separate/independent banana hai:** Write side account/ledger state ko update karti hai aur read side ke liye `AccountReadModel` rakha gaya hai.
- **Database aur Kafka ke beech lost updates se bachna hai:** Event ko business transaction ke saath transactional outbox table mein store karne ka implementation kiya.
- **Kafka ke duplicate events ko ignore karna hai:** `(accountId, eventVersion)` ko processed-events table mein unique rakha.
- **Transfer ko ek hi baar process karna hai:** Transfer API mein `Idempotency-Key` header use hota hai.
- **Money movement ko accounting records mein lana hai:** Debit aur credit ledger entries ke saath transfer aur general ledger transaction support hai.

## Is Project Mein Ab Tak Kya Implement Hua

### 1. Account Management

- Account creation
- Money deposit
- Money withdrawal
- Insufficient balance validation
- Active account validation
- Positive amount validation
- Unique account number generation

Write operations `AccountCommandService` aur query operations `AccountQueryService` mein split ki gayi hain.

### 2. Event Sourcing

Har money change ke liye event store mein `AccountEvent` save hota hai.

Supported event types:

- `ACCOUNT_CREATED`
- `MONEY_DEPOSITED`
- `MONEY_WITHDRAWN`

Har event ko account ke andar increasing `eventVersion` diya jata hai. `/replay-balance` API event history ko ascending version order mein replay karti hai aur balance dobara calculate karti hai.

### 3. Reconciliation

`reconciliation` API actual account balance aur event-history se calculated balance compare karti hai.

```text
actualBalance == replayBalance  -> reconciled: true
actualBalance != replayBalance  -> reconciled: false
```

Isse read/write model ya event application mein mismatch detect karne mein madad milti hai.

### 4. CQRS Read Model

Write side main `Account` entity use karti hai. Query side `AccountReadModel` se account details return karti hai.

`AccountProjectionService` account write ke baad read-model ko synchronize karta hai, jisse:

- GET APIs actual write entity ke bajay projection table se response deti hain
- write aur read concerns alag rehte hain

### 5. Transactional Outbox

Outbox pattern ka use isliye kiya gaya ki event database transaction ke saath atomic rahe.

Flow:

1. Account event `account_event` table mein save hota hai.
2. Us event ka JSON payload `outbox_event` table mein `PENDING` status ke saath save hota hai.
3. Scheduled publisher har 5 second mein maximum 100 pending events fetch karta hai.
4. Publisher event Kafka topic `account-events` mein bhejta hai.
5. Kafka publish successful hone ke baad outbox status `PUBLISHED` ho jata hai.
6. Publish failure par status `PENDING` rehta hai, `publishedAt` clear hota hai aur `retryCount` badhta hai.

Ye approach crash ke baad bhi pending event ko retry karne deti hai aur database commit ke baad Kafka publish na hone wala gap solve karti hai.

### 6. Kafka Integration

- Kafka broker: Apache Kafka 3.9.1
- Topic: `account-events`
- Producer key: account ID
- Producer value: event JSON
- Acks: `all`
- Producer idempotence enabled
- Consumer manual acknowledgement (`record` ack mode)
- Consumer duplicate/out-of-order events ke liye `EventProcessingService` use karta hai

`KafkaConsumerService` JSON ko `AccountEventPayload` mein deserialize karta hai aur processing service ko call karta hai.

### 7. Kafka Consumer Idempotency aur Ordering

`EventProcessingService` har event ke liye PostgreSQL `processed_events` table mein atomic insert karta hai.

- `(account_id, event_version)` unique hai
- duplicate event ke liye insert `0` rows return karta hai aur event skip ho jata hai
- read model ki projection only us case mein apply hoti hai jab event version latest se naya ho
- processed insert aur projection ek Spring transaction ke andar hain

Read model repository mein version-aware PostgreSQL upsert bhi present hai, jo stale event ko old data overwrite karne se rokta hai.

### 8. Double-Entry Ledger

Ledger entities:

- `LedgerAccount`
- `LedgerTransaction`
- `LedgerEntry`
- `LedgerAccountType`
- `LedgerEntryType`

Startup par do default ledger accounts create kiye jaate hain:

| Account Code | Type | Purpose |
|---|---|---|
| `CASH_ASSET` | ASSET | Bank ki cash/assets |
| `CUSTOMER_DEPOSITS` | LIABILITY | Customers ke deposits |

Har ledger transaction mein debit aur credit entry hoti hai. General transaction API debit aur credit account codes ke saath amount accept karti hai. Transfer ke liye ek customer deposit ledger debit aur doosra customer deposit ledger credit record hota hai.

### 9. Transfer Idempotency

Money transfer ke liye request ke saath header bhejna hota hai:

```text
Idempotency-Key: unique-transfer-id
```

Same key dobara aane par service transfer ko repeat nahi karti. Transfer flow:

1. Idempotency key validate hoti hai
2. Duplicate key check hoti hai
3. Sender aur receiver validate hote hain
4. Account balance validate/update hota hai
5. Double-entry ledger entry banegi
6. Sender aur receiver ke account events record hote hain
7. Dono read models synchronize hote hain
8. Idempotency record save hota hai

### 10. REST API aur Validation

`spring-boot-starter-validation` ke through DTO validation aur clear HTTP status responses provide kiye gaye hain.

## Architecture

```text
REST Controller
      |
      v
Command / Query / Ledger / Transfer Services
      |
      +--> Account and Ledger write tables
      |
      +--> Account Event Store
      |
      +--> Transactional Outbox
                |
                v
          Kafka Producer
                |
                v
          account-events topic
                |
                v
          Kafka Consumer
                |
                v
        Processed Event Check
                |
                v
          Account Read Model
```

## Project Structure

```text
bank-core/
|-- src/main/java/com/eventsourcing/bank_core/
|   |-- config/                 # Ledger account initialization
|   |-- controller/             # REST endpoints
|   |-- dto/                    # Requests, responses and event payloads
|   |-- entity/                 # JPA entities
|   |-- exception/              # Exception handling
|   |-- mapper/                 # Entity/read-model mapping
|   |-- repository/             # Spring Data repositories and native queries
|   |-- service/                # Commands, queries, events, Kafka, ledger and outbox
|   `-- BankCoreApplication.java
|-- src/main/resources/
|   `-- application.properties
|-- src/test/
`-- pom.xml

docker-compose.yml              # Kafka local setup
```

## Technology Stack

- Java 21
- Spring Boot 3.5.5
- Spring Web
- Spring Data JPA / Hibernate
- Spring Validation
- Spring Kafka
- Spring Actuator
- PostgreSQL
- Apache Kafka 3.9.1
- Maven Wrapper
- Lombok
- JUnit 5 and Mockito
- H2 for tests

## Local Setup

### Prerequisites

- Java 21
- PostgreSQL running on port `5432`
- Maven use karne ke bajay included `mvnw.cmd` use kar sakte hain
- Docker/Desktop for Kafka container

### 1. PostgreSQL Database

Default configuration ke according database banaye:

```sql
CREATE DATABASE bankdb;
```

Default credentials `application.properties` mein:

```text
username: postgres
password: root
database: bankdb
port: 5432
```

Password ya credentials alag hain to `bank-core/src/main/resources/application.properties` update karein.

### 2. Kafka Start Karein

Repository root se:

```powershell
docker compose up -d
```

Kafka expected address:

```text
localhost:9092
```

Container stop karne ke liye:

```powershell
docker compose down
```

### 3. Application Run Karein

```powershell
cd bank-core
.\mvnw.cmd spring-boot:run
```

Server default port `8080` par start hota hai.

Actuator aur health endpoint:

```text
http://localhost:8080/actuator
http://localhost:8080/actuator/health
```

## API Endpoints

Base URL: `http://localhost:8080`

### Account APIs

| Method | Endpoint | Purpose |
|---|---|---|
| `POST` | `/api/accounts` | Naya account create |
| `POST` | `/api/accounts/{id}/deposit` | Account mein deposit |
| `POST` | `/api/accounts/{id}/withdraw` | Account se withdrawal |
| `GET` | `/api/accounts` | Sare read-model accounts |
| `GET` | `/api/accounts/{id}` | Ek account |
| `GET` | `/api/accounts/{id}/replay-balance` | Event history se balance replay |
| `GET` | `/api/accounts/{id}/reconciliation` | Actual aur replay balance reconcile |

Example account creation:

```json
POST /api/accounts
Content-Type: application/json

{
  "accountHolderName": "Ritika",
  "accountType": "SAVINGS"
}
```

Deposit/withdraw request:

```json
{
  "amount": 1000.00
}
```

### Transfer API

```http
POST /api/transfers
Idempotency-Key: transfer-001
Content-Type: application/json
```

```json
{
  "senderAccountId": "sender-uuid",
  "receiverAccountId": "receiver-uuid",
  "amount": 250.00
}
```

### Ledger API

```http
POST /api/ledger/transactions
Content-Type: application/json
```

```json
{
  "description": "Cash deposit",
  "debitAccountCode": "CASH_ASSET",
  "creditAccountCode": "CUSTOMER_DEPOSITS",
  "debitAmount": 1000.00,
  "creditAmount": 1000.00
}
```

## Testing

Tests run karne ke liye:

```powershell
cd bank-core
.\mvnw.cmd test
```

Current tests:

- `BankCoreApplicationTests`
- `AccountServiceTest`

Existing unit test cases null balance aur invalid deposit amount jaise edge cases cover karte hain.

### Current Build Status

At present Maven compile source mein ek integration gap report karti hai:

```text
EventProcessingService calls accountProjectionService.applyEvent(event),
but AccountProjectionService currently does not expose applyEvent(...)
```

Iske wajah se clean build aur full test run abhi compile-stage par fail hota hai. Outbox/consumer projection implementation ko complete karne ke baad ye gap resolve karna hai.

## Main Concepts Used

| Concept | Code Mein Use | Problem |
|---|---|---|
| Event Sourcing | `AccountEvent`, `AccountEventService` | Account changes ki history aur replay |
| CQRS | Command/Query services, read model | Write aur read responsibilities separate |
| Transactional Outbox | `OutboxEvent`, `OutboxPublisher` | DB commit aur Kafka delivery consistency |
| Kafka | Producer/consumer services | Decoupled asynchronous event transport |
| Idempotency | Transfer key, processed events | Duplicate transfer/event repeat avoid |
| Optimistic/Native version control | Event versions, upsert queries | Out-of-order/stale event overwrite avoid |
| Double-entry ledger | Ledger transaction and entries | Financial movement ka accounting record |
| Spring Transactions | `@Transactional` service operations | Related database changes ek transaction mein |
| Validation | Bean Validation DTO annotations | Invalid API input ko early reject |
