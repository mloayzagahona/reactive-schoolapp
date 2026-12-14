# AGENTS.md

Reactive School API: a Spring Boot 4.1 WebFlux + Spring Data R2DBC app (Java 17) managing students, semesters, subjects, and enrollment records. Persisted to embedded H2.

## Commands

```bash
./mvnw clean install                                        # build + test; coverage report at target/site/jacoco
./mvnw -Pnt spring-boot:run                                 # run, skipping tests; app on :8989
```

- `-Pnt` skips tests; `-Pdebug` (or `-Ddebug=true`) enables remote debug on port 7008.
- JaCoCo coverage: 30% line-coverage gate enforced at `verify` (replaced OpenClover, whose
  check was never wired into the build); `model/` and `config/` are excluded from it.
- Tests run under the `test` profile (`src/test/resources/application.properties`). The test profile disables schema initialization, so repository tests need their own fixtures/mocks.

## Architecture

Package root `com.melg.schoolapp`, strict layering:

- `controller/` — WebFlux `@RestController`s; all routes live under `/school/...`, with paths defined as `*_PATH` constants.
- `service/` — `I*Service` interfaces with `impl/` implementations. Business rules and `@Transactional` live here.
- `repository/` — Spring Data R2DBC reactive repositories. Ad-hoc SQL joins go through `DatabaseClient` (see `StudentServiceImpl.SQL_FINDSUB_STUD_SEM`).
- `model/` — entities extend `Base`, map via `@Table`, and use Lombok (`@Data`, `@Builder`, `@RequiredArgsConstructor`).
- `dto/` — response shapes (e.g. `RecordDTO`).
- `config/Config.java` — runs `src/main/resources/schema.sql` at startup via `ConnectionFactoryInitializer`; skipped under the `test` profile. `DataInitializer` seeds sample students and subjects on every startup.

Domain model: `Student`, `Semester`, `Subject`, `Record`. `Record` is the enrollment entity (student × subject × semester, with grade). `Student.currentSemesterId` points at the student's current semester. Schema and ER diagram: `src/main/resources/schema.sql`, `SchoolER.erm`, `SchoolER.sql`, `docs/`.

## Business rules

- A student may enroll in at most `student.credits.total.max` credits (default 20) per semester. Enforced in `RecordServiceImpl.addRecord`, which throws `MaximumAllowedCreditsException`; `RecordController` handles it with a `@ExceptionHandler` returning HTTP 400.

## Conventions

- Keep the reactive chain end-to-end: controllers and services return `Flux`/`Mono`; never block.
- Log with `@Slf4j` using `state=<action>, api=<component>` messages.
- `Student` implements `Persistable<Long>` with a `newStudent` flag and `setAsNew()` — R2DBC uses `isNew()` to pick insert vs. update, so set the flag when saving a detached entity.
- Check blast radius before editing shared entities: `Record` and `Student` are referenced across services, controllers, and tests.

## Navigation

- The `codegraph` CLI is indexed for this repo. Use `codegraph query`, `codegraph explore`, and `codegraph impact` for symbol search, call paths, and change-impact analysis.
- `README.md` — full endpoint list and the CI/CD pipeline (AWS CodePipeline → CodeBuild via `buildspec.yml` → Docker Hub → GCP Kubernetes).