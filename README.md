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
- [ ] Lab 2 - Spring API Authentication with JWT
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
./mvnw spring-boot:run
```

The `.env` file holds private configuration and is git-ignored, so it must be
created from `.env.example` after cloning.

The API runs on <http://localhost:8090>.

## Lab 1 endpoints

Base path: `/api`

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
