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
- [ ] Lab 3 - Authorization
- [ ] Lab 4 - Input Validation, Error Handling
- [ ] Lab 5 - Logging
- [ ] Lab 6 - Pagination
- [ ] Lab 7 - Database Encryption
- [ ] Lab 8 - Frontend
- [ ] Lab 9 - Google OAuth Login

## Running the backend

Requires JDK 25. Maven is not needed; the Maven wrapper (`mvnw`) downloads it.

```bash
cd restaurant
cp src/main/resources/.env.example src/main/resources/.env   # first time only
```

The `.env` file holds private configuration and is git-ignored, so it must be
created from `.env.example` after cloning. Then set `JWT_SECRET` in it to a
secret of your own (the app refuses to start without one of at least 256 bits):

```bash
openssl rand -hex 32     # paste the output after JWT_SECRET=
./mvnw spring-boot:run
```

The API runs on <http://localhost:8090>.

## Lab 2: authentication with JWT

Everything except `/api/auth/**` requires a valid JWT in the
`Authorization: Bearer <token>` header. Requests without one get `401`.

| Method | Path | Description |
| --- | --- | --- |
| POST | `/api/auth/signup` | Register (JSON body: `name`, `username`, `password`). New users get `ROLE_USER` |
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

## Restaurant endpoints (Lab 1, now protected)

Base path: `/api`. All of these need a Bearer token. Ids are UUIDs.

| Method | Path | Description |
| --- | --- | --- |
| GET | `/api/restaurants` | List all restaurants |
| POST | `/api/restaurants` | Create a restaurant (JSON body: `name`, `rating`, `location`) |
| GET | `/api/restaurants/{id}` | Get one restaurant by id |
| PUT | `/api/restaurants` | Update a restaurant (JSON body includes `id`) |
| DELETE | `/api/restaurants/{id}` | Delete a restaurant |
| GET | `/api/restaurants/name/{name}` | Find a restaurant by name |
| GET | `/api/restaurants/location/{location}` | List restaurants at a location |

The in-memory H2 console is at <http://localhost:8090/h2-console>
(JDBC URL `jdbc:h2:mem:restaurant`, user/password `test`/`test`).
Data is lost whenever the application stops.
