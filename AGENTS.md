# AGENTS.md

Reactive School API: a Spring Boot 4.2 WebFlux + Spring Data R2DBC app (Java 17) managing students, semesters, subjects, and enrollment records. Persisted to embedded H2.

## Commands

```bash
./mvnw clean install                                        # build + test; coverage report at target/site/jacoco
./mvnw -Pnt spring-boot:run                                 # run, skipping tests; app on :8989
```

- `-Pnt` skips tests; `-Pdebug` (or `-Ddebug=true`) enables remote debug on port 7008. Quirk: both the `nt` and `debug` profiles are activated by the `debug` property, so `-Ddebug=true` alone also skips tests.
- JaCoCo coverage: 30% line-coverage gate enforced at `verify` (replaced OpenClover, whose
  check was never wired into the build); `model/` and `config/` are excluded from it.
- Tests run under the `test` profile (`src/test/resources/application.properties` sets
  `spring.profiles.active=test`). That file **shadows** `src/main/resources/application.properties`
  (same classpath root), so the R2DBC settings must be repeated in both; main's logging
  levels do not apply under tests. The test profile disables schema initialization, so
  repository tests need their own fixtures/mocks.
- `DataInitializer` (an `ApplicationRunner`) seeds 3 students + 7 subjects on every startup; under
  the `test` profile its INSERTs fail with `BadSqlGrammarException` (tables absent) — expected
  noise, not a regression.

## Architecture

Package root `com.melg.schoolapp`, strict layering:

- `controller/` — WebFlux `@RestController`s; all routes live under `/school/...`, with paths defined
  as `*_PATH` constants (`STUDENT_PATH`, `RECORD_PATH`, `SEMESTER_PATH`, `SUBJECT_PATH`). All
  GETs declare `produces = APPLICATION_JSON_VALUE`. `saveStudent` is `@ResponseStatus(CREATED)` → 201.
  `RecordController.maximumAllowedCreditsExceptionHandler` is a `@ExceptionHandler` → 400 with
  `{"message":"Maximum Allowed Credits Per Student"}`.
- `service/` — `I*Service` interfaces with `impl/` implementations. Business rules and
  `@Transactional` live here (on add/update/enroll/delete in the impls). Ad-hoc SQL joins go
  through `DatabaseClient` with `BiFunction` row mappers (see `StudentServiceImpl.SQL_FINDSUB_STUD_SEM`
  and `RecordServiceImpl`'s credits query).
- `repository/` — Spring Data R2DBC reactive repositories (`ReactiveCrudRepository`). Custom queries:
  `StudentRepository.findByLastName`, `RecordRepository.findRecordByFk` (see quirks below).
- `model/` — entities extend `Base` (commons-lang3 reflection `equals`/`hashCode`/`toString`), map
  via `@Table`, and use Lombok (`@Data`, `@Builder`, `@RequiredArgsConstructor`). All four
  entities carry `@JsonAutoDetect(creatorVisibility = NONE)` — Jackson 3 (Boot 4) treats
  `@AllArgsConstructor`/`@RequiredArgsConstructor` as implicit property-based creators, which fed
  `null` into `@NonNull` fields on partial bodies; this annotation restores default-ctor +
  setter semantics. Required fields use JSpecify `@NonNull` (not Spring's, which is deprecated
  for Boot 4).
- `dto/` — response shapes (`RecordDTO` in use; `StudentDTO` is dead code kept for parity).
- `config/Config.java` — runs `src/main/resources/schema.sql` at startup via
  `ConnectionFactoryInitializer`; `@Profile("!test")` so it is skipped under the test profile.

Domain model: `Student`, `Semester`, `Subject`, `Record`. `Record` is the enrollment entity
(student × subject × semester, with grade). `Student.currentSemesterId` points at the student's
current semester — a `Long` FK to `SEMESTERS` (H2 2.x rejects binding a String to INTEGER), mapped
with an uppercase `@Column("CURRENT_SEMESTER_ID")` because Spring Data R2DBC 2026.0 (Boot 4)
quotes identifiers in generated DML and quoted names are case-sensitive. `Semester` on `Student`
is `@Transient` with manual accessors — not a column. Schema and ER diagram:
`src/main/resources/schema.sql`, `SchoolER.erm`, `SchoolER.sql`, `docs/`.

## Business rules

- A student may enroll in at most `student.credits.total.max` credits (default 20, set in
  `application.yml`) per semester. Enforced in `RecordServiceImpl.addRecord`, which throws
  `MaximumAllowedCreditsException`; `RecordController` handles it with a `@ExceptionHandler`
  returning HTTP 400.
- `SemesterController.updateSemester` falls back to `addSemester` when `semesterId` is null.
- `StudentServiceImpl.updateStudent` updates name/nationality only — it never touches
  `currentSemesterId` or `totalCredits` (`totalCredits` is written by `addRecord`).
- `enrollStudentToSemester` sets `current_semester_id` via a direct SQL UPDATE, not the entity save.

## Quirks & blast radius (verify before editing)

- `RecordRepository.findRecordByFk`'s `@Query` text is concatenated as
  `... subject_id = :subjectId` + `"student_id = ..."` — missing ` AND ` between the first two
  predicates. H2 tolerates it; don't "fix" it blindly — check delete behavior first.
- `RecordServiceImpl.deleteRecord` passes `record.getRecordId()` into `findRecordByFk`'s **subjectId**
  parameter position, so DELETE matches on `(subject_id = recordId, student_id, semester_id)`. It
  works in the smoke data only because recordId == subjectId there; record 6 (subjectId 5)
  does not match. A non-matching DELETE returns an empty body (200, empty `Mono`), not 404.
- `Student` is referenced across services, controllers, and tests — run `codegraph impact Student`
  (80 affected symbols) before editing shared entities.
- The `test` profile's `application.properties` shadows the main one entirely; any new R2DBC or init
  setting must be repeated there.

## Conventions

- Keep the reactive chain end-to-end: controllers and services return `Flux`/`Mono`; never block
  (Netty event-loop threads make `block()` throw `IllegalStateException`).
- Log with `@Slf4j` using `state=<action>, api=<component>` messages.
- `Student` implements `Persistable<Long>` with a `newStudent` flag and `setAsNew()` — R2DBC uses
  `isNew()` to pick insert vs. update, so set the flag when saving a detached entity.
- Boot 4 dropped the monolithic `spring-boot-starter-test`: use per-technology test starters
  (`spring-boot-starter-webflux-test`, `spring-boot-starter-data-r2dbc-test`, `reactor-test`);
  slice annotations moved packages (`org.springframework.boot.webflux.test.autoconfigure.WebFluxTest`,
  `org.springframework.boot.data.r2dbc.test.autoconfigure.DataR2dbcTest`); `@MockBean` →
  `@MockitoBean`.
- Use JSpecify `@NonNull` (`org.jspecify.annotations.NonNull`), not Spring's `@NonNull`.
- Check blast radius before editing shared entities: `Record` and `Student` are referenced across
  services, controllers, and tests.

## Navigation

- The `codegraph` CLI is indexed for this repo (38 files, 617 nodes). Use `codegraph query <sym>`
  for symbol search, `codegraph explore <sym...>` for source + call paths in one shot,
  `codegraph context <task>` for task context, `codegraph node <sym>` for one symbol's source +
  caller/callee trail, `codegraph callers`/`callees`/`impact` for call-graph analysis,
  `codegraph affected <files>` for tests affected by changed files, `codegraph cycles` for
  circular imports, and `codegraph status` for index stats.
- `MIGRATION-SPRING-BOOT-4.1.md` — the full 2.4.3 → 3.5.16 → 4.1.3 → 4.2.0 migration record
  (per-phase smoke results, version deltas, gotchas).
- `Insomnia.json` — ready-made Insomnia collection for the API.
- `README.md` — full endpoint list and the CI/CD pipeline (AWS CodePipeline → CodeBuild via
  `buildspec.yml` → Docker Hub → GCP Kubernetes).