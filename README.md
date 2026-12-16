# Spring Boot Secured Web Application

A restaurant web application built step by step through Labs 1-9:
Spring Web API + JPA, JWT authentication, authorization, input validation and
error handling, logging, pagination, database encryption, a React frontend, and
Google OAuth login.

## Project layout

| Folder | What it is | Labs |
| --- | --- | --- |
| `restaurant/` | Spring Boot backend API (Maven, Java 25) | 1-7, 9 |
| `restaurant-frontend/` | React + Vite frontend (added later) | 8-9 |

## Progress

- [x] Lab 1 - Spring Web API with Spring Data (JPA)
- [x] Lab 2 - Spring API Authentication with JWT
- [x] Lab 3 - Authorization (Spring profiles, PostgreSQL, role-based access control)
- [x] Lab 4 - Input Validation, Error Handling
- [x] Lab 5 - Logging
- [x] Lab 6 - Pagination
- [ ] Lab 7 - Database Encryption
- [ ] Lab 8 - Frontend
- [ ] Lab 9 - Google OAuth Login

## Running the backend

Requires JDK 25. Maven is not needed; the Maven wrapper (`mvnw`) downloads it.
The default `dev` profile also needs Docker (for PostgreSQL); the `test` profile does not.

### 1. Create your private `.env`

```bash
cd restaurant
cp src/main/resources/.env.example src/main/resources/.env
```

`.env` holds private configuration and is git-ignored, so it must be created
from `.env.example` after cloning. Then fill in the two secrets it asks for:

```bash
openssl rand -hex 16   # use as SPRING_DATASOURCE_PASSWORD
openssl rand -hex 32   # use as JWT_SECRET (the app refuses to start without 256+ bits)
```

### 2. Pick a profile

| Profile | Database | When to use |
| --- | --- | --- |
| `dev` (default) | PostgreSQL in Docker, data survives restarts | normal development |
| `test` | in-memory H2, nothing to install, data lost on exit, H2 console enabled | quick try-out and unit tests |

**dev (PostgreSQL).** Start the database once (it reads the password from your `.env`
and listens on localhost only), then run the app:

```bash
docker run --name postgres_restaurant -e POSTGRES_USER=manager \
  -e POSTGRES_PASSWORD="$(grep '^SPRING_DATASOURCE_PASSWORD=' src/main/resources/.env | cut -d= -f2-)" \
  -p 127.0.0.1:5432:5432 -d postgres:16
./mvnw spring-boot:run
```

Later, `docker start postgres_restaurant` brings the same database (and its data) back.

**test (H2).**

```bash
SPRING_PROFILES_ACTIVE=test ./mvnw spring-boot:run
```

The H2 console is at <http://localhost:8090/h2-console> (JDBC URL `jdbc:h2:mem:restaurant`, user/password `test`/`test`).

`./mvnw test` always uses the `test` profile with a throwaway JWT secret, so it needs neither Docker nor `.env`.

The API runs on <http://localhost:8090>.

## Lab 2: authentication with JWT

Everything except `/api/auth/**` requires a valid JWT in the
`Authorization: Bearer <token>` header. Requests without one get `401`.

| Method | Path | Description |
| --- | --- | --- |
| POST | `/api/auth/signup` | Register (JSON body: `name`, `username`, `password`). New users always get `ROLE_USER` |
| POST | `/api/auth/login` | Log in (JSON body: `username`, `password`); the response body is the JWT (valid 1 hour) |

```bash
curl -X POST localhost:8090/api/auth/signup -H 'Content-Type: application/json' \
  -d '{"name":"Jenny Smith","username":"jenny","password":"pr3tty"}'
TOKEN=$(curl -s -X POST localhost:8090/api/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"jenny","password":"pr3tty"}')
curl -H "Authorization: Bearer $TOKEN" localhost:8090/api/restaurants
```

Security notes:
- Passwords are stored as Argon2id hashes (19 MiB memory, 2 iterations, 1 lane).
- Restaurant ids are random UUIDs, not guessable integers.
- Requests use DTOs (`RestaurantRequest`, `SignupRequest`, `LoginRequest`), so a client cannot set
  fields such as `id` or `createdAt` itself (mass assignment).
- Tokens are signed with HS256; bad, tampered, expired and unsigned (`alg: none`) tokens are rejected with `401`.

## Lab 3: authorization (RBAC)

Access is decided by the role stored with the user. The role is read from the database
on every request, so a role change takes effect immediately.

| Endpoint | `ROLE_USER` | `ROLE_ADMIN` |
| --- | :---: | :---: |
| `POST /api/auth/**` (signup, login) | public | public |
| `GET /api/restaurants/**` | allowed | allowed |
| `POST` / `PUT` / `DELETE /api/restaurants/**` | denied | allowed |
| `/admin/**` | denied | allowed |
| anything else | needs login | needs login |

A request without a valid login is answered with `401`; a logged-in user whose role is not
allowed gets `403` (see Lab 4).

Signup only ever creates `ROLE_USER`. To make an admin, change the role directly in the database:

```bash
# dev profile (PostgreSQL)
docker exec -it postgres_restaurant psql -U manager -d postgres \
  -c "UPDATE user_info SET role = 'ROLE_ADMIN' WHERE username = 'boss';"
```

On the `test` profile, run `UPDATE USER_INFO SET ROLE = 'ROLE_ADMIN' WHERE USERNAME = 'boss'` in the H2 console instead.

## Lab 4: input validation and error handling

**Validation (server side, OWASP ASVS 2.2).** Every request body is checked with Bean Validation
(`@Valid` in the controllers, constraints in the DTOs):

| DTO | Rules |
| --- | --- |
| `SignupRequest` | `username` 4-50 chars, `password` 8-128 chars (ASVS 6.2.1), `name` letters only |
| `LoginRequest` | `username` and `password` not blank (no minimum length, so a login form does not reveal the password rules) |
| `RestaurantRequest` | `name` and `location` not blank (max 255), `rating` between 1 and 5, `id` mandatory on `PUT` only |

A bad request gets `400` with one message per field, for example
`{"location":"Location is mandatory","rating":"Rating cannot exceed 5"}`.

**Error handling.** `controller/GlobalExceptionHandler` decides what every error looks like.
Clients only get short, generic messages; details go to the log, never to the response
(ASVS 16.5.1). It is also the "last resort" handler (ASVS 16.5.4): anything unexpected becomes
`500 Internal server error` with no stack trace.

| Situation | Status | Response body |
| --- | --- | --- |
| Validation failed | 400 | field -> message map |
| Malformed JSON, or an id that is not a UUID | 400 | `Malformed JSON request` / `Invalid value for parameter 'id'` |
| Duplicate username or restaurant name (`EntityExistsException`) | 400 | `Error: Username is already taken!` / `Restaurant name already exists` |
| Wrong username or password (`BadCredentialsException`) | 401 | `Bad credentials` (same for both cases) |
| No token, bad token, unknown user in a token | 401 | `Unauthorized`, or `Invalid JWT token` / `Invalid JWT signature` / `JWT token is expired` / `JWT token is unsupported` |
| Logged in but role not allowed | 403 | `Access denied` |
| Restaurant not found (`EntityNotFoundException`) | 404 | `Restaurant not found` |
| Wrong HTTP method / unknown path | 405 / 404 | `Method Not Allowed` / `Not Found` |
| Anything unexpected | 500 | `Internal server error` |

How the JWT errors reach the handler: `JwtUtil.validateJwtToken` no longer catches anything.
`JwtAuthFilter` runs before Spring MVC, so it passes the exception to Spring's
`HandlerExceptionResolver`, which calls the matching method in `GlobalExceptionHandler`. The
`401` entry point (`UnauthorizedEntryPointJwt`) and the new `403` handler
(`AccessDeniedHandlerJwt`) use the same route, so all error responses come from one class.

Other changes in this lab:
- `UserService.createUser` throws `EntityExistsException` for a taken username, so
  `AuthenticationController` no longer has its own `if` (homework 1).
- Restaurant `name` is unique (`@Column(unique = true)`), with `existsByName` and an `Optional`
  `findByName`; `RestaurantService` uses `orElseThrow` instead of `.get()`, so an unknown id is a
  clean `404` instead of a `500`.
- `JwtAuthFilter` skips `/api/auth/**`, so an old or broken token in the header can never stop someone from logging in.
- Access denied is now a real `403`. (In Lab 3 it showed up as `401`, because the container's error
  page is requested without the login. The lab's screenshots show 401; 403 is the correct code.)
- Any other method on `/api/restaurants/**` is admin-only, so a method added later is not open to normal users by accident.

## Lab 5: logging

All logging goes through SLF4J (no `System.out`). Log levels are set in `application.properties`
(root `info`, Spring web `info`, Hibernate `warn`). Every line is written to the console **and** to
`restaurant/log/restaurant-api.log` (folder is git-ignored). Each line has a timestamp with an explicit
UTC offset, the level, the thread and the logger name (OWASP ASVS 16.2.1 / 16.2.2). This file is the
only place the application writes logs to (ASVS 16.2.3).

| What | Where | Level |
| --- | --- | --- |
| Successful login, with the person's **roles** and how they logged in | `listener/AuthenticationEventListener` | INFO |
| Failed login, saying whether the **username** or the **password** was wrong | `listener/AuthenticationEventListener` | WARN |
| Every access decision with user, **roles**, method, path and client address (Lab 5 homework) | `listener/AuthorizationEventListener` | denied = WARN, granted = DEBUG |
| Validation errors, bad JWTs, not found, duplicates, unexpected errors (with stack trace) | `controller/GlobalExceptionHandler` | WARN / ERROR |
| New user registered, restaurant created / updated / deleted and by whom | `UserService`, `RestaurantService` | INFO |

Example lines:

```text
INFO  k.r.l.AuthenticationEventListener : jenny has successfully logged in at 2026-12-16T11:12:00.250534Z with roles [ROLE_USER] using [PASSWORD]
WARN  k.r.l.AuthenticationEventListener : Failed login attempt [incorrect PASSWORD] for username 'jenny'
WARN  k.r.l.AuthenticationEventListener : Failed login attempt [incorrect USERNAME]
WARN  k.r.listener.AuthorizationEventListener : Access DENIED: user=jenny roles=[ROLE_USER] request=POST /api/restaurants from 0:0:0:0:0:0:0:1
DEBUG k.r.listener.AuthorizationEventListener : Access granted: user=jenny roles=[ROLE_USER] request=GET /api/restaurants from 0:0:0:0:0:0:0:1
INFO  k.restaurant.service.RestaurantService : Restaurant created: id=0eecf17b-... name='Hotto Bun' by bossman
```

Granted decisions are DEBUG because there is one for every request, so they are hidden by default.
The `test` profile turns them on; in `dev`, set
`logging.level.ku.restaurant.listener.AuthorizationEventListener=debug` to see them.

The clients still get only generic messages (`Bad credentials`, `Access denied`, ...); the details are only in the log.

What is deliberately **not** logged (OWASP ASVS 16.2.5):
- passwords, and JWTs (the token itself is never written),
- the typed username when it does not exist (people sometimes type their password into that field),
- raw client text: line breaks and other control characters are replaced and long text is cut
  (`util/LogSanitizer`), so a username such as `evil\nINFO FAKE ...` cannot forge extra log lines.

Spring Security 7 adds a `FACTOR_PASSWORD` entry next to the roles (it records *how* the person
authenticated). The log shows it separately as `using [PASSWORD]`, so `roles` only lists real roles
(`util/AuthorityLog`).

## Lab 6: pagination

`GET /api/restaurants` no longer returns every restaurant; it returns one page, so the API can never be asked
for an unbounded number of objects. All parameters are optional:

| Parameter | Meaning | Default | Allowed |
| --- | --- | --- | --- |
| `offset` | page number, starting at 0 (page 2 is `offset=1`) | `0` | 0 - 1000000 |
| `pageSize` | restaurants per page | `10` | 1 - 100 |
| `sortBy` | field to sort by (ascending) | `name` | `name`, `rating`, `location`, `createdAt` |

```bash
curl -H "Authorization: Bearer $TOKEN" "localhost:8090/api/restaurants"                       # page 1
curl -H "Authorization: Bearer $TOKEN" "localhost:8090/api/restaurants?offset=1&pageSize=10"  # page 2
curl -H "Authorization: Bearer $TOKEN" "localhost:8090/api/restaurants?sortBy=rating&pageSize=5"
```

The response is the page DTO shape (`config/JacksonConfig`, `VIA_DTO`):

```json
{ "content": [ { "id": "...", "name": "...", "rating": 4.8, "location": "...", "createdAt": "..." } ],
  "page": { "size": 10, "number": 0, "totalElements": 25, "totalPages": 3 } }
```

The values come from the client, so they are validated (OWASP ASVS 2.2.1) with `@Min`, `@Max` and
`@Pattern` on the controller parameters; a bad value gets `400` with a message per parameter, e.g.
`{"pageSize":"Page size cannot exceed 100","sortBy":"Sort by must be one of: name, rating, location, createdAt"}`.
Without these checks a client could ask for a page of millions of rows, or sort by a field that does not
exist (a server error). The limits were chosen like this:
- `pageSize` max 100: the whole point of pagination.
- `offset` max 1000000: `offset x pageSize` must fit in an int (an offset of 2147483647 gave a `500` before the cap),
  and skipping millions of rows is slow for the database.
- `sortBy` is an allow-list, so a client cannot name `id` or any other field.
- The `id` is added as a second sort key, so restaurants with the same rating (or location) keep the same
  order between requests and a page never repeats or skips a restaurant.

## Restaurant endpoints

Base path: `/api`. All of these need a Bearer token. Ids are UUIDs.

| Method | Path | Role | Description |
| --- | --- | --- | --- |
| GET | `/api/restaurants` | user, admin | One page of restaurants (`offset`, `pageSize`, `sortBy`, see Lab 6) |
| POST | `/api/restaurants` | admin | Create a restaurant (JSON body: `name` (unique), `rating` 1-5, `location`) |
| GET | `/api/restaurants/{id}` | user, admin | Get one restaurant by id |
| PUT | `/api/restaurants` | admin | Update a restaurant (JSON body includes `id`) |
| DELETE | `/api/restaurants/{id}` | admin | Delete a restaurant |
| GET | `/api/restaurants/name/{name}` | user, admin | Find a restaurant by name |
| GET | `/api/restaurants/location/{location}` | user, admin | List restaurants at a location |
