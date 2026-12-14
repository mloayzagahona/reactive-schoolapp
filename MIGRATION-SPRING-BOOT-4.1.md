# Migration Plan: Spring Boot 2.4.3 → 4.1.3

Official guide: <https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide>
(retrieved 2026-12-12; its "Before You Start" step — upgrade to latest 3.5.x first — is exactly
the staged path below).

## Version reality (verified against GitHub releases, repo1.maven.org, and the 4.1.3 POMs)

| Artifact | Status |
|---|---|
| Spring Boot 4.1.x | **GA** — latest patch **4.1.3** (2026-11-19); 4.1.0 GA'd 2026-06-10 |
| Spring Boot 4.2.0 | GA (2026-11-19) — out of scope here; the 4.1 → 4.2 delta is small if you later want to retarget with a one-line bump |
| Spring Boot 3.5.x | GA — latest 3.5.16, used below as the intermediate step |

**Target: 4.1.3** (latest 4.1.x patch). Verified target stack from
`spring-boot-dependencies-4.1.3.pom`:

- Java **17** baseline (`maven.compiler.release=17`; local JDK is 25 — fine)
- Spring Framework **7.0.11**, Spring Data BOM **2026.0.3**, Reactor BOM **2025.0.9**
- **Jackson 3** (jackson-bom 3.1.8); Boot 4 starter renames: `spring-boot-starter-webmvc`,
  `spring-boot-starter-jackson`
- H2 **2.4.240**, r2dbc-h2 1.1.0.RELEASE, r2dbc-spi 1.0.0
- Lombok **1.18.48**, commons-lang3 **3.20.0** (managed by parent)

Recommended path: **2.4.3 → 3.5.16 → 4.1.3**. The 3.x hop isolates the jakarta/Java-17/H2-2.x
breaking changes; the 4.1 hop is then small. A direct 2.4.3 → 4.1.3 jump is possible (the
codebase is 31 files with no `javax.*`), but the staged path keeps failures attributable.

## Current-state findings that shape the plan

1. **No `javax.*` anywhere in `src/`** — the jakarta migration is a no-op for this codebase.
2. **Jackson usage is annotation-only** (`com.fasterxml.jackson.annotation.JsonInclude` in
   `Student`, `StudentDTO`) — Jackson 3 keeps the annotations package, so these survive.
3. **The app is not actually running reactive today.** `spring-boot-starter-data-rest` pulls
   `spring-boot-starter-web` (webmvc), and when both web and webflux starters are present Boot
   picks the **servlet** stack. There is **zero Spring Data REST usage** (no
   `@RepositoryRestResource`). Removing it flips the app to true WebFlux/Netty — an intended
   behavior change that needs endpoint-level testing (see Risks).
4. **`vavr` is unused** (no imports anywhere) — drop it. `commons-lang3` **is** used, by
   `model/Base.java` (reflection toString/equals/hashCode) — keep it.
5. **Dead configuration**: `spring.datasource.hikari.*` (R2DBC never uses JDBC pools),
   `spring.mvc.throw-exception-if-no-handler-found` and `spring.resources.add-mappings`
   (servlet-only, removed in Boot 3).
6. **`schema.sql` is H2 1.x dialect** (`SERIAL`, `ON UPDATE RESTRICT`); H2 jumps 1.4.x → 2.4.x.
7. **Tooling drift**: Maven wrapper 3.6.3 (and `mvnw` is not executable), Clover pinned at
   4.4.1 (latest 4.5.2), Dockerfile on EOL `adoptopenjdk/openjdk11` with `EXPOSE 8080`
   while the app listens on **8989**, buildspec on `corretto11`.
8. `spring-restdocs-mockmvc` is on the test classpath but unused and servlet-based — drop.
9. **`@MockBean` is used twice in `StudentControllerTest`** — removed in Boot 4.0 (deprecated
   since 3.4), replaced by Spring Framework's `@MockitoBean`.
10. **4 model files use `org.springframework.lang.NonNull`** (`Student`, `Semester`, `Subject`,
    `Record`) — deprecated in favor of JSpecify (`org.jspecify`, 1.0.1, managed by the 4.1.3
    BOM).
11. No `spring.jackson.*` properties, no custom `ObjectMapper`/`HttpMessageConverters`, no
    actuator → most Jackson-3/HttpMessageConverters/probes migration items are no-ops here.

---

## Phase 0 — Baseline and tooling ✅ DONE

- [x] `git checkout -b migrate/spring-boot-4.1`
- [x] `chmod +x mvnw`; wrapper upgraded to Maven **3.9.9** (wrapper 3.3.4, only-script)
- [x] Baseline recorded (see below)

**Baseline results (JDK 11, Maven 3.9.9, Boot 2.4.3):**
- `./mvnw clean install` → BUILD SUCCESS, **6/6 tests green** (StudentControllerTest 4,
  StudentRepositoryTest 1, SchoolappApplicationTests 1)
- App boots on **Tomcat 9.0.43, port 8989** — servlet stack confirmed at runtime (finding 3;
  jar bundles both tomcat-embed and netty, Tomcat wins)
- Smoke: `GET /school/student/all|/1`, `/school/subject/all`, `/school/semester/all`,
  `/school/record/all` → 200 with seeded data; `POST /school/student` → 201; 4 records for
  student 1/semester 1 (18 credits) → 200 with `totalCredits` updated to 18; 5th record
  (23 credits) → **400** (credit cap rule works)

**Done when:** branch exists, baseline build and endpoint smoke pass on 2.4.3, results noted.

## Phase 1 — Jump to Spring Boot 3.5.16 (intermediate GA) ✅ DONE (2026-12-13)

### pom.xml
- [x] Parent `2.4.3` → `3.5.16`; `<java.version>17</java.version>`
- [x] Remove `spring-boot-starter-data-rest` (finding 3), `spring-restdocs-mockmvc`, `vavr`
- [x] Keep `spring-boot-starter-webflux`, `spring-boot-starter-data-r2dbc`, `h2`, `r2dbc-h2`,
      `commons-lang3`, `lombok`, `spring-boot-starter-test`, `reactor-test`
      (+ explicit `maven-compiler-plugin` `annotationProcessorPaths` for Lombok so the
      build works on JDK 23+, where implicit processor discovery was removed)
- [x] Remove the commented-out spotify dockerfile plugin block (dead config)

### Code
- [x] No javax changes needed. `org.springframework.lang.NonNull` in models is deprecated in
      Spring 6.1+ but still compiles in 3.5 — migrate to JSpecify in Phase 2.
- [x] `config/Config.java`: `ConnectionFactoryInitializer`/`ResourceDatabasePopulator` exist in
      Spring Data R2DBC 3.x — compiles unchanged.
- [x] Tests keep `@MockBean` (deprecated since 3.4 but functional in 3.5); swap to
      `@MockitoBean` in Phase 2.
- [x] **Fix found by smoke test 1**: `Student.currentSemesterId` was `String` against an
      INTEGER FK column — H2 1.4 coerced it silently, H2 2.x rejects the binding (500s on
      POST student/record and on the record-save path's student update). Changed to `Long`.
      JSON contract note: the field now serializes as a number (`"currentSemesterId":1`)
      instead of a string.
- [x] **Fix found by smoke test 2**: `RecordController.findEnrolledStudentsPerSubjectPerSemester`
      (GET) had `consumes = APPLICATION_JSON_VALUE` — WebFlux answers a Content-Type-less GET
      against a `consumes`-restricted mapping with **415**. Removed `consumes` (GET has no
      body). PUT/POST/DELETE keep theirs (they carry `@RequestBody`).
- [x] `RecordServiceImpl.addRecord` de-blocked: the old `Exceptions.propagate` + `block()`
      chain threw `IllegalStateException` on Netty event-loop threads (Tomcat's blocking
      worker threads used to hide it). Rewritten fully reactive (`flatMap`/`thenReturn`);
      the credit-cap check now signals via `Mono.error` and the controller's
      `@ExceptionHandler` still maps it to 400. Controller's blanket
      `onErrorMap(ex -> new MaximumAllowedCreditsException())` removed (it masked real
      errors as 400).

### Tooling (optional, per official guide)
- [ ] `spring-boot-properties-migrator` skipped — all properties were reviewed by hand
      instead (see Resources); no renamed/removed ones remained after cleanup.

### Resources
- [x] `application.properties`: delete `spring.datasource.hikari.*`; keep `server.port=8989`,
      `student.credits.total.max=20`, logging levels. Added explicit `spring.r2dbc.url`
      (H2 2.x made `YEAR` a reserved keyword → `NON_KEYWORDS=YEAR` for SEMESTERS.year)
      and `spring.sql.init.mode=never` (Boot 3.x runs schema.sql via R2DBC SQL init *in
      addition to* `Config.java`'s `ConnectionFactoryInitializer` — double-init race).
      Test-classpath `application.properties` shadows the main one, so both were updated.
- [x] `application.yml`: delete `spring.mvc.*` / `spring.resources.*` (dead servlet props)
- [x] `schema.sql`: `SERIAL` → `INT GENERATED BY DEFAULT AS IDENTITY` (all 4 tables);
      FK `ON UPDATE RESTRICT ON DELETE RESTRICT` clauses parse fine on H2 2.x.
      `StudentRepositoryTest`'s inline DDL updated the same way.

### Tests
- [x] `@WebFluxTest`, `WebTestClient`, `@MockBean`, BDDMockito unchanged in 3.x — no
      compilation fallout; `@AutoConfigureRestDocs` import dropped with the restdocs dep.

**Done when:** ✅ `./mvnw clean install` green on 3.5.16 (6/6 tests, JDK 25 runtime);
app starts on 8989 via **Netty** (`Netty started on port 8989`); every README endpoint
smoke-tested — GETs 200, POST student 201, enroll 200 (+`currentSemesterId` updated),
4 records → `totalCredits=18`, 5th record → **400** with the credit-cap message,
PUT/DELETE student/semester/subject/record all 200, both DatabaseClient join endpoints 200.

## Phase 2 — Jump to Spring Boot 4.1.3  ✅ COMPLETE

**Result:** `./mvnw clean install` green on Boot 4.1.3 / Framework 7.0.11 / Spring Data
2026.0.3 / Reactor 2025.0.9 / Jackson 3.1.8 / H2 2.4.240, JDK 25 runtime, Java 17 target.
6/6 tests pass. App starts on Netty :8989; full endpoint smoke identical to the Phase 1
baseline (all GETs 200, POST student 201, 4 records -> totalCredits 18, 5th record 400
`{"message":"Maximum Allowed Credits Per Student"}`, enroll 200 + currentSemesterId updated,
all PUT/POST 200, both DatabaseClient joins 200, JSON shapes unchanged).

- [x] Parent `3.5.16` -> `4.1.3` (plain Maven Central, no extra repositories needed)
- [x] **Tests: `@MockBean` -> `@MockitoBean`** — `StudentControllerTest` now imports
      `org.springframework.test.context.bean.override.mockito.MockitoBean` (3 fields, not 2:
      `StudentRepository`, `SemesterRepository`, `DatabaseClient`).
- [x] **Boot 4 modular test starters** (the guide's optional step, now required): the
      monolithic `spring-boot-starter-test` no longer ships the autoconfigure slices, so
      `@WebFluxTest`/`@DataR2dbcTest` failed to resolve. Replaced with
      `spring-boot-starter-webflux-test` + `spring-boot-starter-data-r2dbc-test` (test scope),
      which bring starter-test transitively. The slice annotations also **moved packages**:
      `org.springframework.boot.webflux.test.autoconfigure.WebFluxTest` and
      `org.springframework.boot.data.r2dbc.test.autoconfigure.DataR2dbcTest`.
- [x] **Nullability: `org.springframework.lang.NonNull` -> `org.jspecify.annotations.NonNull`**
      in `Student`, `Semester`, `Subject`, `Record`; explicit `org.jspecify:jspecify`
      dependency added (BOM-managed 1.0.1).
- [x] **Fix found by smoke test 1 — quoted identifiers (Spring Data R2DBC 2026.0):** generated
      DML now quotes every identifier (`UPDATE "STUDENTS" SET ... "current_semester_id" = $5`).
      Quoted names are case-sensitive in H2, and `schema.sql`'s unquoted DDL stores
      `CURRENT_SEMESTER_ID` (uppercase) — the lowercase `@Column("current_semester_id")`
      matched nothing (500s on POST record / PUT student / enroll). `Student`'s annotation is
      now `@Column("CURRENT_SEMESTER_ID")`. Phase 1's unquoted generation had hidden this.
- [x] **Fix found by smoke test 2 — Jackson 3 implicit creators x Lombok null checks:**
      Jackson 3 treats Lombok's `@RequiredArgsConstructor`/`@AllArgsConstructor` as an implicit
      properties-based creator (param names come from `-parameters`), so partial bodies
      (enroll sends only `studentId` + `semester`) fed `null` into `@NonNull` fields — and
      Lombok 1.18.48 honors JSpecify `@NonNull` by generating null checks, so enrollment 400'd
      ("Failed to read HTTP message"). Fixed with
      `@JsonAutoDetect(creatorVisibility = JsonAutoDetect.Visibility.NONE)` on all four
      entities: Jackson always uses the default constructor + setters, exactly like Jackson 2.
      Verified in isolation (plain shape reproduces the failure; both this and an explicit
      `@JsonCreator` no-arg ctor fix it; the former keeps Lombok annotations untouched).
      Note: `FAIL_ON_NULL_FOR_PRIMITIVES` is now fail-by-default in Jackson 3, but with
      creator visibility off no null ever reaches a primitive through a creator.
- [x] Jackson 3: no other code changes — only `@JsonInclude` is used and
      `jackson-annotations` keeps `com.fasterxml.jackson.annotation` in Jackson 3. No
      `spring.jackson.*` properties, no custom `ObjectMapper`/converters. If `ObjectMapper`
      work is added later, use `tools.jackson.*` (databind moved); do not reintroduce
      `com.fasterxml.jackson.databind` (verified absent from src).
- [x] Starters: `spring-boot-starter-webflux` and `spring-boot-starter-data-r2dbc` kept their
      names in 4.x. `spring-boot-starter-classic` fallback not needed — the modular classpath
      worked as-is.
- [x] Spring Framework 7 / Spring Data 2026.0: no source breaks beyond the two fixes above —
      `DatabaseClient` usage in `StudentServiceImpl`/`RecordServiceImpl` and
      `ConnectionFactoryInitializer` in `Config.java` compile and run unchanged.
- [x] Clover: bumped 4.4.1 -> 4.5.2 (instrumentation of Java 17 bytecode not re-verified;
      coverage gate unchanged at 30%). *(Superseded post-migration: Clover removed, JaCoCo
      0.8.16 in — see "Post-migration" below.)*

### Verification
- `./mvnw clean install`: BUILD SUCCESS, 6/6 tests (StudentControllerTest 4,
  StudentRepositoryTest 1, SchoolappApplicationTests 1).
- Runtime smoke (fresh H2, seeded via `Config.java` + `DataInitializer`): every README
  endpoint exercised, statuses identical to Phase 1; credit-cap business rule intact;
  `GET /school/student/1` JSON byte-for-byte compatible with Phase 1 output.
- `grep -rn "javax\.\|com.fasterxml.jackson.databind" src` -> no hits.

**Done when:** `./mvnw clean install` green on 4.1.3; app starts; full endpoint smoke passes
identically to the Phase 1 baseline; no `javax`/`com.fasterxml.jackson.databind` imports remain.
All four conditions met.

## Phase 3 — Build and deploy pipeline  ✅ COMPLETE (code side)

- [x] `Dockerfile`: `adoptopenjdk/openjdk11:alpine-jre` (EOL) -> `eclipse-temurin:17-jre-alpine`;
      `EXPOSE 8080` -> `EXPOSE 8989` (matches `server.port`; comment added).
- [x] `buildspec.yml`: `java: corretto11` -> `corretto17`; everything else unchanged
      (`mvn test`, `mvn package spring-boot:build-image`, tag/push to Docker Hub).
- [x] **Verified locally:** `docker build` with the new base image produces a working image —
      container boots and answers `GET /school/student/all` with 200.
      `./mvnw spring-boot:build-image` (Buildpacks) also succeeds on Boot 4.1.3 and produces
      `melg.io/schoolapp:0.0.1`; that container boots and answers GET + POST record with 200.
- [ ] Redeploy to the GCP service: happens automatically once this branch is merged/pushed —
      CodePipeline triggers CodeBuild (corretto17) -> Docker Hub -> manual GCP restart per
      README. Not triggerable from this environment.

**Done when:** CodeBuild pipeline produces and pushes the image; deployed service answers
requests. — build/image paths verified locally; pipeline run pending merge.

## Phase 4 — Verify and document  ✅ COMPLETE (docs side)

- [x] Credit-cap rule, enrollment (`POST /school/student/semester`), and both `DatabaseClient`
      join endpoints re-verified against 4.1.3 in the Phase 2 smoke (200s; 5th record -> 400
      business message; enroll updates `currentSemesterId`).
- [x] `DataInitializer` seeds and `schema.sql` bootstrap behave on H2 2.4: app starts clean,
      seeded students/subjects visible via GETs, record save path (which updates students)
      works. Initializer drop/recreate behavior unchanged.
- [x] `README.md`: stack list now says Spring Boot 4.1 / Java 17; run instructions say port
      8989 (was 8080 — stale even before the migration).
- [x] `AGENTS.md`: intro line updated to Spring Boot 4.1 / Java 17.
- [x] Clover gate re-verified: `clover:setup test clover:aggregate clover:clover` runs clean on
      4.5.2 (instrumented 21 main + 3 test files, report at target/site/clover). Note: the
      AGENTS.md command never invokes `clover:check`, so the 30% `targetPercentage` is advisory
      only — current statement coverage is ~28.8% (pre-existing, unchanged by the migration).
      *(Superseded post-migration: Clover removed, JaCoCo in — see "Post-migration" below.)*
- [x] Final audit (post phase-2/3 commits):
  - **Actuator renames: no-op** — no actuator dependency in the pom and no actuator keys in
    `application.properties`/`application.yml`; nothing renamed to chase.
  - **`StudentDTO`**: zero references anywhere (truly dead code). Its only Jackson import is
    `com.fasterxml.jackson.annotation.JsonInclude`, a package Jackson 3 kept — compiles and
    behaves as before; left in place (deletion is unrelated cleanup).
  - **Startup log audit**: zero deprecation/obsolete/renamed-property warnings on Boot 4.1.3.
    Only WARNs are JDK 25's Netty native-access notices (cosmetic, JDK-version-specific;
    absent on the Java 17 target).
  - **Final full smoke** on the phase-3/4 jar: 17/17 requests with expected statuses
    (credit cap 400 on the 5th record, enroll 200, all CRUD/joins 200/201).
- [ ] Delete or archive `MIGRATION-SPRING-BOOT-4.1.md` once the branch is merged (kept for now).

## Risks and open questions

1. **Servlet → reactive stack flip** (finding 3) is the largest *behavioral* change: 404/400
   handling, error bodies, and any servlet-ism in config change. Controllers already return
   `Flux`/`Mono`, so routes should be transparent — but smoke-test every endpoint, not just
   compile.
2. **H2 1.4 → 2.4** is stricter SQL; `schema.sql` must be validated against 2.4, and any
   H2-console/compat settings revisited.
3. ~~**Clover on Java 17** is unverified; have a removal fallback (Phase 2).~~ Resolved
   post-migration: Clover removed entirely, replaced by JaCoCo 0.8.16 (see below).
4. Pre-existing latent issue, out of scope but worth a ticket: `@Transactional` on reactive
   (`Mono`/`Flux`) service methods is a no-op without a reactive transaction wiring — R2DBC
   writes are currently not transactional.
5. Removed in 4.0 but not used here (verified): actuator probes default-on, Undertow, embedded
   launch scripts, `@SpringBootTest` MockMvc/WebClient/TestRestTemplate beans, Spock, Spring
   Session MongoDB/Hazelcast.
6. If you later retarget to **4.2.0**, re-check the same Phase 2 items; the 4.1 → 4.2 delta is
   typically minor (new features, deprecations), so treat it as a patch-level exercise after
   this migration lands.

## Post-migration: Clover -> JaCoCo

After the Boot 4.1.3 migration landed, OpenClover was replaced with JaCoCo 0.8.16:

- **pom.xml**: `clover-maven-plugin` (+ `clover-maven-plugin.version` property and the dormant
  `clover` profile) removed; `jacoco-maven-plugin` 0.8.16 added (version not BOM-managed by
  Boot 4.1.3, so pinned). Same exclusion scope as Clover had: `model/**` and `config/**`.
  - `prepare-agent` + `report` (bound to `verify`) run on every build — no more separate
    `clover:setup`/`instrument-test`/`aggregate` dance; the report lands at
    `target/site/jacoco` from plain `./mvnw clean install`.
  - `check` bound to `verify`: BUNDLE LINE COVEREDRATIO >= 0.30 — this makes the documented
    30% target *enforced* (Clover's `check` was never wired into the default build). LINE
    counter chosen because branch coverage is ~0% (4 branches total).
- **Coverage**: LINE 33.5% (66/197), INSTRUCTION 32.1% (261/813) — passes the 30% gate with
  ~3.5 points of headroom.
- **Verified**: `./mvnw clean install` green with gate passing; `./mvnw -Pnt clean install`
  (tests skipped) also green — `check` skips gracefully with no execution data.
- **Docs**: AGENTS.md commands/notes and README "Unit Testing" section updated (stale
  `docs/CloverReport.png` reference removed from README).

## Post-migration: 4.1.3 -> 4.2.0  ✅ COMPLETE (2026-12-14)

Landed as a single-line change: parent `4.1.3` -> `4.2.0` in `pom.xml`. Everything else is
BOM-managed; zero source edits were required.

**What 4.2.0 brings** (verified against the 4.2.0 BOM and a clean-instance run):
- Spring Framework **7.1.0** (from 7.0.11), Spring Data BOM **2026.1.0** (from 2026.0.3),
  Reactor BOM **2026.0.0** (from 2025.0.9), H2 **2.5.252** (from 2.4.240), Logback **1.6.6**
  (from 1.5.38), JUnit **6.1.3**, Mockito **5.24**. Kafka 4.4, Kotlin 2.4, OTel 1.68,
  Prometheus client 1.10, GraphQL Java 26.1, json-path 3.0 and htmlunit 5.6 also move, but
  none are used here (BOM-managed, so no pom edits).
- `./mvnw clean install` green on the first try (6/6 tests; the JaCoCo 30% gate still passes).
- Full 21-check smoke on a fresh instance: identical statuses and bodies to 4.1.3 — the
  cap-400 body is still `{"message":"Maximum Allowed Credits Per Student"}`, enroll still
  sets `currentSemesterId`, records 1-4 -> 200, 5th -> 400, all GET/POST/PUT/DELETE as before.
- Startup-log audit: 0 deprecation/obsolete/no-longer notices. The only WARNs are the JDK 25
  Netty native-access notices and Framework's advisory "Return value ... will be ignored
  since @ResponseStatus 'reason' attribute is set" (RecordController's credit-cap handler,
  which returns a Map while declaring `reason`). The latter predates 4.2 — it also fires on
  Framework 7.0.11 — and is cosmetic: the Map body is still written. Left as-is for parity.
- Release-notes item #52806 (reactive web servers no longer use forwarded headers on a cloud
  platform) is a no-op here: no `Forwarded`/`RemoteAddress`/`X-Forward-*` usage in `src/`.

**Gotcha that cost a debugging cycle:** a stale `java -jar` instance from the previous phase
kept holding port 8989 (its earlier `kill` had missed), so two early smoke runs silently
exercised the *old* jar while the new one sat unused. After a version bump, confirm the
serving process is the new one before trusting results — e.g.
`ps -o lstart= -p $(pgrep -f 'java -jar target/schoolapp.jar')` — and make sure the port is
actually free when a "port already in use" appears.
