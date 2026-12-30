# Beluga architecture

The map of this codebase for agents and contributors. Read it before adding a file or module, before changing how two
parts communicate, and before refactoring across package boundaries. Update it in the same change when the structure
changes.

**Conventions in this document**

- Paths are relative to `src/beluga-scraper/src/main/java/com/beluga/` unless stated otherwise. For example, `execution/`
  means `src/beluga-scraper/src/main/java/com/beluga/execution/`.
- Statements are verified against the code unless marked **(inferred)**.
- [Decisions & constraints](#5-decisions--constraints) lists deliberate choices; keep them. Behaviour described as a bug
  elsewhere in this file is a bug: fix it, never preserve it.
- Last verified against the code on 2026-11-14.

## Contents

1. [Overview](#1-overview)
2. [Folder layout](#2-folder-layout)
3. [Key modules](#3-key-modules)
4. [Data flow](#4-data-flow)
5. [Decisions & constraints](#5-decisions--constraints)
6. [Testing architecture](#6-testing-architecture)
7. [Change recipes](#7-change-recipes)

---

## 1. Overview

Beluga is a general-purpose web scraping engine: a Spring Boot 4.1 / Java 21 service.

- **Users** define *jobs* through a REST API, or in YAML under `beluga.jobs`. `JobRegistrar` saves the YAML jobs at
  startup and replaces any job with the same name. It does not start them; starting a job is always a manual action
  ([§4](#4-data-flow)).
- **A job** is a scraping configuration (an item selector plus extraction rules) and a set of URLs called *tasks*.
- **Starting a job** creates an *execution*. Every active task URL is fetched and parsed at a rate-limited pace (with
  jsoup for the `HTML` format, with Jackson for the `JSON` format), and the configured data points are extracted from
  each item on the page.
- **Results** (`data.json` and `source.html` or `source.json` per task) are written to the file system or
  S3-compatible storage.
- **Run state**: task statuses live in the database. A run claims its tasks from there in batches and ends when the
  execution has no ACTIVE task left. Only the run's configuration snapshot lives in memory, and execution runs in a
  **single instance**.
- **Configuration and history** (definitions, executions, result file index, activity log) live in SQLite or PostgreSQL.

### Main pieces

```
 REST API (api/*)  ──►  services (service/*, api/*/service)  ──►  JPA entities + repositories (model/, persistence/)
        │                                                              ▲
        │ start / stop / pause / resume                                │ status updates (event handlers)
        ▼                                                              │
 JobService ──► runtime Job/Task snapshot ──► JobExecutorService ──► Worker ──► ScrapingService ──► HttpService (jsoup)
                                          (claim from DB + rate limit) │
                                                                       │ Spring application events
                                                                       ▼
                                   ResultStorageService ──► ResultDataStoreProvider (FILE_SYSTEM | S3)
                                   ActivityLoggingService ──► activity_log table
```

All components after the hand-off to `JobExecutorService` communicate through **Spring application events**, not direct
calls ([§4.3](#43-execution-event-driven)).

### Tech stack

| Concern | Choice |
| --- | --- |
| Framework | Spring Boot 4.1.1 (web MVC, data JPA, validation, Flyway, Actuator for the health endpoint only), Java 21 |
| HTML fetching/parsing | jsoup (fetching on its `HttpURLConnection` transport) |
| Mapping | MapStruct (componentModel `spring`) |
| JSON | Jackson 3 (`tools.jackson`), built with `JsonMapper.builder().findAndAddModules()` |
| Persistence | Hibernate, with `hibernate-community-dialects` for SQLite; Flyway migrations |
| Object storage | AWS SDK v2 `s3` |
| Rate limiting | Guava `RateLimiter` |
| Logging | Log4j2 via `spring-boot-starter-log4j2`; MDC-based context through the in-house `logging` module |
| Tests | JUnit 5, Mockito, Instancio, AssertJ, Testcontainers (PostgreSQL), OkHttp `mockwebserver3` |
| Lint | Checkstyle (`src/checkstyle.xml`) and PMD (`src/pmd-ruleset.xml`), bound to `verify` |

---

## 2. Folder layout

### Repository root

| Path | Contents |
| --- | --- |
| `src/` | **Maven root** (parent `pom.xml`, `mvnw`, `checkstyle.xml`, `pmd-ruleset.xml`). Run Maven from here. |
| `src/beluga-scraper/` | The application module. |
| `src/logging/` | Small library: `ContextLogger` over Log4j2 plus MDC, auto-configured through `META-INF/spring/...AutoConfiguration.imports`. |
| `docs/` | User docs (`configuration/*.md`, `operations/` (health checks), `system_guarantees/`) and OpenAPI specs (`api_specs/*.yaml`). Update them when documented behaviour changes. |
| `compose/docker-compose.yml` | Local MinIO (9000/9001) and PostgreSQL (5432). |
| `testing/test-server/` | Python HTTP server (standard library only) to run jobs against in manual and load tests: answers any path with a fixed HTML page or a random file from `--directory`; `--latency`, `--rate-limit`, `--error-rate`, `?delay=`, `?status=` and `?redirect=` simulate real sites, and it also answers proxied requests (`--proxy-auth`). `GET /__stats` lists the URLs requested more than once, to check from outside that no URL is scraped twice. `generate_files.py` generates random product pages into the git-ignored `files/`. Has its own `Dockerfile` and a `docker-compose.example.yml` (the local `docker-compose.yml` copy is git-ignored). Not used by the automated tests. |
| `testing/beluga/` | `docker-compose.example.yml` that builds Beluga from the repository and runs it next to the test server (included from `../test-server`), with an `application.example.yml` with a job over `urls.txt` (500 test server URLs). Only the `.example.yml` files are committed: people copy them to `docker-compose.yml` and `application.yml` and change those for their own testing, and the folder's `.gitignore` ignores everything else. |
| `testing/postgresql/` | `docker-compose.example.yml` for a PostgreSQL 17 database (5432) to run Beluga against. Its data is on a `tmpfs`, so every start, also `docker compose restart`, begins with an empty database. |
| `testing/silo/` | `docker-compose.example.yml` for Silo, an S3 compatible store (9000, console 9001), to test the S3 result storage. Its data is on a `tmpfs` and a one-shot `create-bucket` service creates the `beluga-results` bucket on every start. |
| `Dockerfile` | Multi-stage build. The runtime image creates `/app/db` and `/app/data`, runs as user `beluga` with `SPRING_PROFILES_ACTIVE=docker`, exposes 8080, and has a `HEALTHCHECK` that curls `/actuator/health`. |
| `.github/workflows/test.yml` | CI: creates `/app/db`, then runs `mvn verify` (all tests plus lint) from `src/`. |
| `.claude/` | Agent instructions (`CLAUDE.md`, `rules/`, this file). |

### `src/beluga-scraper/src/main/resources`

| Path | Contents |
| --- | --- |
| `application.yml` | Base config. Activates the `local` profile and **sets the defaults** `beluga.persistence.type: SQLITE` and `beluga.result-storage.type: FILE_SYSTEM`. The bean conditions depend on these values; see [§5](#5-decisions--constraints). Also restricts Actuator to the `health` endpoint (`management.*`). |
| `application-local.yml` | Gitignored, machine-specific. |
| `application-docker.yml` | Imports `optional:file:${BELUGA_CONFIGURATION_FILE:beluga.yaml}`. |
| `db/sqlite/`, `db/postgresql/` | Flyway migrations, one script per backend: `V1.0.0__beluga_base_line.sql`. |
| `log4j2.xml` | Log pattern; prints the full MDC with `%X`. |

### Java packages (`com.beluga`)

| Package | Responsibility |
| --- | --- |
| `BelugaScraper` | Main class. Excludes `DataSourceAutoConfiguration` and `HibernateJpaAutoConfiguration`, and has `@ConfigurationPropertiesScan`. Flyway auto-configuration is **not** excluded. |
| `api/job` | Job definition CRUD (no delete): controller, read/write/base DTOs, unique-name validation. |
| `api/task` | Task URL management (list, get, PUT replace, PATCH add/remove). |
| `api/execution` | Start, stop, pause and resume, plus execution history. `ExecutionApiService` hands off to the executor. |
| `api/results` | Result retrieval, paged results, file listing and download. |
| `api/exception` | `GlobalExceptionHandler`, `ErrorResponseDtoFactory`, `ErrorResponseDto`. |
| `service/job` | `JobDefinitionService` (repository facade, task add/deactivate and execution status changes), `JobService` (creates executions and their task rows, and builds runtime snapshots), `JobExecutionService`, `JobRegistrar` (saves YAML jobs at startup). |
| `service/task` | `TaskDefinitionService`, `TaskExecutionService`, and `TaskExecutionEventHandler`, which persists task status and `ResultFile` rows from events. |
| `service/results` | `ResultFileService`. |
| `model/job_definition/**` | Definition entities: `JobDefinition`, `ScrapingDefinition`, `ExecutionDefinition`, the `ExtractionDefinition` hierarchy, `ExtractionType`. |
| `model/` (other) | `JobExecution`, `ResultFile`, `JobStatus`, `CompressionType`; `model/event/storable` (payloads). |
| `execution/model/job`, `execution/model/task` | **Runtime** snapshots `Job`, `Task`, `ScrapingConfiguration` and the runtime `ExtractionConfiguration` hierarchy. **Note:** the JPA entities `TaskDefinition` and `TaskExecution` and the enum `TaskStatus` also live in `execution/model/task`. |
| `execution/service/job` | `JobExecutorService` (claiming, dispatch and completion), `JobEventHandler` (job status), `JobScheduler` (restart recovery). |
| `execution/service/worker` | `Worker` (one task per async call); `rate_limiting/JitterRateLimiter`. |
| `execution/event/**` | Job, task and task-result events ([§4.4](#44-event-catalogue)). |
| `scraping` | `ScrapingService` (extraction), `config/JsonPathConfig` (the Jayway `Configuration` bean), `model/ScrapingResult`, and `validation` with `@ValidJsonPath`, which the API DTOs and the properties share. |
| `http` | `service/HttpService`: HTTP fetch with jsoup plus `RequestActivity` events. `model/HttpResult`: the response (status, final URI, content type, body). |
| `result_storage` | `ResultStorageService`, `ResultDataStoreProvider` (abstract), `NamespaceFactory`, `json/` (JSON plus dotted-key nesting), `file_system/`, `s3/`, `config/conditionals` (`@IsFileSystemResultStorage`, `@IsS3ResultStorage`). |
| `activity_logging` | Activity events and the `activity_log` table. The subpackage is spelled **`activitiy`**; don't "fix" it piecemeal. |
| `persistence` | `PersistenceConfig` (`@EnableJpaRepositories`), `sqlite/` and `postgresql/` backend configs, `config/conditionals` (`@IsSqlite`, `@IsPostgreSql`), `repository/`. |
| `properties` | `@ConfigurationProperties("beluga")` tree ([§3.6](#36-configuration-properties)). |
| `mapper` | MapStruct mappers: definitions ↔ DTOs/properties, and definitions → runtime snapshots. |
| `config` | `AsyncConfig` (`@EnableAsync`, `taskExecutor` bean). |
| `async` | `CustomAsyncTaskExecutor` (clears the MDC per task). |
| `util` | `TimingService` (UUID-keyed stopwatches). |

---

## 3. Key modules

### 3.1 Four parallel model layers

The same concepts exist in four separate type hierarchies, connected by MapStruct mappers:

| Layer | Package | Examples | Lifetime |
| --- | --- | --- | --- |
| API DTOs | `api/*/dto` | `WriteJobDefinitionDto`, `ReadJobDefinitionDto`, `Write*/Read*ExtractionConfigurationDto` | Per request |
| YAML properties | `properties/` | `JobProperties`, `ExtractionConfigurationProperties` | Startup |
| JPA entities | `model/`, `execution/model/task` | `JobDefinition`, `JobExecution`, `TaskDefinition`, `TaskExecution`, `*ExtractionDefinition` | Persisted |
| Runtime snapshot | `execution/model` | `Job`, `Task`, `*ExtractionConfiguration` | `Job`: one execution run; `Task`: one claimed task. In memory |

**Extraction types** (`ATTRIBUTE`, `DESCRIPTION_LIST`, `HTML`, `IMAGE`, `JSON`, `TEXT`) are mirrored in every layer, and each layer
dispatches on type differently:

| Layer | Type representation | Dispatch |
| --- | --- | --- |
| Write DTO | `"type"` JSON property, `@JsonTypeInfo(NAME)` + `@JsonSubTypes` on `WriteExtractionConfigurationDto` | Jackson |
| Properties | One nested block per type (`text:`, `attribute:`, …) on `ExtractionConfigurationProperties`; **no `type` key** | Sealed interface `ExtractionTypeProperties` + exhaustive pattern `switch` in `ExtractionDefinitionMapperService` |
| Entity | `@Inheritance(JOINED)`, `@DiscriminatorColumn("type")`, read-only `type` field | Hibernate |
| DTO ↔ entity | — | MapStruct `@SubclassMapping`, `subclassExhaustiveStrategy = RUNTIME_EXCEPTION` (`ExtractionDefinitionMapper`) |
| Entity → runtime | — | MapStruct `@SubclassMapping` (`mapper/task/configuration/extraction_configuration/ExtractionConfigurationMapper`) |
| Runtime | Plain abstract `ExtractionConfiguration` (not sealed) | Pattern `switch` with `default -> IllegalArgumentException` in `ScrapingService` for HTML; an `instanceof JsonExtractionConfiguration` check for JSON |

Fields per type:

| Type | Fields |
| --- | --- |
| ATTRIBUTE | `selector`, `field`, `attribute` |
| DESCRIPTION_LIST | `selector`, `dataPoints[]` of `{dtValue, field}` (non-empty). **No top-level `field`.** |
| HTML | `selector`, `field` |
| TEXT | `selector`, `field` |
| IMAGE | none. A no-op at runtime ([§3.4](#34-scraping)). |
| JSON | `path` (JSONPath), `field`. Only in jobs with the `JSON` format. |

**Scraping format.** `ScrapingFormat` (`HTML` default, `JSON`) is on every layer of the scraping configuration. It
decides what `itemSelector` means (CSS selector or JSONPath) and which data points are allowed: `JSON` data points if,
and only if, the format is `JSON`. Both rules are checked by `@ValidScrapingFormat` (write DTO) and
`@HasValidScrapingFormat` (properties).

### 3.2 Domain / persistence model

**Definitions vs executions.** These are separate concepts and must stay separate.

- **Definitions** are mutable configuration: `JobDefinition`, `TaskDefinition`, `ScrapingDefinition`,
  `ExecutionDefinition`, `ExtractionDefinition`.
- **Executions** record one run each: `JobExecution`, `TaskExecution`, `ResultFile`. They point back at the definitions.

```
JobDefinition ─1:1 (cascade ALL)─ ScrapingDefinition ─1:N (cascade ALL, orphanRemoval)─ ExtractionDefinition (JOINED)
      │        └1:1 (cascade ALL)─ ExecutionDefinition {tasksPerSecond: double}        └─ DescriptionList ─1:N─ DataPointDefinition
      ├─1:N (cascade ALL)─ TaskDefinition {url: java.net.URL, active}
      └─1:N (cascade ALL, @OrderBy executedAt DESC)─ JobExecution {executedAt, status: JobStatus}
                                                          └─1:N─ TaskExecution {executedAt, status: TaskStatus} ──N:1──► TaskDefinition
                                                                       └─1:N─ ResultFile {namespace, key, sizeInBytes, compressionType}
ActivityLog {timestamp, type, context: JSON}   (standalone)
```

Extraction definitions and description list data points are loaded with `@OrderBy("id")`, so the API returns them in the
order they were created. Without it, PostgreSQL returns them in any order.

**Key behaviours**

- **Latest execution:** "most recent execution" is `JobDefinition.executions.getFirst()`. `addExecution` uses `addFirst`
  to keep it consistent with `@OrderBy executedAt DESC`.
- **`JobExecution.setTasks` appends**; it does not replace.
- **Soft delete:** removing a task sets `TaskDefinition.active=false`. Rows are never deleted, because `TaskExecution`
  references them.
- **Deduplication** applies only among *active* tasks, and it is enforced **only in application code** (exact
  `toExternalForm()` strings plus active-URL filters). No DB constraint backs it, so concurrent PUT/PATCH requests can insert duplicates.
  See `docs/system_guarantees/task_deduplication.md`.
- **`ResultFile`** stores `namespace` and `key` separately. Its resource identifier is `namespace + "/" + key`. Retrieval
  uses the stored values, so it doesn't depend on the current configuration.
- **Extraction ids on update:** `PUT /jobs/{id}` **replaces** the extraction list (`ScrapingDefinitionMapper.update`
  uses `TARGET_IMMUTABLE` plus orphanRemoval), so extraction ids change on every update.

**Statuses**

- `JobStatus`: `PLANNED, PAUSING, PAUSED, STOPPED, ACTIVE, COMPLETED`. PAUSING means paused, but tasks that were
  already running are still finishing.
- `TaskStatus`: `PLANNED, ACTIVE, COMPLETED, FAILED, STOPPED, PAUSED`.
- **Job status changes go through `JobExecution.transitionTo`,** which allows only PLANNED → ACTIVE / PAUSING / STOPPED,
  ACTIVE → PAUSING / STOPPED / COMPLETED, PAUSING → PAUSED / STOPPED / COMPLETED and PAUSED → ACTIVE / STOPPED. Anything else throws
  `InvalidJobStatusTransitionException` (409 in the API). STOPPED and COMPLETED are final. Task statuses have no
  guards.
- **PLANNED, ACTIVE, PAUSING and PAUSED count as running** (`JobExecution.isRunning`). A job can have at most one running
  execution, and only its latest execution can be running.

| Transition | Where |
| --- | --- |
| Job → PLANNED (created), with its tasks PLANNED | `JobService.createJobByJobDefinitionId` (one `INSERT … SELECT` for the tasks) |
| Job PLANNED → ACTIVE | `JobEventHandler#onJobStartedEvent` → `JobDefinitionService.activateJobExecution`. Skipped unless the execution is PLANNED (it is already ACTIVE after a resume or recovery, or was paused or stopped before the run). |
| Job ACTIVE → COMPLETED | `JobEventHandler#onJobRunEndedEvent` → `JobDefinitionService.finishJobExecutionRun`, once the run has no PLANNED tasks left and none running. A PAUSING execution without PAUSED tasks (paused just as its last tasks finished) is completed too, because all its tasks are done; STOPPED and other statuses are skipped and logged. This happens **even if every task failed**. |
| Job → PAUSING / STOPPED | `ExecutionApiService.pause/stop` |
| Job PAUSING → PAUSED | `JobEventHandler#onJobRunEndedEvent` → `JobDefinitionService.finishJobExecutionRun`, when the execution is PAUSING and has PAUSED tasks. Decided under the job definition lock, so a pause that was still committing when the run ended is seen. At startup, `JobScheduler` moves PAUSING executions to PAUSED. |
| Job PAUSED → ACTIVE | `ExecutionApiService.resume` (only from PAUSED, even though PLANNED → ACTIVE is a valid transition) |
| Task PLANNED → ACTIVE (claimed) | `JobExecutorService` → `TaskExecutionService.claimNextPlannedTasks` |
| Task → ACTIVE (+ `executedAt`) / COMPLETED / FAILED | `TaskExecutionEventHandler` |
| Task PLANNED → PAUSED | `ExecutionApiService.pause` (one update query) |
| Task PLANNED / PAUSED → STOPPED | `ExecutionApiService.stop` (one update query) |
| Task PAUSED → PLANNED | `ExecutionApiService.resume` (one update query) |
| Task ACTIVE → PLANNED (tasks cut off by a restart while their execution was PLANNED or ACTIVE) | `JobScheduler.startOutstandingJobs` |
| Task ACTIVE → PAUSED (tasks cut off by a restart while their execution was PAUSING) | `JobScheduler.startOutstandingJobs` |

**Transactions**

- Only Spring's `@Transactional` is used, never `jakarta.transaction.Transactional`.
- `JobController` and `TaskController` put `@Transactional` on handler methods. `ExecutionController` and
  `ResultsController` rely on transactional services.
- Many read helpers use `propagation = MANDATORY`, so they **must** be called inside a transaction. This includes
  `JobDefinitionService.getById/findById`, most of `TaskExecutionService` (not `claimNextPlannedTasks` and `hasTasksWithStatus`, which run in their own transaction), `ResultFileService.*`, `JobService.createJob`
  and `TaskResultDtoMapper.map`.
- Exactly one `transactionManager` bean exists, from whichever backend config is active.

### 3.3 Persistence backends

- **Selection:** `beluga.persistence.type` is read **raw from the `Environment`** by `IsSqliteCondition` and
  `IsPostgreSqlCondition`, with a case-insensitive comparison against `SQLITE` or `POSTGRESQL`.
- **Shared beans:** each config class defines the same bean names: `dataSource` (Hikari), `jpaVendorAdapter`,
  `entityManagerFactory`, `transactionManager`, `flywayCustomizer`.
- **Shared Hibernate settings:** both use `CamelCaseToUnderscoresNamingStrategy` with DDL generation off.

| | SQLite (`persistence/sqlite/config/SqlitePersistenceConfig`) | PostgreSQL (`persistence/postgresql/config/PostgreSqlPersistenceConfig`) |
| --- | --- | --- |
| JDBC URL | **Hardcoded** `jdbc:sqlite:/app/db/sqlite.db?foreign_keys=on` | `beluga.persistence.postgresql.url/username/password` |
| Pool | `maximumPoolSize(1)`, so all DB work is serialized | Hikari defaults |
| Dialect | `org.hibernate.community.dialect.SQLiteDialect` | `PostgreSQLDialect` |
| Flyway | `classpath:db/sqlite`, no schemas | `classpath:db/postgresql`, `createSchemas(true)`, schema `beluga` |
| Extra | `InstantConverter` (`@Converter(autoApply=true)`) stores `Instant` as ISO-8601 text; also registered as a bean | Hibernate sets no `default_schema`, so the JDBC URL needs `currentSchema=beluga` **(inferred)** |

**Entity scan packages** are hardcoded **separately in both configs**:

- **Both:** `com.beluga.model`, `com.beluga.execution.model`, `com.beluga.activity_logging.model`,
  `com.beluga.persistence.repository`.
- **SQLite only:** `com.beluga.persistence.sqlite.converter` (deliberate; see [§5](#5-decisions--constraints)).

**Repositories** (`persistence/repository`)

- `JobDefinitionRepository`: `existsByName`, `deleteByName`.
- `JobExecutionRepository`: `findByStatusIn`.
- `TaskExecutionRepository`: `findByJobExecutionAndStatusIn`.
- `ResultFileRepository`: `findByTaskExecutionAndKey`, `findByTaskExecution_JobExecutionAndKey(Pageable)`.
- `TaskDefinitionRepository`: four **native** queries over `task_definition`, covering active-URL lookup and
  deactivation.

**Migrations:** a baseline `V1.0.0__beluga_base_line.sql` per backend, plus `V1.0.1` (SQLite only, foreign key fix) and
`V1.0.2` (both backends, `scraping_definition.store_source`, default `true`). `V1.1.2` (both backends) adds
`scraping_definition.format` (default `'HTML'`) and the `json_extraction_definition` table.

- **Tables:** `execution_definition`, `scraping_definition`, `job_definition` (name UNIQUE), `job_execution`,
  `task_definition`, `task_execution`, `result_file`, `activity_log`, `extraction_definition`, plus one table per
  subtype and `description_list_extraction_data_point_definition`.
- **Indexes in both:** `task_execution(job_execution_id)`, `result_file(task_execution_id)`, `result_file(key)`.
- **Differences between the backends:**

  | | SQLite | PostgreSQL |
  | --- | --- | --- |
  | Ids | `INTEGER PRIMARY KEY` | `bigint generated always as identity` |
  | Timestamps | `text` | `timestamp` |
  | Booleans | `integer` | `bool` |
  | `result_file.key` | nullable | `not null` |
  | Constraint names | unnamed | named |

### 3.4 Scraping

- **`HttpService.get(url)`** sends a GET with `Jsoup.connect(url).execute()` and returns `Optional<HttpResult>`
  (status code, final URI after redirects, `Content-Type`, charset, body bytes). jsoup's `Connection` does not leave
  `HttpService`; callers only see `HttpResult`.
  - **Settings** come from `beluga.http.*` (`HttpProperties`, part of `BelugaScraperProperties`): `timeout`
    (default 30 s) and `max-body-size` (default 10 MB). The `User-Agent: Beluga/1.0` is a constant; jsoup's default
    pretends to be Chrome.
  - **`HttpService` sets `jsoup.useHttpClient=false`** in a static block. On jsoup's default JDK `HttpClient` transport
    the timeout only covers the headers, so a stalled body blocks forever (verified). On `HttpURLConnection` the
    timeout covers connecting and reading the complete response. Do not remove this.
  - It follows redirects and sends `Accept-Encoding: gzip`; the body is decompressed.
  - `ignoreContentType` is on, so every content type is returned (images included) and callers decide whether they can
    use it. `ignoreHttpErrors` is **off**: jsoup throws for 4xx/5xx, so those return `Optional.empty`.
  - Bodies over `max-body-size` (decompressed) are rejected. jsoup's `maxBodySize` **truncates silently**, so it is set
    one byte above the maximum and a body longer than the maximum is rejected.
  - `charset` is jsoup's `response.charset()`: the charset from `Content-Type`, or `null` when it is missing, empty,
    invalid or not supported.
  - `Optional.empty` means the server could not be reached or did not respond in time, it returned an error status,
    the URL uses an unsupported scheme, or the body was too large. Every case is logged.
  - Every call publishes one `RequestActivity`, a trail of where the engine sent requests, after the body has been
    read. `success` is `true` for a successful response and `false` for an error status or a failed request.
- **`ScrapingService.scrape(url, scrapingConfiguration)`:**
  - An empty result or an unsupported content type throws `IllegalStateException`, which makes the task FAILED.
    Error status codes arrive as an empty result. Supported content types match what jsoup accepts when it fetches itself: `text/*`,
    `application/xml`, `(application|text)/*+xml`, or no `Content-Type` at all.
  - The body is parsed with `Jsoup.parse(bytes, httpResult.getCharset(), finalUri)`. When the charset is `null`,
    jsoup detects it from the BOM or `<meta>`. The final URI is the base URI, which jsoup uses to resolve `abs:`
    attributes against the page that was actually returned.
  - Items are `document.body().select(itemSelector)`; only the body is searched.
  - Each item becomes one `Map<String,Object>`. Each extraction's map is `putAll`-ed into it, so **later fields with
    the same name overwrite earlier ones**. The API rejects duplicate, malformed and conflicting field names
    (`@HasValidFieldNames` on `WriteScrapingConfigurationDto`), so this only affects jobs saved before that check.
    `JsonNestingService` throws `IllegalArgumentException` when one key is the prefix of another.
  - Output is `ScrapingResult(document.toString(), List<Map>)`. The raw page is jsoup's **re-serialized** document, not
    the original bytes.
- **Per type:**

  | Type | Behaviour |
  | --- | --- |
  | TEXT | `element.select(selector).text()`: combined text of **all** matches. |
  | HTML | `element.select(selector).html()`: inner HTML of all matches, joined. |
  | ATTRIBUTE | `element.select(selector).attr(attribute)`: the first match that has the attribute, or `""`. |
  | DESCRIPTION_LIST | See the steps below. |
  | IMAGE | **No-op**; returns `Map.of()`. Planned for v1.2 (#234) and left out of the user documentation until then. Nothing produces an `ImagePayload` today. |

  DESCRIPTION_LIST works like this:
  1. If the selector matches more than one element, it throws and the task FAILS.
  2. If it matches nothing, it returns `null` and the fields are absent.
  3. Otherwise it walks the matched element's **direct children**. A `dt` whose `text()` equals `dtValue` exactly
     (case-sensitive) marks a match.
  4. The text of the **next `dd`** after the match is returned.
  5. A configured data point with no match is stored as JSON `null`.

  `dt`/`dd` pairs wrapped in a `<div>` are not found.

- **JSON format** (`scrapeJson`):
  - Accepted content types are `application/json`, `application/*+json`, or no `Content-Type`. Anything else, an empty
    body or invalid JSON (trailing content included) throws `IllegalStateException`, so the task FAILS.
  - The body is parsed and values are converted through the Jayway `Configuration` bean from `JsonPathConfig`. Its mapper
    is a copy of the Spring `ObjectMapper` bean with `USE_BIG_DECIMAL_FOR_FLOATS`, so decimals keep their exact value.
    The shared bean deliberately doesn't enable that flag.
  - Paths are compiled and read by Jayway JsonPath with its Jackson 3 provider. `json-path.version` in the parent POM
    overrides the version of Spring Boot, because Jackson 3 is only supported since 3.0.0. `JsonPathValidator` requires
    the leading `$`, which the library would otherwise add itself.
  - Every match of `itemSelector` is one item. Elements selected by a trailing `[*]` are used as they are. Without it,
    missing or `null` gives no items, and matches that aren't objects are skipped with a warning. It throws when none of
    the matches are objects, which usually means a forgotten `[*]`.
  - Each JSON data point stores its value converted to plain Java values (`Map`, `List`, `String`, number, `Boolean`). A
    path that isn't definite (a wildcard, for example) always gives a `List`; otherwise a missing value is stored as `null`.
  - The raw page is the received body decoded with the response charset (UTF-8 when there is none), not re-serialized.

- **Output per task:** `Worker` publishes a `TaskResultEvent` with key `data.json` (`JsonPayload` of the item list),
  and one with key `source.html` (`HTML`) or `source.json` (`JSON`) holding the `StringPayload` of the page, only when
  the scraping configuration's `storeSource` is `true` (the default).

### 3.5 Result storage

- **`ResultStorageService#onTaskResultEvent`** (`@EventListener @Async`) works as follows:
  1. It builds the namespace with `NamespaceFactory`.
  2. It converts the payload by type:
     - `JsonPayload`: `JsonService.toJson`.
     - `StringPayload`: raw bytes.
     - `ImagePayload`: the stream.
     - Anything else throws `IllegalStateException`.
  3. It saves through the single active `ResultDataStoreProvider`, then publishes `TaskResultStoredEvent`.
- **Providers** are selected with `@IsFileSystemResultStorage` and `@IsS3ResultStorage`, the same way persistence
  backends are. Their conditions read `beluga.result-storage.type` raw from the `Environment` and compare it
  case-insensitively against the `DataStoreType` name. They don't match when the property is missing:
  - `FILE_SYSTEM`: `FileSystemResultDataStoreProvider` writes to `Path.of(identifier)` after `mkdirs`.
  - `S3`: `S3Config` (bean `results-s3client`: static credentials, endpoint override, `forcePathStyle(true)`),
    `S3Service` and `S3ResultDataStoreProvider`.
- **Namespace layout:** `{prefix}/{jobDefinitionId}/{jobExecutionId}/{taskExecutionId}`. Each file is
  `{namespace}/{key}`, for example `/app/data/3/17/942/data.json`.
  - The file-system prefix is **hardcoded** to `/app/data`. There is no `file-system.path` property; it is silently
    ignored if set.
  - The S3 prefix is `beluga.result-storage.s3.prefix` (default `""`, so keys start with `/`).
- **JSON nesting** (`JsonNestingService`): for a `Collection` payload, the dotted keys of each `Map` element are
  expanded into nested objects, so `{"a.b.c":1}` becomes `{"a":{"b":{"c":1}}}`. Non-collection payloads are serialized
  as-is.
- **Retrieval:** `ResultStorageService.retrieve(identifier)` delegates to the provider. `TaskResultDtoMapper` parses
  `data.json` back into a `List`.

### 3.6 Configuration properties

`BelugaScraperProperties` (`@ConfigurationProperties("beluga")`, `@Validated`):

```
beluga
├── http                   HttpProperties  timeout (Duration, default 30s), max-body-size (DataSize, default 10MB),
│                          both @NotNull
├── persistence            PersistenceProperties  @HasCorrectPersistenceStore @HasOnlyOnePersistenceStore
│   ├── type               SQLITE | POSTGRESQL
│   └── postgresql         url, username, password (@NotBlank)
├── result-storage         ResultStorageProperties  @HasCorrectResultStorage
│   ├── type               FILE_SYSTEM | S3
│   └── s3                 host, access-key, secret-key, bucket, region (@NotNull), prefix
└── jobs[]                 JobProperties          (saved at startup by `JobRegistrar`, not started)
    ├── name               @NotBlank
    ├── url                urls[] | url-file      (urls wins when non-empty)
    ├── execution          tasks-per-second (double, @Positive, default 1)
    └── scraping           format (HTML | JSON, default HTML), item-selector (@NotBlank, @HasValidScrapingFormat),
                           store-source (default true), data-points[] → ExtractionConfigurationProperties
                           exactly one of: text | html | attribute | image | description-list | json
                           (@HasExactlyOneExtractionConfiguration; per-type @NotBlank/@NotEmpty)
```

- **Defaults:** Java field defaults (`type = SQLITE`, `type = FILE_SYSTEM`) don't drive the backend conditions. The
  `application.yml` defaults do.
- **Unknown keys:** binding uses Spring's default `ignoreUnknownFields=true`, so misspelled keys inside a bound object
  are silently ignored.

### 3.7 Logging module (`src/logging`)

- **`LoggingConfig`** provides a **prototype** `ContextLogger` bean per injection point, named after the injecting class.
- **Usage:** inject `ContextLogger` and scope the context with
  `try (CloseableContext ignored = logger.with(...)) { ... }`. Use the keys in `ContextKeys`.
- **`with` variants:** `with(String... keyValuePairs)` (pairs only; an odd trailing key is dropped), `with(ContextLoggable)`
  (implemented by `Task` and `TaskEvent`), `withKey(k, v)` and `withKeys(Map)`.
- **Log methods:** only `info`, `error` and `trace` exist.
- **Async threads:** `CustomAsyncTaskExecutor` clears the MDC **before every async task**. Context is never propagated
  across `@Async` boundaries, so re-establish it at the start of every async method.
- **Exceptions:** `ScrapingService` uses a plain Log4j `Logger`.

Example (`Worker`):

```java
try (final CloseableContext ignored = logger.with(JOB_EXECUTION_ID, task.getJob().getId().toString())) {
    executeTask(task);   // inside: try (CloseableContext ignored = logger.with(task)) { ... }
}
```

### 3.8 Activity logging

- **`ActivityEvent(Activity)`** is handled by `ActivityLoggingService#onActivityEvent` (`@Async @Transactional`), which
  saves one `ActivityLog` row immediately. The class javadoc mentions buffering; that is stale.
- **Activities** (`ActivityType`):

  | Activity | Fields | Published by |
  | --- | --- | --- |
  | `RequestActivity` | url, duration, success | `HttpService` |
  | `TaskStartedActivity` | url | `Worker` |
  | `TaskCompletedActivity` | url, duration | `Worker` |
  | `TaskFailedActivity` | — | **never published** |

- **Storage:** `ActivityLogMapper` converts the activity to a `Map` with Jackson, removes `timestamp` and `type`, and
  stores the rest in the JSON `context` column.

---

## 4. Data flow

### 4.1 REST API

| Method | Path | Handler | Notes |
| --- | --- | --- | --- |
| POST | `/jobs` | `JobController#create` | Returns **200**, not 201. 400 on validation failure or duplicate name. |
| GET | `/jobs/{id}` | `JobController#get` | 404 if missing. The response has **no `name`**. |
| PUT | `/jobs/{id}` | `JobController#update` | Replaces config; extraction ids change. |
| GET | `/jobs/{jobDefinitionId}/tasks` | `TaskController#getTasks` | Active tasks only. |
| GET | `/jobs/{jobDefinitionId}/tasks/{taskId}` | `TaskController#getTask` | `taskId` = **TaskDefinition** id. Also returns inactive tasks. |
| PUT | `/jobs/{jobDefinitionId}/tasks` | `TaskController#updateTasks(UpdateTaskDto)` | `{urls:[...]}` replaces the active set. |
| PATCH | `/jobs/{jobDefinitionId}/tasks` | `TaskController#updateTasks(PatchTaskDto)` | `{add:[...], remove:[...]}` |
| POST | `/jobs/{jobDefinitionId}/executions` | `ExecutionController#start` | **201** with `Location` and the new execution. 409 if the job already has a running execution, 404 if the job is missing. |
| POST | `/jobs/{jobDefinitionId}/executions/{executionId}/pause` \| `resume` \| `stop` | `ExecutionController` | 204. 409 if the transition isn't allowed, 404 if the job or execution is missing or the execution belongs to another job. |
| GET | `/jobs/{jobDefinitionId}/executions` \| `/latest` \| `/{executionId}` | `ExecutionController` | List is newest first. Every execution includes `taskCounts`, the number of its tasks per status (`ReadTaskCountsDtoMapper`, one count query per status). |
| GET | `/jobs/{jobDefinitionId}/executions/{executionId}/tasks` | `ExecutionController#getTaskExecutions` | `Page<ReadTaskExecutionDto>`, `?page&size` (required), ordered by id. 404 if the job or execution is missing or the execution belongs to another job. |
| GET | `/jobs/{jobId}/executions/{executionId}/results?page&size` | `ResultsController` | `Page<TaskResultDto>`, unsorted. |
| GET | `.../executions/{executionId}/tasks/{taskId}/results` | `ResultsController` | `taskId` = **TaskExecution** id. |
| GET | `.../tasks/{taskId}/results/files` | `ResultsController` | File metadata. |
| GET | `.../tasks/{taskId}/results/files/download?fileName=` | `ResultsController` | Raw bytes. `fileName` must match a stored key exactly (`data.json`, `source.html`, `source.json`). |

| GET | `/actuator/health` \| `/liveness` \| `/readiness` | Spring Boot Actuator | 200 with status `UP`, or 503. No details (the root also lists `groups`). Overall health includes `db` and `diskSpace`; liveness and readiness use Spring's defaults (application state only, no `db`). |

**`taskId` has two meanings:** it is a TaskDefinition id under `/tasks` and a TaskExecution id under the results routes.

**Error handling**

- **`GlobalExceptionHandler`:**
  - `MethodArgumentNotValidException` → 400 `{timestamp, status, errors:[defaultMessage...]}`. Field names are dropped.
  - **Any** `IllegalArgumentException` → 400 `{timestamp, status, errors:[message]}`.
- **Controller-local `@ExceptionHandler`s** return 404 with an empty body:
  - `ExecutionController`: `JobDefinitionNotFoundException`, `JobExecutionNotFoundException`.
- **`ExecutionController` also returns 409** `{timestamp, status, errors:[message]}` for
  `InvalidJobStatusTransitionException` and `JobAlreadyRunningException`. The message names the current status.
  - `TaskController`: `JobDefinitionNotFoundException`, `TaskDefinitionNotFoundException`.
  - `ResultsController`: `TaskResultNotFoundException`, `EntityNotFoundException`.
- **Everything else** falls to Spring Boot's default error handling (500) **(inferred)**.

### 4.2 Request flows (before the executor)

**Create job.** `JobController.create` (`@Transactional`):

1. Bean validation runs on `@Valid` and cascades into `execution` and `scraping`, including the field name rules of
   `@HasValidFieldNames` and the format rules of `@ValidScrapingFormat`.
2. `JobNameValidator` checks `existsByName`, and a duplicate throws `IllegalArgumentException`, which becomes 400. The
   DB unique constraint is the backstop.
3. `JobDefinitionMapper.map(dto)` maps the DTO and saves it, cascading.
4. The saved entity is mapped to `ReadJobDefinitionDto`.

**PUT tasks (replace).** `TaskController`:

1. A native query finds which requested URLs are already active.
2. A native `@Modifying` update sets every *other* active task to `active=false` (soft delete).
3. New URLs become new `TaskDefinition`s (cascade save).

Kept URLs keep their ids.

**PATCH tasks.**

1. `remove` URLs are deactivated in memory and saved.
2. `add` URLs are filtered against the active set with a native query, and the rest are added.

**Execution operations.** `ExecutionApiService.start/pause/resume/stop` are each `@Transactional` and start with
`JobDefinitionService.getByIdForUpdate`, which locks the job definition row (`SELECT … FOR UPDATE`) until the
transaction ends. Operations on the same job, and the job status updates from `JobEventHandler`, therefore run one at a
time.

**Start.**

1. If the job has a running execution (`JobDefinition.findRunningExecution`: the latest one is PLANNED, ACTIVE,
   PAUSING or PAUSED), it throws `JobAlreadyRunningException` (409).
2. Otherwise `JobService.createJobByJobDefinitionId`:
   - creates `JobExecution(PLANNED)` and saves it to get its id;
   - creates one PLANNED `TaskExecution` per **active** `TaskDefinition` with a single `INSERT … SELECT`, without
     loading the task definitions;
   - builds the runtime `Job` with `JobMapper`, setting `Job.id` to the JobExecution id. The `Job` holds a snapshot of
     the execution and scraping configuration, used for the whole run. It holds no tasks.
3. Hand-off: a `TransactionSynchronization.afterCommit` calls `JobExecutorService.execute(job)`, so the async thread
   sees the committed task rows. Nothing is kept in memory before the commit, so a rollback needs no clean-up.
4. Returns the new execution, which the controller returns as 201 with a `Location` header.

**Pause / stop** lock the job definition, look up the execution in the path by its id and the job's id
(`JobExecutionService.getByIdAndJobDefinitionId`, so the job's other executions are not loaded; an unknown execution or
one of another job → `JobExecutionNotFoundException` → 404), call `transitionTo(PAUSING/STOPPED)`, save, and change the task statuses with one update query: pause sets the
PLANNED tasks to PAUSED, stop sets the PLANNED and PAUSED tasks to STOPPED. The executor is not called: the run finds no
PLANNED task to claim and ends ([§4.3](#43-execution-event-driven)).

**Resume** only accepts a PAUSED execution, so it returns 409 while the execution is still PAUSING. That is
deliberate: until then the previous run is still running, and a second run of the same execution would claim from the
same tasks, and both runs would wait for, and report the end of, the same ACTIVE tasks. It sets ACTIVE, sets the PAUSED tasks back to PLANNED with one update query,
builds a job with `JobService.createJob`, and hands it off like start, with the **same** JobExecution id. A job with no
tasks left still runs, so the execution reaches COMPLETED.

**Startup recovery.** `JobScheduler.startOutstandingJobs` (`@Async`, `@Transactional`, on `ApplicationReadyEvent`)
first moves every PAUSING execution to PAUSED and sets its ACTIVE tasks (cut off by the restart) back to PAUSED with an
update query, so a resume runs them again. For every execution in PLANNED or ACTIVE it then sets the ACTIVE tasks back
to PLANNED with an update query, so tasks that were in flight are scraped again, and builds a job with
`JobService.createJob`. The jobs are executed after the transaction commits. PAUSED executions are left alone. A job
with no tasks left still runs, so that it reaches COMPLETED.

**YAML jobs.** `JobRegistrar` is an `ApplicationRunner`, so Spring runs it on the main thread before it publishes
`ApplicationReadyEvent`. It therefore always finishes before startup recovery begins, and an exception stops startup.
For each `beluga.jobs` entry it:

1. Maps the entry to a `JobDefinition` with `JobDefinitionMapper.map(JobProperties)`.
2. Deletes any job with the same name with `deleteByName`. This cascades to its executions and result file rows, and
   the job gets a new id.
3. Saves the new definition.

It never creates an execution or starts the job. The delete and the save run in separate transactions, so a failed
save leaves the job deleted.

### 4.3 Execution (event-driven)

| # | Step | Thread |
| --- | --- | --- |
| 1 | `JobExecutorService.execute(Job)` (`@Async`), called after the commit that created, resumed or recovered the execution ([§4.2](#42-request-flows-before-the-executor)). | async (holds one pool thread for the whole job) |
| 2 | Publishes `JobStartedEvent` → `JobEventHandler` sets the execution to ACTIVE if it is still PLANNED. | same, synchronous |
| 3 | Creates a `JitterRateLimiter(tasksPerSecond)` and picks a batch size of about a tenth of a second of tasks (`ceil(tasksPerSecond / 10)`, between 1 and 250). Then, in a loop: `acquire(…)`, which ends early when the run has no claimed task left and the execution has no PLANNED task left (see [§4.5](#45-concurrency-and-in-memory-state)), in which case the loop ends. Only after the wait, when its claimed tasks are used up, `TaskExecutionService.claimNextPlannedTasks` claims the execution's unlocked PLANNED tasks with the lowest ids, up to the batch size, in its own transaction (an id-only `SELECT … FOR NO KEY UPDATE SKIP LOCKED`, one update to ACTIVE, and one select of their URLs into `ClaimedTask`s, so no entities are loaded). If there are none, the loop ends. Otherwise it builds the `Task` for the next claimed task from the `Job`'s snapshot (`TaskMapper`), and calls `Worker.execute(task)`. Claiming after the wait means a pause or stop during a long wait never leaves a claimed task undispatched. | same |
| 4 | `Worker.execute` (`@Async`) establishes the MDC, then publishes `TaskStartedEvent` → `TaskExecutionEventHandler#onTaskStarted` (ACTIVE plus `executedAt`), and an `ActivityEvent(TaskStartedActivity)`. | async worker; status update is synchronous and transactional |
| 5 | `ScrapingService.scrape` → `HttpService` (publishes `RequestActivity`). | worker |
| 6 | Publishes `TaskResultEvent` for `data.json` and, when `storeSource` is on, for `source.html` or `source.json` → `ResultStorageService` (`@Async`) → provider → `TaskResultStoredEvent` → `TaskExecutionEventHandler#onTaskResultStored` (`@Async`) inserts a `ResultFile`. | async |
| 7 | Publishes `ActivityEvent(TaskCompletedActivity)`, then `TaskCompletedEvent` → `TaskExecutionEventHandler#onTaskCompleted` (synchronous, COMPLETED). | worker |
| 7' | **On any exception in 4–7:** the error is logged, then `TaskFailedEvent` → `onTaskFailed` (synchronous, FAILED). No result events and no failure activity. | worker |
| 8 | Once no PLANNED task is left, `waitForAllTasksToFinish` checks every **100 ms** whether the execution still has an ACTIVE task (`TaskExecutionService.hasTasksWithStatus`, an `exists` query on the `(job_execution_id, status)` index), until it has none. | job thread |
| 9 | Publishes `JobRunEndedEvent` → `JobEventHandler` → `JobDefinitionService.finishJobExecutionRun`, which decides under the job definition lock: ACTIVE → COMPLETED; PAUSING with PAUSED tasks → PAUSED; PAUSING without them → COMPLETED; any other status (STOPPED) is left alone. | job thread, synchronous |

**Consequences of the async storage step**

- A task, and even the whole job, can be COMPLETED **before** its results are stored. The results endpoints can briefly
  return 404 for a fresh task.
- A storage failure is only logged by Spring's default async exception handler **(inferred)**. It never fails the task,
  and no `ResultFile` row is written.

**Pause / stop / resume**

- **Pause:** `ExecutionApiService.pause` sets the execution to PAUSING and its PLANNED tasks to PAUSED with one update
  query. In-flight tasks finish normally. Tasks the run has claimed but not dispatched yet are ACTIVE, so they are still
  dispatched: the pause takes effect at most one batch (about a tenth of a second) later. The dispatch loop's next claim
  finds no PLANNED task and the loop ends; once
  the in-flight tasks have finished, `finishJobExecutionRun` moves the execution from PAUSING to PAUSED. A run that is
  waiting for the rate limiter notices the pause within about a second, even at a low rate, so an execution stays
  PAUSING only while its in-flight tasks run. A claim that races the pause either locked its row first, and the
  task counts as in flight, or runs after the pause and finds no PLANNED task. A pause before the run starts works the
  same way: the run finds nothing to claim.
- **Stop:** sets the execution to STOPPED and its PLANNED and PAUSED tasks to STOPPED with one update query. The run
  ends the same way; `finishJobExecutionRun` leaves a STOPPED execution alone.
- **Resume:** only acts on a PAUSED execution. It sets ACTIVE and the PAUSED tasks back to PLANNED, and hands off a new
  job (`execute` after commit) with the **same** JobExecution id.

### 4.4 Event catalogue

| Event | Fields | Published by | Listeners | Mode |
| --- | --- | --- | --- | --- |
| `JobStartedEvent` | jobDefinitionId, jobExecutionId | `JobExecutorService#execute` | `JobEventHandler#onJobStartedEvent` | sync |
| `JobRunEndedEvent` | jobDefinitionId, jobExecutionId | `JobExecutorService#execute`, when the run has no PLANNED task left and the execution has no ACTIVE task (also after a pause or stop) | `JobEventHandler#onJobRunEndedEvent` | sync |
| `TaskStartedEvent` | jobDefinitionId, jobId (= JobExecution id), taskId (= TaskExecution id) | `Worker` | `TaskExecutionEventHandler#onTaskStarted` | sync, tx |
| `TaskCompletedEvent` | same as above | `Worker` | `TaskExecutionEventHandler#onTaskCompleted` | sync, tx |
| `TaskFailedEvent` | same as above | `Worker` | `TaskExecutionEventHandler#onTaskFailed` | sync, tx |
| `TaskResultEvent` | + key, `Payload<?>` | `Worker` | `ResultStorageService#onTaskResultEvent` | async |
| `TaskResultStoredEvent` | + namespace, key, payload | `ResultStorageService` | `TaskExecutionEventHandler#onTaskResultStored` | async |
| `ActivityEvent` | `Activity` | `Worker`, `HttpService` | `ActivityLoggingService#onActivityEvent` | async, tx |
| `ApplicationReadyEvent` (Spring) | — | Spring Boot | `JobScheduler#startOutstandingJobs` | async |

**Listener ordering.** Listeners without `@Async` run on the publisher's thread, in an order the code doesn't define. The
order across `@Async` listeners is not guaranteed.

### 4.5 Concurrency and in-memory state

| State | Type | Owner |
| --- | --- | --- |
| Configuration snapshot | `Job`, held by its run's thread | `JobExecutorService#execute` |

Which tasks are left, running, paused or stopped is only kept in the database.

- **Single executor:** `AsyncConfig.taskExecutor` is a `ThreadPoolTaskExecutor` with core 256, **queue capacity 0** and
  the default (unbounded) max pool size, wrapped in `CustomAsyncTaskExecutor`. **Every** `@Async` method shares this
  pool: job loops, workers, storage and activity listeners.
- **Concurrency limit:** there is no cap on concurrent workers. Effective concurrency is roughly rate × task duration.
  `ExecutionConfiguration.workers` exists but is never read.
- **`JitterRateLimiter`:** Guava `RateLimiter.create(tasksPerSecond)`.
  - After each permit it sleeps a random jitter in `[min(2000, 0.3·base), min(5000, 0.7·base))` ms, where
    `base = 1000 / rate`.
  - With 5 % probability it adds a further sleep of the value `acquire()` returned. That value is in seconds but is
    used as milliseconds, so the sleep is almost always 0 ms. This is a bug.
  - The average rate stays about `tasksPerSecond`; only the phase shifts **(inferred)**.
  - The dispatch loop calls `acquire(permitNeeded)`. Waits longer than one second, for the permit or the jitter, are
    split into one-second steps, and between steps it asks `permitNeeded`, which checks with an `exists` query whether
    the execution still has a PLANNED task. It only asks while the run has no claimed task left, since claimed tasks are
    ACTIVE and must be dispatched. If not, the wait ends early and the loop ends. At one task per second or
    more no wait is longer than a step, so the check never runs.
- **Shutdown:** not handled. There is no `@PreDestroy`, `SmartLifecycle` or `ContextClosedEvent`. In-flight runs are
  lost, and recovery happens on the next startup through `JobScheduler`.

---

## 5. Decisions & constraints

These look odd but are deliberate. **Don't "fix" them** without discussing it first.

### Architectural invariants

1. **One instance owns execution.** This is a choice, not a technical limit: no run state that matters lives only in
   memory. But startup recovery sets every ACTIVE task back to PLANNED or PAUSED, which would take over the tasks
   another instance is running, and rate limiting is per run in memory, so a second instance would double a job's rate.
   Several instances need leases on claimed tasks and a shared rate limit. Don't add a second instance without that
   design change.
2. **Definitions and executions are separate concepts.** Never store run state on a definition, and never mutate a
   definition from the executor.
3. **Runtime `Job` and `Task` are non-persistent snapshots.** Their ids are the `JobExecution` and `TaskExecution` ids,
   not definition ids. `JobMapper` auto-maps `id ← definition.id`, and `JobService` deliberately overwrites it.
4. **Components after the executor hand-off communicate through Spring events.** Follow the flow by searching for
   `@EventListener`. Don't add direct calls between the execution, storage, status and activity components.
5. **Schema changes need a Flyway migration in both `db/sqlite/` and `db/postgresql/`.** Hibernate DDL generation is off.

### Deliberate choices

- **Start, resume and startup recovery run the job `afterCommit`.** The run claims its tasks from the database, so it
  must only start once the task rows (and status changes) are committed. Nothing is put in memory before that, so a
  rollback needs no clean-up.
- **Claiming relies on a row lock.** `claimNextPlannedTasks` locks the claimed rows (`SELECT … FOR NO KEY UPDATE SKIP
  LOCKED` on PostgreSQL) in its own transaction, so a claim and a pause or stop update on the same execution never both
  take a task. Rows locked by an uncommitted pause or stop are skipped, so the claim can come back empty while PLANNED
  rows still exist; the run then ends, and `finishJobExecutionRun` waits on the job definition lock for that pause or
  stop. On SQLite the dialect leaves the lock out; that is safe because the single connection already serializes all
  transactions.
- **The end of a run is decided under the job definition lock, not by the executor.** The executor only knows that no
  PLANNED task is left. Whether that is because the run is done, paused or stopped is read from the database by
  `finishJobExecutionRun`, after any pause or stop that held the lock has committed.
- **A run ends when its execution has no ACTIVE task in the database,** not by counting the tasks it handed out. A
  claimed task is ACTIVE until `TaskExecutionEventHandler` sets it to COMPLETED or FAILED. If both of those updates fail,
  the task stays ACTIVE and the run never ends; the next startup's recovery plans it again.
- **Execution operations lock the job definition row** (`JobDefinitionRepository.findByIdForUpdate`,
  `PESSIMISTIC_WRITE`). This is what enforces one running execution per job: without it two simultaneous starts could
  both see no running execution. No database constraint backs the rule. On SQLite the lock adds nothing, because the
  single connection already serializes all transactions.
- **An execution with zero tasks still runs through the executor,** so it reaches COMPLETED.
- **Rate limiting is per job, not per host.** Each running job gets its own `JitterRateLimiter(tasksPerSecond)`, so
  several jobs that target the same site add up their rates. This is intended. Per-host limiting is a possible future
  feature, not a missing one; don't flag it as a defect.
- **Task URLs are `java.net.URL`, but are never compared as `URL`s.** Don't put a `URL` in a `Set` or `Map` key, and
  don't compare two with `equals`: `URL.equals` and `hashCode` resolve the host over DNS, so distinct URLs on the same
  IP are merged and every comparison blocks on a lookup. Compare `toExternalForm()` strings, the same form Hibernate
  stores and the native queries compare. The request DTOs use `List<URL>` for the same reason, because Jackson would
  fill a `Set<URL>` by hashing. `java.net.URI` was tried and rejected: it is stricter than `URL` and rejects hosts with
  underscores, non-ASCII hosts and unencoded spaces, and Hibernate has no built-in mapping for it.
- **The MDC is cleared on every async task** (`CustomAsyncTaskExecutor`), so context never leaks between pooled tasks.
  Re-establish it with `logger.with(...)`.
- **Only SQLite scans `com.beluga.persistence.sqlite.converter` (`InstantConverter`).** SQLite has no timestamp type, so
  `Instant` is stored as ISO-8601 text. PostgreSQL uses native `timestamp`. Don't copy the converter to PostgreSQL.
- **Entity scan packages are listed separately** in `SqlitePersistenceConfig` and `PostgreSqlPersistenceConfig`. A new
  entity package must be added to **both**.
- **Each backend config defines its own** data source, entity manager and transaction manager. The matching Boot
  auto-configurations are excluded in `BelugaScraper`.
- **SQLite runs with a single connection** (`maximumPoolSize(1)`) to avoid `SQLITE_BUSY` **(inferred)**. All DB work is
  serialized on SQLite.
- **The backend defaults live in `application.yml`,** not in the Java field defaults, because the conditional beans read
  the raw `Environment`. Removing those YAML defaults means no persistence config and no storage provider get created.
- **Task deduplication applies to active tasks only; removal is a soft delete,** so history (`TaskExecution`) keeps a
  valid reference. See `docs/system_guarantees/task_deduplication.md`.
- **Properties data points use one block per type with no `type` key,** so a type and its settings can't disagree.
  Exactly one block is required. The DTOs keep a `type` discriminator because that is the JSON API's contract.
- **`ExtractionTypeProperties` is sealed,** and its implementations must share its package. A sealed interface in the
  unnamed module requires that. In return, `ExtractionDefinitionMapperService` gets a compile-time exhaustiveness check.
- **Actuator exposes only `health`, without details or authentication.** `management.endpoints.access.default: none`
  disables every other endpoint; `env` in particular can leak secrets. `show-details: never` keeps infrastructure
  details out of the response. Keep the health endpoint unauthenticated when API authentication is added, because
  Docker and orchestrator probes can't send credentials.
- **Readiness does not include `db`.** The probe groups use Spring's defaults, so a database outage shows on
  `/actuator/health` (which the Docker `HEALTHCHECK` calls) but doesn't fail the liveness or readiness probes.
- **Hardcoded runtime paths:** `/app/db/sqlite.db` and `/app/data` match the Docker image layout. On Windows they
  resolve to `C:\app\...`, which is separate from `/app` under WSL.

---

## 6. Testing architecture

- **Test layout:** `src/beluga-scraper/src/test/java`, mirroring the main packages. Surefire also runs
  `*IntegrationTest`; there is no Failsafe phase.
- **Unit tests:**
  - Mockito plus Instancio. Custom Instancio generators are registered in
    `src/test/resources/META-INF/services/org.instancio.spi.InstancioServiceProvider`.
  - Configuration binding and bean wiring are tested with `ApplicationContextRunner`, which is fast and needs no
    Docker. See `BelugaScraperPropertiesTest` and `ResultStorageBackendSelectionTest`. Prefer this over an integration
    test for property, conditional-bean or wiring checks.
- **Integration tests** (`integration_test/`):
  - They extend `BaseIntegrationTest` (`@SpringBootTest`,
    `@DirtiesContext(BEFORE_EACH_TEST_METHOD)`, so they are slow) and **must** use `@TestTemplate`, not `@Test`.
  - `@MultiStoreTest` / `MultiStoreTestExtension` runs each test once against PostgreSQL (Testcontainers
    `postgres:17.0`) and once against SQLite. It switches profiles (`postgresql`, `sqlite` in `src/test/resources`) by
    setting the **JVM-wide system property** `spring.profiles.active`.
  - The profile is therefore not part of Spring's context cache key. When one variant fails to load its context, the
    failure threshold also skips the other variant.
  - They need Docker and a writable `/app/db`; with FILE_SYSTEM storage they also write to `/app/data`.
- **HTTP stubs:** OkHttp `mockwebserver3`, not `com.sun.net.httpserver`.
- **S3:** `S3ResultDataStoreProviderIntegrationTest` saves and retrieves through the real S3 beans against MinIO
  (Testcontainers). It loads only the S3 beans plus the `s3` test profile, not persistence.

---

## 7. Change recipes

### Add or change an extraction type

Touch every layer in [§3.1](#31-four-parallel-model-layers):

1. **Write and read DTOs** in `api/job/dto/{write,read}/extraction_configuration/<type>/`, and register the subtype in
   `@JsonSubTypes` on `WriteExtractionConfigurationDto`.
2. **Properties:** add `<Type>ExtractionConfigurationProperties` to the **same package** as `ExtractionTypeProperties`.
   Add it to the `permits` list, add a field plus a map entry in `ExtractionConfigurationProperties`
   (`getExtractionTypesByName`), and add a `switch` case in `ExtractionDefinitionMapperService`. The compiler enforces
   the last one.
3. **Entity:** `model/job_definition/.../extraction_definition/<type>/`, with `@DiscriminatorValue`.
4. **Runtime config:** `execution/model/task/extraction_configuration/<type>/`.
5. **Mappers:**
   - `mapper/job/scraping_configuration/extraction_definition/<type>/` (DTO/properties ↔ entity), plus
     `@SubclassMapping`s in `ExtractionDefinitionMapper`.
   - `mapper/task/configuration/extraction_configuration/<type>/` (entity → runtime), plus a `@SubclassMapping` in
     `ExtractionConfigurationMapper`.
6. **`ScrapingService`:** add a `switch` case. The class isn't sealed, so a missing case falls to the `default` throw at
   runtime.
7. **Migrations:** add the subtype table in **both** `db/sqlite` and `db/postgresql`.
8. **Docs:** update `docs/configuration/jobs.md` and `docs/api_specs/job_api.yaml`.

### Add an entity package

Add it to the scan list in **both** `SqlitePersistenceConfig` and `PostgreSqlPersistenceConfig`, and write migrations
for both backends.

### Add a result storage backend

1. Subclass `ResultDataStoreProvider` and gate it with a new `@Is<Type>ResultStorage` annotation and condition in
   `result_storage/config/conditionals`, following `@IsS3ResultStorage`.
2. Add the enum value to `DataStoreType`, a prefix branch to `NamespaceFactory`, and properties to
   `ResultStorageProperties`, plus a `switch` case in `HasCorrectResultStorageValidator`. The compiler enforces the
   last one.
3. Extend `ResultStorageBackendConfigurationTest`.

### Add a new event or listener

- **Async listener:** add `@Async` if it does I/O, and re-establish logging context with `logger.with(...)`, because the
  MDC is cleared.
- **Synchronous listener:** it runs on the publisher's thread and inside the publisher's failure path. In `Worker`, an
  exception from a synchronous listener turns the task into FAILED.
- Add the event to the catalogue in [§4.4](#44-event-catalogue).

### Change execution flow or in-memory state

Keep [the invariants](#architectural-invariants). The task statuses in the database are shared by the dispatch loop
(claims and the end-of-run check), worker events and stop, pause and resume requests (update queries), so check every
change against all of them.
