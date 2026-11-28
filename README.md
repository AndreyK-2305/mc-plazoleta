# Plazoleta Microservice

`mc-plazoleta` is the food court microservice for the Pragma Power-Up backend challenge. The Gradle project and Spring Boot application are named `ms-plazoleta`.

This phase establishes the application, the MySQL connection, and the test infrastructure. Restaurant business functionality, business endpoints, database migrations, and communication with the users microservice are not implemented yet.

## Technology

| Component | Version |
| --- | --- |
| Java | 21 |
| Spring Boot Web, Validation, Data JPA, and DevTools | 3.5.14 |
| Gradle Wrapper | 8.14.3 |
| Spring Dependency Management | 1.1.7 |
| MySQL | 8.4 |
| MapStruct | 1.6.3 |
| Lombok MapStruct Binding | 0.2.0 |
| Springdoc OpenAPI WebMVC UI | 2.8.17 |
| JaCoCo | 0.8.13 |

Spring Boot manages the versions of MySQL Connector/J, Lombok, JUnit, Mockito, and Testcontainers.

## Architecture

The base package is `com.pragma.plazoleta`. The hexagonal architecture keeps business rules and ports in `domain`, request orchestration and mapping in `application`, and REST, persistence, documentation, and exception handling in `infrastructure`. The domain depends only on Java. Packages are introduced as their components are implemented.

## Local setup

Install JDK 21 and Docker with the Compose plugin. Start Docker and open PowerShell in the project root. The Gradle Wrapper provides Gradle.

Copy the environment template if you do not already have a local `.env` file.

```powershell
Copy-Item .env.example .env
```

Set `DB_PASSWORD` and `DB_ROOT_PASSWORD` in `.env` to separate development passwords. The file is ignored by Git. Clear any database passwords inherited from another project before starting Compose.

```powershell
Remove-Item Env:DB_PASSWORD,Env:DB_ROOT_PASSWORD -ErrorAction SilentlyContinue
docker compose up -d
docker compose ps
```

MySQL listens on `127.0.0.1:3307` and uses the `plazoleta_db` database, the `plazoleta_app` user, and a dedicated persistent volume. Wait for the container to report `healthy`.

## Run the application

From the same PowerShell session, load the application password resolved by Compose from `.env`, then start Spring Boot.

```powershell
$composeConfig = docker compose config --format json | ConvertFrom-Json
$env:DB_PASSWORD = $composeConfig.services.mysql.environment.MYSQL_PASSWORD
Remove-Variable composeConfig
.\gradlew.bat bootRun
```

The application listens on port `8085`. Spring Boot reads `DB_PASSWORD` from the process environment. To use a different database, set `DB_URL` and `DB_USERNAME` in that environment.

- Swagger UI at [localhost:8085/swagger-ui/index.html](http://localhost:8085/swagger-ui/index.html)
- OpenAPI JSON at [localhost:8085/v3/api-docs](http://localhost:8085/v3/api-docs)

## Run tests and view coverage

```powershell
.\gradlew.bat clean test jacocoTestReport
```

The integration test starts a separate MySQL 8.4 container through Testcontainers and Spring Boot `@ServiceConnection`. It requires a running Docker engine and uses its own database connection details. Mockito is loaded as a Java agent.

The `test` task also generates these JaCoCo reports automatically:

- HTML at `build/reports/jacoco/test/html/index.html`
- XML at `build/reports/jacoco/test/jacocoTestReport.xml`

No coverage threshold is enforced in this phase.

