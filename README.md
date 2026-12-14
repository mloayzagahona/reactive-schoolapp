# Reactive School API APP

It's a reactive Spring Boot App.

It uses:
 - Spring Boot 4.2.0 (Spring Framework 7.1.0)
 - Spring Web Flux
 - Spring Data R2DBC
 - Java 17.
 - H2 Embeded DB

# Endpoints

## Student Controller

- fetchAllStudents: GET /school/student/all → 200, array of students
- fetchStudentById: GET /school/student/{id} → 200, one student (empty body when not found)
- listSubjectsPerStudentPerSemester: GET /school/student/{studentId}/subjects/semester/{semesterId} → 200, array of enrolled subjects with grade
- saveStudent: POST /school/student → 201, the created student
- updateStudent: PUT /school/student → 200 (updates name/nationality only)
- enrollStudentToSemester: POST  /school/student/semester → 200, empty body (sets the student's `currentSemesterId`)

## Record Controller

- fetchAllRecords: GET /school/record/all → 200, array of records
- saveRecord: POST /school/record → 200, the saved record; 400 when the student would exceed `student.credits.total.max` credits for the semester
- findEnrolledStudentsPerSubjectPerSemester: GET /school/record/{subjectId}/semester/{semesterId}/students → 200, array of students
- updateRecord: PUT /school/record → 200
- deleteRecord: DELETE /school/record → 200; empty body when nothing matches

## Semester Controller

- fetchAllSemesters: GET /school/semester/all → 200
- saveSemeter: POST /school/semester → 200
- updateSemester: PUT /school/semester → 200 (falls back to create when `semesterId` is null)

## Subject Controller

- fetchAllSubjetcs: GET /school/subject/all → 200
- saveSubject: POST /school/subject → 200
- updateSubject: PUT /school/subject → 200

# Request examples

```bash
# Enroll a student to a semester (body: studentId + semester)
curl -X POST http://localhost:8989/school/student/semester \
  -H 'Content-Type: application/json' \
  -d '{"studentId":2,"semester":{"semesterId":1}}'

# Save a record; a 5th subject for the same student/semester hits the 20-credit cap → 400
curl -X POST http://localhost:8989/school/record \
  -H 'Content-Type: application/json' \
  -d '{"studentId":1,"subjectId":5,"semesterId":1,"grade":"A"}'

# Delete a record
curl -X DELETE http://localhost:8989/school/record \
  -H 'Content-Type: application/json' \
  -d '{"recordId":1,"studentId":1,"semesterId":1}'
```

# ER Model

- The Record entity stores the subject information per semester and per student
- The Student entity stores the student information. Also it stores the current enrolled semester.

![](docs/school_er.jpg?raw=true)

# Unit Testing

The coverage tool is JaCoCo.

Tests live in `src/test/java` (6 tests: 4 controller tests with `WebTestClient` + `@MockitoBean` mocks,
1 repository test with a real H2 table, 1 context-load test) and run under the `test` profile
(`src/test/resources/application.properties`).

The report is generated automatically as part of the build
(`mvn clean install` or `mvn clean verify`) and can be found at: target/site/jacoco

A 30% line-coverage gate is enforced at the `verify` phase; `model/` and `config/`
packages are excluded from the calculation.

# Running the App

To run the application execute the following maven command by skiping the unit testing.

```
./mvnw -Pnt spring-boot:run
```

To run the the application in debug mode run the following maven command

```
./mvnw -P nt,debug spring-boot:run
```
or

```
./mvnw -Ddebug=true spring-boot:run
```

The app will start in the port 8989. To port for debuging is 7008.

# Migration

The app was migrated from Spring Boot 2.4.3 → 3.5.16 → 4.1.3 → 4.2.0. `MIGRATION-SPRING-BOOT-4.1.md`
records each phase: what changed in `pom.xml`, the smoke-test results, and the gotchas
(`currentSemesterId` String→Long, uppercase `@Column`, Jackson 3 `@JsonAutoDetect` creators,
test-slicing packages, JaCoCo replacing Clover).

# CI/CD

  The process includes 3 tools:

   ## AWS Pipeline

   The Pipelines is configured to listen any change (new commit) in the git repo to start the process. The process only includes AWS CodeBuild

   ![](docs/AWS_CodePipeline.jpg?raw=true)

   ## AWS CodeBuild

   The AWS CodeBuild is using the buildspec.yml file where
    - Run the Unit Testing (`mvn test`)
    - Build the Application (`mvn package spring-boot:build-image`)
    - Build the Docker container image
    - Deploy the the docker image to the Docker Hub repo - https://hub.docker.com/repository/docker/mloayzagahona/reactive-schoolapp

  ![](docs/AWS_CodeBuild.jpg?raw=true)


  ## Manual Deployment to GCP Kubernetes

  Once there is a new docker image deployed to the Docker Hub, we can restart the service

  - There is a secret who allow us to retrieve the docker image from an external docker registry.
  - There is services who control the deployment of the docker container

  ![](docs/GCP_Kubernetes.jpg?raw=true)

   The services is running in this URL:

   http://35.192.82.242:8080


## Things to improve

- Add R2BDC Pool Connection (to improve the connection to the DB)
- Increase  the unit coverage to 80% and stop the building when the coverage is less than 80%
- Add Spring Security to protect the access by roles
- Add JMeter test to perform a stress and load test.
- Automate the deployments to Kubernetes