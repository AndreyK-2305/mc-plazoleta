# Plazoleta Microservice

`mc-plazoleta` is the food court microservice for the Pragma Power-Up backend challenge. The Gradle project and Spring Boot application are named `ms-plazoleta`.

Plazoleta authenticates requests with RS256 bearer tokens issued by the users service. Administrators create restaurants, and owners create and update dishes in their own restaurants.

## Technology

| Component | Version |
| --- | --- |
| Java | 21 |
| Spring Boot Web, Validation, Data JPA, and DevTools | 3.5.14 |
| Gradle Wrapper | 8.14.3 |
| Spring Dependency Management | 1.1.7 |
| Spring Cloud | 2025.0.3 |
| Spring Cloud OpenFeign | 4.3.3 |
| MySQL | 8.4 |
| Flyway with MySQL support | 11.7.2 |
| MapStruct | 1.6.3 |
| Lombok MapStruct Binding | 0.2.0 |
| Springdoc OpenAPI WebMVC UI | 2.8.17 |
| JaCoCo | 0.8.13 |

Spring Boot manages the versions of Flyway, MySQL Connector/J, Lombok, JUnit, Mockito, and Testcontainers.

## Architecture

The base package is `com.pragma.plazoleta`. The hexagonal architecture keeps business rules and ports in `domain`, request orchestration and mapping in `application`, and REST, JPA, Feign, documentation, and exception handling in `infrastructure`. The domain depends only on Java.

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

### Configure the public RSA key

From the Plazoleta project root, copy the public verification key from the users service. The local .keys directory is ignored by Git. The users service keeps the signing key.

```powershell
New-Item -ItemType Directory -Path .keys -Force | Out-Null
Copy-Item -LiteralPath '..\ms-usuarios\.keys\public.pem' -Destination '.keys\public.pem'
```

| Environment variable | Purpose |
| --- | --- |
| `JWT_PUBLIC_KEY` | Public key resource. Defaults to `file:./.keys/public.pem`. |
| `USERS_SERVICE_URL` | Users service base URL. Defaults to `http://localhost:8084`. |
| `INTERNAL_SERVICE_TOKEN` | Shared credential for the dedicated employee client. Use the same value as the users service. Employee provisioning fails closed while this value is empty. |
| `DB_PASSWORD`, `DB_ROOT_PASSWORD` | Application password and MySQL initialization password. |
| `DB_URL`, `DB_USERNAME` | Optional database URL and username overrides. |

The token must use RS256, issuer `mc-users`, audience `food-court`, an expiration, a supported `role`, and a positive `Long` user ID in `sub`. Spring Security applies its default clock-skew tolerance.

## Run the application

From the same PowerShell session, load the application password resolved by Compose from `.env`, then start Spring Boot.

```powershell
$composeConfig = docker compose config --format json | ConvertFrom-Json
$env:DB_PASSWORD = $composeConfig.services.mysql.environment.MYSQL_PASSWORD
Remove-Variable composeConfig
$env:USERS_SERVICE_URL = 'http://localhost:8084'
$env:JWT_PUBLIC_KEY = 'file:./.keys/public.pem'
.\gradlew.bat bootRun

$env:DELIVERY_PIN_HMAC_KEY = ((Get-Content .env |
    Where-Object { $_ -match '^DELIVERY_PIN_HMAC_KEY=' }) `
    -replace '^DELIVERY_PIN_HMAC_KEY=', '')

$env:DELIVERY_PIN_ENCRYPTION_KEY = ((Get-Content .env |
    Where-Object { $_ -match '^DELIVERY_PIN_ENCRYPTION_KEY=' }) `
    -replace '^DELIVERY_PIN_ENCRYPTION_KEY=', '')
```

The application listens on port `8085`. Spring Boot reads `DB_PASSWORD` from the process environment. To use a different database, set `DB_URL` and `DB_USERNAME` in that environment.

On an empty schema, startup runs Flyway migrations `V1` through `V6`, then Hibernate validates the result. Point the application at an empty development schema for a fresh local installation. Keep a legacy schema intact if you need its data.

Restaurant creation requires the users service. Set `USERS_SERVICE_URL` to its base URL if it differs from the default, `http://localhost:8084`. Plazoleta calls `GET /users/{id}/role` with a 3-second connection timeout and a 5-second read timeout. The users client disables redirects and uses Spring Cloud OpenFeign's default retry policy, which performs no Feign retries.

- Swagger UI at [localhost:8085/swagger-ui/index.html](http://localhost:8085/swagger-ui/index.html)
- OpenAPI JSON at [localhost:8085/v3/api-docs](http://localhost:8085/v3/api-docs)

## Authentication and permissions

Obtain a token from the users service at `POST /auth/login`. In Swagger UI, choose **Authorize**, paste the token in the `bearerAuth` field, then submit your request. Direct HTTP clients use `Authorization: Bearer <token>`.

| Endpoint | ADMIN | OWNER | EMPLOYEE | CUSTOMER | Anonymous |
| --- | --- | --- | --- | --- | --- |
| `POST /restaurants` | Allowed | 403 | 403 | 403 | 401 |
| `GET /restaurants` | 403 | 403 | 403 | Allowed | 401 |
| `GET /restaurants/{restaurantId}/dishes` | 403 | 403 | 403 | Allowed | 401 |
| `POST /restaurants/{restaurantId}/employees` | 403 | Own restaurant | 403 | 403 | 401 |
| `POST /dishes` | 403 | Own restaurant | 403 | 403 | 401 |
| `PATCH /dishes/{id}` | 403 | Own restaurant | 403 | 403 | 401 |
| `PATCH /dishes/{id}/status` | 403 | Own restaurant | 403 | 403 | 401 |
| `POST /orders` | 403 | 403 | 403 | Allowed | 401 |
| `GET /orders` | 403 | 403 | Allowed for associated restaurant | 403 | 401 |
| `PATCH /orders/{orderId}/assign` | 403 | 403 | Allowed for associated restaurant | 403 | 401 |

The application is stateless. Swagger UI and the OpenAPI document are public. Other routes are denied unless explicitly permitted. Missing or invalid tokens receive 401. An authenticated user without the required role or restaurant ownership receives 403.

CSRF protection is disabled because protected routes authenticate exclusively with JWTs explicitly supplied in the `Authorization` header. The API has no cookie, session, or HTTP Basic authentication, so a cross-site browser request cannot authenticate with credentials attached automatically by the browser.

Restaurant creation forwards the original authenticated administrator bearer token to `GET /users/{id}/role` through the dedicated `users-service` Feign client. Feign logging is disabled for this client. A remote 401 or 403 remains a 502 upstream response error.

## Create a restaurant

Send `POST /restaurants` with `Content-Type: application/json` and a body like the following. Use the ID of an existing user with the `OWNER` role.

```json
{
  "name": "Restaurant 24",
  "nit": "000900123456",
  "address": "Main Street 123",
  "phoneNumber": "+573000000000",
  "logoUrl": "https://example.com/logo.png",
  "ownerId": 1
}
```

| Status | Meaning |
| --- | --- |
| `201 Created` | The restaurant was saved. The response body is empty. |
| `400 Bad Request` | Invalid request fields, a digits-only restaurant name, or a user without the `OWNER` role. |
| `401 Unauthorized` | The bearer token is missing or invalid. |
| `403 Forbidden` | The authenticated user lacks the required permission. |
| `404 Not Found` | The users service reported that the owner does not exist. |
| `409 Conflict` | A restaurant already has this NIT. |
| `502 Bad Gateway` | The users service returned an unexpected status or an invalid response body. |
| `503 Service Unavailable` | The connection to the users service failed or timed out. |

Errors in this table have a `message` field. Request validation errors also include field-specific details in `errors`.

### MySQL storage

The `restaurants` table has a generated `BIGINT` primary key and a required `BIGINT` `owner_id` that references the users service by ID. All string columns are required.

| Columns | Storage and limits |
| --- | --- |
| `name`, `address` | `VARCHAR(255)` each. |
| `nit` | ASCII `VARCHAR(255)` with a unique index on the full value. Leading zeros are preserved. |
| `logo_url` | `VARCHAR(2048)`. |
| `phone_number` | `VARCHAR(13)`. An initial `+` counts toward the 13-character limit. |

The `uk_restaurants_nit` unique index covers the full NIT. The application checks for duplicates before looking up the user, and MySQL enforces uniqueness at insert time if requests race. The adapter uses `saveAndFlush` and translates MySQL duplicate-key error 1062 for this named constraint to HTTP 409 through the REST exception handler.

## List restaurants

Send `GET /restaurants?page=0&size=2` with a CUSTOMER bearer token. Omitting the parameters requests `GET /restaurants?page=0&size=10`.

| Parameter | Default | Allowed values |
| --- | --- | --- |
| `page` | 0 | Zero-based integer, 0 or greater |
| `size` | 10 | Integer from 1 to 100 |

MySQL selects only the ID, name and logo and applies pagination and ascending order by name, then by ID. The ordering is fixed. It follows the existing collation of the `restaurants.name` column. For example, with `utf8mb4_0900_ai_ci` case and accents do not distinguish names for sorting, so `arbol` and `ÁRBOL` are ordered by ID. The endpoint uses the role in the validated JWT.

```json
{
  "content": [
    {"id": 1, "name": "Arepas del Valle", "logoUrl": "https://example.com/arepas.png"},
    {"id": 5, "name": "Bambu", "logoUrl": "https://example.com/bambu.png"}
  ],
  "page": 0,
  "size": 2,
  "totalElements": 12,
  "totalPages": 6
}
```

`page` and `size` echo the requested page and capacity. `totalElements` is the catalog size and `totalPages` depends on the requested capacity. An empty catalog or a page beyond the end returns `content: []` with the corresponding metadata.

| Status | Meaning |
| --- | --- |
| `200 OK` | Page returned, including empty pages. |
| `400 Bad Request` | A pagination parameter is invalid. |
| `401 Unauthorized` | The bearer token is missing or invalid. |
| `403 Forbidden` | The caller lacks CUSTOMER. |

## List dishes for a restaurant

Send `GET /restaurants/{restaurantId}/dishes` with `Authorization: Bearer <token>` for a CUSTOMER. The results include only active dishes from that restaurant, ordered by ID ascending. Supply `categoryId` to restrict the results to an existing category.

| Parameter | Location | Default | Allowed values |
| --- | --- | --- | --- |
| `restaurantId` | Path | Required | ID of an existing restaurant |
| `categoryId` | Query | All categories | ID of an existing category |
| `page` | Query | 0 | Zero-based integer from 0 to 2,147,483,647 |
| `size` | Query | 10 | Integer from 1 to 100 |

For example, `GET /restaurants/1/dishes` returns the first page across all categories. `GET /restaurants/1/dishes?categoryId=2&page=0&size=10` returns the first page for category `2`.

```json
{
  "content": [
    {
      "id": 7,
      "name": "Hamburger",
      "price": 15000,
      "description": "Classic hamburger",
      "imageUrl": "https://example.com/hamburger.png",
      "categoryId": 2
    }
  ],
  "page": 0,
  "size": 10,
  "totalElements": 1,
  "totalPages": 1
}
```

`totalElements` counts all dishes matching the filters and `totalPages` uses the requested size. A page past the end returns HTTP 200 with `content: []` and the same filtered totals. If no dishes match, both totals are zero.

| Status | Meaning |
| --- | --- |
| `200 OK` | Page returned, including empty pages. |
| `400 Bad Request` | Invalid pagination or a parameter cannot be parsed as an integer. |
| `401 Unauthorized` | The bearer token is missing or invalid. |
| `403 Forbidden` | The caller lacks CUSTOMER. |
| `404 Not Found` | The restaurant or the supplied category does not exist. |

## Create a dish

Send `POST /dishes` with `Content-Type: application/json`. Use the IDs of a restaurant and a category that already exist in Plazoleta.

```json
{
  "name": "Hamburger",
  "price": 15000,
  "description": "Classic hamburger",
  "imageUrl": "https://example.com/hamburger.png",
  "restaurantId": 1,
  "categoryId": 1
}
```

The price must be a positive 32-bit JSON integer. Decimal values, exponent notation, and quoted numbers are rejected. The name, description, and image URL are required and limited to 255, 1000, and 2048 characters, respectively. Plazoleta assigns the dish ID and creates every dish as active. Plazoleta checks the restaurant against the owner ID in the validated token.

| Status | Meaning |
| --- | --- |
| `201 Created` | The dish was saved. The response body is empty. |
| `400 Bad Request` | The request body, a required field, or the price is invalid. |
| `401 Unauthorized` | The bearer token is missing or invalid. |
| `403 Forbidden` | The authenticated user lacks the required permission. |
| `404 Not Found` | The restaurant or category does not exist. |

Errors include a `message` field. Bean Validation errors also include field-specific details in `errors`.

### Categories and table relationships

On startup, Plazoleta adds missing catalog entries by name and preserves existing entries.

| Category | Description |
| --- | --- |
| `FAST_FOOD` | Fast food dishes |
| `MAIN_COURSE` | Main course dishes |
| `DRINKS` | Beverages |
| `DESSERTS` | Sweet dishes |
| `STARTERS` | Appetizers |

`dishes.restaurant_id` references `restaurants.id` and `dishes.category_id` references `categories.id`. Both foreign keys are required. Each dish belongs to one restaurant and one category. Dish persistence uses existing parent rows, and deleting a dish leaves those rows in place.

## Update a dish

Send `PATCH /dishes/{id}` with `Content-Type: application/json` and the ID of an existing dish. You can update the price, the description, or both.

```json
{
  "price": 18000,
  "description": "Served with fries"
}
```

This request updates only the price.

```json
{
  "price": 18000
}
```

This request updates only the description.

```json
{
  "description": "Served with fries"
}
```

Include at least one of `price` and `description`. Omitted fields keep their stored values. Explicit `null` is invalid for either field. The price must be a positive 32-bit JSON integer. The description must be a non-blank string of at most 1000 characters. The server ignores other fields in the request. Plazoleta checks ownership against the restaurant of the stored dish.

| Status | Meaning |
| --- | --- |
| `204 No Content` | The dish was updated. The response body is empty. |
| `400 Bad Request` | The request body or one of the update fields is invalid, or both update fields are absent. |
| `401 Unauthorized` | The bearer token is missing or invalid. |
| `403 Forbidden` | The authenticated user lacks the required permission. |
| `404 Not Found` | The dish does not exist. |

## Provision a restaurant employee

Send `POST /restaurants/{restaurantId}/employees` with an OWNER bearer token, `Content-Type: application/json`, and a UUID in the `Idempotency-Key` header. Generate the key once per operation with `[guid]::NewGuid().ToString()` in PowerShell. Reuse it with the same restaurant and request data on every retry.

```json
{
  "name": "Carlos",
  "lastName": "Perez",
  "documentNumber": "1092000000",
  "phoneNumber": "+573000000000",
  "email": "employee@example.com",
  "roleId": 3,
  "password": "<employee-password>"
}
```

Use the current role ID for EMPLOYEE from the users service. The example value is illustrative. The document number must contain only digits and the phone number allows an initial `+` within its 13-character limit. The password is limited to 72 UTF-8 bytes. The user ID used for the ownership check comes from the validated JWT.

| Status | Meaning |
| --- | --- |
| `201 Created` | The employee is associated and active. The response is `{"employeeId":10}`. A successful retry returns the same ID. |
| `400 Bad Request` | Invalid UUID, request data, or EMPLOYEE role ID. |
| `401 Unauthorized` | Missing or invalid bearer token. |
| `403 Forbidden` | The caller lacks OWNER or does not own the restaurant. |
| `404 Not Found` | The restaurant does not exist. |
| `409 Conflict` | Duplicate email, conflicting request for the same UUID, or an existing association to another restaurant. |
| `502 Bad Gateway` | Unexpected response or rejection of the internal credentials by Users. |
| `503 Service Unavailable` | The users service is unreachable or timed out. |

Plazoleta checks ownership before contacting Users. It asks Users to create or recover a disabled employee, commits the association locally, and then requests activation. The dedicated Feign client forwards the original bearer, operation UUID, and configured `X-Service-Token`. Its request logging and redirects are disabled. Restaurant role lookup retains its separate bearer relay.

The `restaurant_employees` table contains an auto-generated `id`, a required `restaurant_id` foreign key to `restaurants`, and a required unique `employee_id`. The employee ID refers to Users. The table stores association identifiers only. The local write serializes concurrent association attempts, accepts a repeat for the same restaurant, and rejects attempts to move an employee to another restaurant.

If the local association fails after remote creation, the employee remains disabled. If activation fails after the local commit, the association stays in place. Retry the original UUID and payload to recover the same employee and finish provisioning. A timeout can leave the remote outcome unknown, so preserve the operation UUID and avoid creating a replacement account.

### Verify with both real services

1. Apply the Users HU 06 schema following its README and start both services. Configure the same `INTERNAL_SERVICE_TOKEN` in both processes and use the Users public RSA key in Plazoleta. Keep the credential in the local environment or secret store.
2. Sign in to Users as the owner of an existing restaurant and authorize in Plazoleta Swagger with that bearer token. Resolve the installed EMPLOYEE role ID in Users.
3. Submit the employee request on that restaurant with a new UUID, then repeat the same request with the original UUID. Check that both return 201 with the same employee ID and that the employee can sign in to Users after activation.

## Enable or disable a dish

Send `PATCH /dishes/{id}/status` with an OWNER bearer token and `Content-Type: application/json`. Plazoleta checks ownership using the restaurant of the stored dish and the user ID from the validated token.

Disable a dish with this request body.

```json
{"active": false}
```

Enable a dish with this request body.

```json
{"active": true}
```

The body must contain only `active` as a JSON boolean. Repeating the same request keeps the requested state and returns 204. Use `PATCH /dishes/{id}` to edit price or description. Both operations lock the same dish row during their transactions and persist their own changed attributes.

| Status | Meaning |
| --- | --- |
| `204 No Content` | The requested state is set. The response body is empty. |
| `400 Bad Request` | The body is invalid, `active` is missing or is not a boolean, or an extra field is supplied. |
| `401 Unauthorized` | The bearer token is missing or invalid. |
| `403 Forbidden` | The caller lacks OWNER or does not own the restaurant. |
| `404 Not Found` | The dish does not exist. |

## Create an order

Send `POST /orders` with `Content-Type: application/json` and a CUSTOMER JWT in `Authorization: Bearer <token>`. Plazoleta takes the customer ID from the validated token's subject. Use the ID of an existing restaurant and distinct active dishes from that restaurant.

```json
{
  "restaurantId": 1,
  "items": [
    {"dishId": 5, "quantity": 2},
    {"dishId": 8, "quantity": 1}
  ]
}
```

`restaurantId` and `dishId` must be positive 64-bit JSON integers. `quantity` must be a positive 32-bit JSON integer. `items` must be a non-empty array of non-null items. Additional fields and duplicate dish IDs are rejected. Put the full quantity for each dish on a single line.

A successful response returns `201 Created` with the committed order ID.

```json
{"orderId": 1}
```

| Status | Meaning |
| --- | --- |
| `201 Created` | The order, items, and initial event committed. The order starts in `PENDING`. |
| `400 Bad Request` | Invalid JSON or fields, duplicate dishes, or a dish from another restaurant. |
| `401 Unauthorized` | The bearer token is missing or invalid, including expired tokens. |
| `403 Forbidden` | The caller lacks the CUSTOMER role. |
| `404 Not Found` | A restaurant or dish does not exist. |
| `409 Conflict` | A dish is inactive or the customer already has an active order in any restaurant. |

Validation errors contain `message` and field-level `errors` when Bean Validation applies. A new order is allowed after the previous order reaches `CANCELLED` or `DELIVERED`. The initial event is recorded in the outbox as part of the same commit.

## List orders by status

Send `GET /orders?status=PENDING&page=0&size=10` with an EMPLOYEE JWT in `Authorization: Bearer <token>`. Plazoleta resolves the restaurant from the employee's stored association. The result includes unassigned orders and orders assigned to other employees of that restaurant. Only `status`, `page`, and `size` are bound as query parameters.

| Parameter | Default | Allowed values |
| --- | --- | --- |
| `status` | Required | `PENDING`, `IN_PREPARATION`, `READY`, `DELIVERED`, `CANCELLED`. The value is case-sensitive. |
| `page` | 0 | Integer from 0 to 2,147,483,647 |
| `size` | 10 | Integer from 1 to 100 |

```json
{
  "content": [
    {
      "id": 12,
      "customerId": 61,
      "restaurantId": 4,
      "employeeId": null,
      "createdAt": "2026-11-29T12:30:00.123456Z",
      "status": "PENDING",
      "items": [{"dishId": 5, "quantity": 2}, {"dishId": 8, "quantity": 1}]
    }
  ],
  "page": 0,
  "size": 10,
  "totalElements": 1,
  "totalPages": 1
}
```

Totals cover only the associated restaurant and selected status. Orders are sorted by `createdAt` and then `id`, ascending. MySQL pages the order headers first, then loads the items for the entire page ordered by `dishId`. Items are included even if their dish has since been disabled. Association lookup, pagination, and item retrieval share a read-only repeatable-read transaction.

| Status | Meaning |
| --- | --- |
| `200 OK` | Page returned. A page past the end has `content: []` and retains the filtered totals. |
| `400 Bad Request` | The status is missing or invalid, or the pagination parameters are invalid. |
| `401 Unauthorized` | The bearer token is missing or invalid. |
| `403 Forbidden` | The caller lacks EMPLOYEE or has no restaurant association. |

## Assign an order

Send `PATCH /orders/12/assign` with an EMPLOYEE bearer token and no body. The employee must be associated with the order's restaurant. A pending order without an assigned employee is assigned to the authenticated employee and moves to `IN_PREPARATION`.

The transaction holds a pessimistic lock on the order and commits the assignment and its outbox event together. Concurrent assignments cannot overwrite the winner. Assignment itself does not trigger SMS delivery.
The notification is registered when the order moves to READY.
Event publication remains pending..

| Status | Meaning |
| --- | --- |
| `204 No Content` | Assignment completed. |
| `400 Bad Request` | The order ID is invalid. |
| `401 Unauthorized` | The bearer token is missing or invalid. |
| `403 Forbidden` | The caller lacks EMPLOYEE or a restaurant association. |
| `404 Not Found` | The order does not exist in the employee's restaurant. |
| `409 Conflict` | The order is not pending or already has an employee. |

## Order persistence

`orders` references the local restaurant and stores customer and employee IDs as references to Users. `order_items` references the order and the dish, requires a positive quantity, and permits each dish once per order. Orders and events store UTC instants in `DATETIME(6)`. The mapper truncates the creation instant to microseconds once and the outbox record reuses it.

The order starts in `PENDING` with no employee. `PENDING`, `IN_PREPARATION`, and `READY` are active. MySQL generates `active_customer_id` from the customer ID in those states. The unique index on that column enforces one active order per customer across restaurants and application instances. `CANCELLED` and `DELIVERED` produce `NULL`, so multiple historical orders can coexist.

The Spring `IOrderServicePort` proxy starts the transaction before the active-order check and commits after persisting the order, items, and initial event. The order reads its dishes in one query ordered by ID with a pessimistic write lock. The locks are held until commit or rollback. An owner can disable a dish after the order commits, and the confirmed order keeps that dish. Public catalog queries continue to use their existing read path.

`order_outbox` stores one initial event for each successful creation, with a UUID, `previous_status` and `published_at` set to `NULL`, and `new_status` set to `PENDING`. The pending index begins with `published_at`. The event is committed with the order. Event delivery remains pending.

### Flyway migration and production baseline

- `V1__plazoleta_schema.sql`: Initial restaurant schema.
- `V2__orders_schema.sql`: Orders and order items.
- `V3__order_outbox.sql`: Transactional order outbox.
- `V4__order_delivery_pin_and_notifications.sql`: Delivery PIN
  verifier and durable SMS notifications.
- `V5__delivery_pin_attempts.sql`: Failed PIN attempts and
  temporary lock expiration.
- `V6__cancelled_notification_status.sql`: Cancelled
  notification status.

The application uses `ddl-auto: validate` and Flyway's
automatic baseline is disabled.
For a populated HU 10 production schema without `flyway_schema_history`, stop writers, take a verified backup, and use a restore of that backup to rehearse the migration. Compare `SHOW CREATE TABLE` for `restaurants`, `categories`, `dishes`, and `restaurant_employees` against V1, including column types, foreign keys, indexes, and collations. Proceed only if the schemas match. Use a migration account and load `FLYWAY_URL`, `FLYWAY_USER`, and `FLYWAY_PASSWORD` from the deployment environment. From the project root, run Flyway CLI 11.7.2 with MySQL support.

```powershell
flyway '-locations=filesystem:src/main/resources/db/migration' '-baselineVersion=1' baseline
flyway '-locations=filesystem:src/main/resources/db/migration' migrate
flyway '-locations=filesystem:src/main/resources/db/migration' validate
```

Verify that the history shows version 1 as `BASELINE` and versions 2, 3 and 4 as successful SQL migrations. Check that the legacy tables and their data were preserved before resuming writers. A fresh empty schema uses `migrate` directly and applies V1 as SQL.F

## Run tests and view coverage

```powershell
.\gradlew.bat clean test jacocoTestReport
.\gradlew.bat bootJar
```

Integration tests require a running Docker engine. They use MySQL 8.4 containers with Spring Boot `@ServiceConnection`. The restaurant integration suite routes the real Feign client to a JDK HTTP server on a dynamic loopback port, resets restaurant data between cases, and verifies duplicate handling, paginated projections, collation order and the fixed sort. The dish integration suite uses MockMvc and a separate MySQL container to verify the catalog, database schema and foreign keys, and dish creation, partial updates and status changes. Both suites use the real Spring Security filters and JWT decoder with RSA keys generated in memory for tests. They run independently of the development MySQL instance and the real users service. The tests cover the HTTP contract with a simulated users service. The employee suite also verifies the committed association from a separate database connection during activation and exercises recovery from local and remote failures. Deployment with both live services and the deployed key remains a separate verification. Mockito is loaded as a Java agent. The order-ready test suite covers domain transitions, delivery PIN generation, HMAC and AES-GCM operations, HTTP contracts, internal credential isolation, notification processing, retry scheduling, lease recovery, concurrent claims, stale lease protection, and transactional rollback. MySQL integration tests verify the atomic persistence of the READY transition, outbox event, and notification record. Local HTTP servers exercise the real Feign clients without contacting external services. Test credentials and cryptographic keys are isolated from deployment secrets. No real SMS messages are sent during automated tests.

The `test` task also generates these JaCoCo reports automatically:

- HTML at `build/reports/jacoco/test/html/index.html`
- XML at `build/reports/jacoco/test/jacocoTestReport.xml`

No coverage threshold is enforced in this phase.

## Mark an order as ready

Send `PATCH /orders/12/ready` with an EMPLOYEE bearer token and no request body.

The employee must belong to the order's restaurant and be assigned to the order. Only orders in `IN_PREPARATION` can transition to `READY`.

| Status | Meaning |
| --- | --- |
| `204 No Content` | The order is ready and its notification has been queued. |
| `400 Bad Request` | The order ID is invalid. |
| `401 Unauthorized` | The bearer token is missing or invalid. |
| `403 Forbidden` | The caller lacks EMPLOYEE, has no restaurant association, or is not assigned to the order. |
| `404 Not Found` | The order does not exist in the employee's restaurant. |
| `409 Conflict` | The order is not in preparation. |

The transition acquires a pessimistic lock and atomically commits the order status, the delivery PIN verifier, the order outbox event, and the notification record.

A repeated or concurrent ready request cannot replace the existing PIN or create an additional notification.

The order remains active until it reaches a terminal status.

### Deliver an order

PATCH /orders/{orderId}/deliver

Requires an authenticated user with the EMPLOYEE role.

Request body:

{
"pin": "038192"
}

The order must belong to the employee's restaurant,
be assigned to the authenticated employee and be READY.

The delivery PIN is verified using HMAC-SHA256 and
constant-time comparison.

Five consecutive failed attempts trigger a temporary
five-minute lock.

Successful delivery atomically:

- Changes the order status from READY to DELIVERED.
- Invalidates the delivery PIN.
- Resets failed attempts and lock expiration.
- Cancels outstanding notifications.
- Registers an order status event in the outbox.
- Releases the customer's active order restriction.

Previously sent notifications retain their history.
External SMS requests already in progress cannot be
guaranteed to be cancelled.

| Status | Description |
|--------|-------------|
| 204 | Order delivered successfully |
| 400 | Invalid request or incorrect PIN |
| 401 | Missing or invalid bearer token |
| 403 | Employee not authorized |
| 404 | Order not found |
| 409 | Invalid order state |
| 429 | Too many delivery PIN attempts |


### Cancel an order

`PATCH /orders/{orderId}/cancel`

Requires an authenticated user with the CUSTOMER role.
No request body is required.

Only the customer who created the order can cancel it,
and only while its status is PENDING.

Successful cancellation atomically:

- Changes the order status to CANCELLED.
- Registers the transition in the transactional outbox.
- Releases the customer's active order restriction.

Concurrent assignment and cancellation are protected
by pessimistic locking. Only one transition can succeed.

| Status | Description |
|--------|-------------|
| 204 | Order cancelled successfully |
| 400 | Invalid order ID |
| 401 | Missing or invalid bearer token |
| 403 | Customer role required |
| 404 | Order not found for the authenticated customer |
| 409 | Order is no longer pending |

When cancellation is not allowed, the response is:

```json
{
    "message": "Lo sentimos, tu pedido ya está en preparación y no puede cancelarse"
}
```

### Delivery PIN security

Plazoleta generates a six-digit delivery PIN using `SecureRandom`. Leading zeros are preserved.

The PIN verifier is calculated using HMAC-SHA256 with an independent secret key and the order ID as context. The PIN required by the asynchronous notification processor is temporarily encrypted using AES-256-GCM with a random IV and the order ID as additional authenticated data.

Plaintext PINs are not persisted or exposed through public order endpoints. The encrypted PIN is removed from the notification record after the messaging service accepts the notification. The HMAC remains available for the subsequent delivery verification flow.

The HMAC and encryption keys must be independent, Base64-encoded 32-byte secrets. They must be provided through the deployment environment and must not be committed to source control.

### Asynchronous order notifications

The `order_notifications` table stores one notification per order, independently of the order event outbox.

Notification processing is disabled by default and can be enabled through `ORDER_NOTIFICATIONS_ENABLED`.

The notification processor:

1. Claims an eligible notification using a short database transaction and `FOR UPDATE SKIP LOCKED`.
2. Assigns a unique lease token and increments the attempt counter.
3. Decrypts the delivery PIN.
4. Requests the customer's phone number from Users.
5. Sends the notification request to Messaging.
6. Records the accepted provider message ID or schedules a retry.

External HTTP requests execute outside the database transaction.

| Status | Meaning |
| --- | --- |
| `PENDING` | The notification is waiting for processing or retry. |
| `PROCESSING` | A worker has claimed the notification. |
| `SENT` | Messaging accepted the notification request. |
| `FAILED` | Processing ended after a permanent failure or exhaustion of attempts. |

The processor uses a 90-second lease and permits a maximum of five attempts. Retry delays follow exponential backoff: 30, 60, 120, and 240 seconds.

Expired leases can be reclaimed. Lease tokens prevent previous workers from overwriting the current worker's database result after a notification has been reclaimed.

Permanent failures and exhausted attempts are not retried automatically. Failed notification records retain their encrypted PIN.

A successful ready request guarantees durable notification registration, not SMS delivery. The `SENT` status indicates provider acceptance and does not guarantee delivery to the customer's handset. Duplicate external submissions may occur if the provider accepts a request before a communication or persistence failure.

When notification processing is enabled, both internal
service credentials must be configured. The application
fails to start if either credential is missing or blank.

### Internal service communication

Plazoleta uses dedicated Feign clients to retrieve customer contact information and request order-ready messages.

| Service | Endpoint |
| --- | --- |
| Users | `GET /internal/customers/{customerId}/contact` |
| Messaging | `POST /internal/messages/order-ready` |

Both integrations use dedicated internal credentials through the `X-Service-Token` header. These credentials are independent of employee provisioning credentials and public JWT authentication.

The phone number is passed to Messaging without normalization. Messaging is responsible for preparing it for the SMS provider.

### Notification configuration

| Environment variable | Purpose |
| --- | --- |
| `DELIVERY_PIN_HMAC_KEY` | Base64-encoded HMAC key. Required. |
| `DELIVERY_PIN_ENCRYPTION_KEY` | Base64-encoded AES encryption key. Required. |
| `INTERNAL_CUSTOMER_CONTACT_TOKEN` | Internal credential shared with Users. |
| `INTERNAL_MESSAGING_SERVICE_TOKEN` | Internal credential shared with Messaging. |
| `MESSAGING_SERVICE_URL` | Messaging service URL. Defaults to `http://localhost:8086`. |
| `ORDER_NOTIFICATIONS_ENABLED` | Enables the notification processor. Defaults to `false`. |

The order-ready endpoint and durable notification processing infrastructure are implemented in Plazoleta. Deployment with the live Messaging service and SMS provider remains a separate integration step.

Automatic key rotation and operational recovery of permanently failed notifications are not implemented in this phase.
## HU17 — Trazabilidad de pedidos

Flyway crea `order_traceability_outbox` con la migración V7. Cada nueva transición confirmada escribe en esta tabla dentro de la transacción del pedido. Las filas de pedidos existentes conservan su historial disponible. V7 no reconstruye transiciones anteriores a su instalación.

| Variable | Valor por defecto | Uso |
| --- | --- | --- |
| `ORDER_TRACEABILITY_ENABLED` | `false` | Deshabilita el scheduler. Las transiciones siguen acumulándose en la tabla local. |
| `ORDER_TRACEABILITY_POLL_DELAY_MS` | `2000` | Intervalo entre ciclos del publicador. Cada ciclo reclama una fila. |
| `ORDER_TRACEABILITY_MAX_ATTEMPTS` | `8` | Máximo de reclamaciones por evento. |
| `ORDER_TRACEABILITY_LEASE_MS` | `60000` | Vigencia de la reclamación. Mantener por encima del tiempo previsto para dos consultas de correo y una publicación. |
| `TRACEABILITY_SERVICE_URL` | `http://localhost:8087` | URL de Trazabilidad. |
| `USERS_SERVICE_URL` | `http://localhost:8084` | URL de Usuarios. |
| `INTERNAL_USER_EMAIL_TOKEN` | Vacío | Configurar el mismo valor en Usuarios y Plazoleta. |
| `INTERNAL_TRACEABILITY_SERVICE_TOKEN` | Vacío | Configurar el mismo valor en Trazabilidad y Plazoleta. |

1. Inicia los MySQL locales de Usuarios y Plazoleta con el `docker compose up -d` de cada repositorio y sus configuraciones locales.
2. Desde `ms-trazadabilidad`, ejecuta `docker compose up -d dynamodb`. En una terminal PowerShell con AWS CLI y credenciales ficticias, crea la tabla local si todavía no existe.

   ```powershell
   $env:AWS_ACCESS_KEY_ID = 'local'
   $env:AWS_SECRET_ACCESS_KEY = 'local'
   $env:AWS_DEFAULT_REGION = 'us-east-1'
   aws dynamodb create-table --endpoint-url http://127.0.0.1:8000 --table-name order_traceability --attribute-definitions AttributeName=orderId,AttributeType=N AttributeName=eventId,AttributeType=S --key-schema AttributeName=orderId,KeyType=HASH AttributeName=eventId,KeyType=RANGE --billing-mode PAY_PER_REQUEST
   ```

3. Inicia Usuarios en la rama HU17, Trazabilidad, Mensajería si vas a validar el SMS del PIN, y Plazoleta con el scheduler habilitado. En IntelliJ, usa JDK 21, una configuración Spring Boot por repositorio y su directorio raíz como directorio de trabajo. Define las variables de la tabla y las credenciales locales de JWT, MySQL y PIN en las configuraciones de ejecución. También puedes ejecutar `.\gradlew.bat bootRun` desde cada raíz. En Trazabilidad, `DYNAMODB_ENDPOINT` debe apuntar al servicio local y `DYNAMODB_TABLE_NAME` debe coincidir con la tabla creada.

Con un restaurante, un plato activo y un empleado asociado, obtén los JWT de cliente y empleado mediante `POST /auth/login` en Usuarios. Los siguientes ejemplos usan las variables `$customerJwt`, `$employeeJwt`, `$restaurantId`, `$dishId` y `$pin` del entorno de prueba.

```powershell
$base = 'http://localhost:8085'
$customer = @{ Authorization = "Bearer $customerJwt" }
$employee = @{ Authorization = "Bearer $employeeJwt" }
$body = @{ restaurantId = $restaurantId; items = @(@{ dishId = $dishId; quantity = 1 }) } | ConvertTo-Json -Depth 4
$id = (Invoke-RestMethod -Method Post -Uri "$base/orders" -Headers $customer -ContentType 'application/json' -Body $body).orderId
Invoke-RestMethod -Method Patch -Uri "$base/orders/$id/assign" -Headers $employee
Invoke-RestMethod -Method Patch -Uri "$base/orders/$id/ready" -Headers $employee
Invoke-RestMethod -Method Patch -Uri "$base/orders/$id/deliver" -Headers $employee -ContentType 'application/json' -Body (@{ pin = $pin } | ConvertTo-Json)
aws dynamodb scan --endpoint-url http://127.0.0.1:8000 --table-name order_traceability --filter-expression "orderId = :id" --expression-attribute-values ":id={N=$id}"
```

- Para probar la cancelación, llama a `PATCH /orders/{id}/cancel` con el JWT del cliente mientras esté pendiente. El historial debe contener `PENDING` y `CANCELLED`. Si ya está asignado, espera `409` y comprueba que el historial solo contiene las transiciones confirmadas.
- Para probar recuperación, detén Trazabilidad y confirma una transición. Consulta `event_id`, `status`, `attempts`, `next_attempt_at` y `last_error` en MySQL. Reinicia Trazabilidad y verifica que la misma fila quede `PROCESSED` y que conserve el identificador en DynamoDB.
- Para probar idempotencia, envía dos veces un mismo evento a `POST /internal/traceability/events` con `X-Service-Token`. Espera dos respuestas `204` y una sola fila. Repite con los mismos `orderId` y `eventId` y un correo distinto para obtener `409`.

Los reintentos conservan la fecha, los estados y los correos persistidos. El orden de llegada a DynamoDB puede variar si un evento se reintenta. Reconstruye la transición con `occurredAt`, `previousStatus` y `newStatus`. Los leases y la próxima fecha de intento se guardan como milisegundos Unix. Sincroniza el reloj de las instancias y revisa las filas `FAILED` para corregir la causa antes de reactivar su procesamiento con el mismo contenido. Los fallos permanentes y el agotamiento de intentos conservan la fila y su último error.

## HU18 — Order efficiency

GET /restaurants/{restaurantId}/orders/efficiency requires an OWNER bearer JWT. Plazoleta checks the restaurant against the JWT subject before querying Trazabilidad. Configure TRACEABILITY_SERVICE_URL and INTERNAL_TRACEABILITY_SERVICE_TOKEN as in HU17, and provision the restaurant GSI using the Trazabilidad README. Read operations work independently of the local outbox scheduler.

```powershell
Invoke-RestMethod 'http://localhost:8085/restaurants/12/orders/efficiency' -Headers @{ Authorization = "Bearer $env:OWNER_JWT" }
```

Example response (two deliveries taking 100 and 200 seconds give a 150-second average, so order 45 is above average):

```json
{
  "restaurantId": 12,
  "totalDeliveredOrders": 2,
  "averageOrderDurationSeconds": 150.0,
  "orders": [
    { "orderId": 44, "status": "DELIVERED", "employeeId": 81, "totalDurationSeconds": 100,
      "preparationDurationSeconds": 40, "transitions": [
      { "previousStatus": null, "newStatus": "PENDING", "occurredAt": "2026-01-01T10:00:00Z" },
      { "previousStatus": "PENDING", "newStatus": "IN_PREPARATION", "occurredAt": "2026-01-01T10:00:10Z" },
      { "previousStatus": "IN_PREPARATION", "newStatus": "READY", "occurredAt": "2026-01-01T10:00:50Z" },
      { "previousStatus": "READY", "newStatus": "DELIVERED", "occurredAt": "2026-01-01T10:01:40Z" }] },
    { "orderId": 45, "status": "DELIVERED", "employeeId": 82, "totalDurationSeconds": 200,
      "preparationDurationSeconds": 80, "transitions": [
      { "previousStatus": null, "newStatus": "PENDING", "occurredAt": "2026-01-01T10:00:00Z" },
      { "previousStatus": "PENDING", "newStatus": "IN_PREPARATION", "occurredAt": "2026-01-01T10:00:10Z" },
      { "previousStatus": "IN_PREPARATION", "newStatus": "READY", "occurredAt": "2026-01-01T10:01:30Z" },
      { "previousStatus": "READY", "newStatus": "DELIVERED", "occurredAt": "2026-01-01T10:03:20Z" }] }
  ],
  "employees": [
    { "employeeId": 81, "employeeEmail": "cook1@example.test", "deliveredOrders": 1,
      "averageOrderDurationSeconds": 100.0, "averagePreparationDurationSeconds": 40.0 },
    { "employeeId": 82, "employeeEmail": "cook2@example.test", "deliveredOrders": 1,
      "averageOrderDurationSeconds": 200.0, "averagePreparationDurationSeconds": 80.0 }
  ]
}
```

Durations use the original timestamps. Integer durations truncate fractional seconds. Averages use the available durations, with decimal seconds and null when there are no samples. Empty history returns 200 with empty collections, zero deliveries and a null average. New events can be temporarily absent during publication and GSI propagation.

Invalid ID returns 400, missing or invalid JWT returns 401, incorrect role or ownership returns 403, and a missing restaurant returns 404. An invalid downstream response returns 502 and downstream unavailability returns 503.

### Customer order traceability

GET /orders/{orderId}/traceability requires a CUSTOMER bearer JWT. It returns orderId, status and transitions in chronological order. Compare successive transition timestamps to determine the time spent between observed states. Missing history and another customer's order both return 404.

```powershell
Invoke-RestMethod 'http://localhost:8085/orders/44/traceability' -Headers @{ Authorization = "Bearer $env:CUSTOMER_JWT" }
```

Example order timeline:

```json
{
  "orderId": 44,
  "status": "IN_PREPARATION",
  "transitions": [
    { "previousStatus": null, "newStatus": "PENDING", "occurredAt": "2026-01-01T10:00:00Z" },
    { "previousStatus": "PENDING", "newStatus": "IN_PREPARATION", "occurredAt": "2026-01-01T10:00:10Z" }
  ]
}
```

Run the local test suites sequentially with Docker Desktop available.

```powershell
.\gradlew.bat clean test jacocoTestReport jacocoTestCoverageVerification
```
