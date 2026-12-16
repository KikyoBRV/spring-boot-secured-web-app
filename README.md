# Spring Boot Secured Web Application

A restaurant web application built step by step through Labs 1-9:
Spring Web API + JPA, JWT authentication, authorization, input validation and
error handling, logging, pagination, database encryption, a React frontend, and
Google OAuth login.

## Project layout

| Folder | What it is | Labs |
| --- | --- | --- |
| `restaurant/` | Spring Boot backend API (Maven, Java 25) | 1-7, 8 (backend part), 9 |
| `restaurant-frontend/` | React + Vite frontend | 8-9 |

## Progress

- [x] Lab 1 - Spring Web API with Spring Data (JPA)
- [x] Lab 2 - Spring API Authentication with JWT
- [x] Lab 3 - Authorization (Spring profiles, PostgreSQL, role-based access control)
- [x] Lab 4 - Input Validation, Error Handling
- [x] Lab 5 - Logging
- [x] Lab 6 - Pagination
- [x] Lab 7 - Database Encryption
- [x] Lab 8 - Frontend (cookie-based login, HTTPS, React app)
- [x] Lab 9 - Google OAuth Login (needs your own Google client id to try it for real)

## Running the backend

Requires JDK 25. Maven is not needed; the Maven wrapper (`mvnw`) downloads it.
The default `dev` profile also needs Docker (for PostgreSQL); the `test` profile does not.

### 1. Create your private `.env`

```bash
cd restaurant
cp src/main/resources/.env.example src/main/resources/.env
```

`.env` holds private configuration and is git-ignored, so it must be created
from `.env.example` after cloning. Then fill in the three secrets it asks for:

```bash
openssl rand -hex 16   # use as SPRING_DATASOURCE_PASSWORD
openssl rand -hex 32   # use as JWT_SECRET (the app refuses to start without 256+ bits)
openssl rand -hex 32   # use as DB_SECRET, the database column encryption key (Lab 7; exactly 64 hex characters)
```

Run the third command separately from the second: `JWT_SECRET` and `DB_SECRET` must be two different random values.

Optional (Lab 9): `GOOGLE_CLIENT_ID` (and `GOOGLE_ALLOWED_DOMAIN`) enable "Login with Google". Without them everything else works; see Lab 9 for how to get a client id.

### 2. Create the HTTPS certificate (Lab 8)

The API only speaks HTTPS (port 8443) and the login cookie is `Secure`, so it needs a certificate your browser trusts.
Use [mkcert](https://github.com/FiloSottile/mkcert), which makes a local certificate authority just for your machine:

```bash
brew install mkcert nss     # macOS. Windows/Linux: see the mkcert page
mkcert -install             # creates the local CA and trusts it (asks for your password, once)
cd restaurant
mkcert -pkcs12 localhost    # writes localhost.p12 (its password is mkcert's default: changeit)
mv localhost.p12 src/main/resources/keystore.p12
```

`keystore.p12` is private to your machine and is git-ignored, so every clone needs this step. Without it
the app stops at startup with "Could not load key store". If you give the file another password, put it in `.env` as
`SSL_KEYSTORE_PASSWORD=...`. `./mvnw test` does not need the certificate.

### 3. Pick a profile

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

The H2 console is at <https://localhost:8443/h2-console>. Log in with JDBC URL `jdbc:h2:mem:restaurant;CIPHER=AES`,
user `test` and password `filepwd userpwd` (file password, a space, user password; see Lab 7).

`./mvnw test` always uses the `test` profile with a throwaway JWT secret, so it needs neither Docker nor `.env`.

The API runs on <https://localhost:8443> (HTTPS only; there is no plain-HTTP port).

## Lab 2: authentication with JWT

Everything except signup, login and logout requires a valid JWT. In Lab 2 the token travelled in an
`Authorization: Bearer <token>` header; **since Lab 8 it travels in an HttpOnly cookie** (see Lab 8) and the Bearer header is
no longer accepted. Requests without a valid login get `401`.

| Method | Path | Description |
| --- | --- | --- |
| POST | `/api/auth/signup` | Register (JSON body: `name`, `username`, `password`). New users always get `ROLE_USER` |
| POST | `/api/auth/login` | Log in (JSON body: `username`, `password`); the JWT (valid 1 hour) is set in an HttpOnly cookie, not returned in the body |

```bash
curl -X POST https://localhost:8443/api/auth/signup -H 'Content-Type: application/json' \
  -d '{"name":"Jenny","username":"jenny","password":"pr3ttypr3tty"}'
curl -c cookies.txt -X POST https://localhost:8443/api/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"jenny","password":"pr3ttypr3tty"}'        # -c saves the login cookie
curl -b cookies.txt https://localhost:8443/api/restaurants     # -b sends it back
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
| `SignupRequest` | `username` 4-50 chars, letters/digits/`.`/`_`/`-` only (no `@`, since Lab 9), `password` 8-128 chars (ASVS 6.2.1), `name` letters only |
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
`JwtCookieAuthFilter` (`JwtAuthFilter` before Lab 8) runs before Spring MVC, so it passes the exception to Spring's
`HandlerExceptionResolver`, which calls the matching method in `GlobalExceptionHandler`. The
`401` entry point (`UnauthorizedEntryPointJwt`) and the new `403` handler
(`AccessDeniedHandlerJwt`) use the same route, so all error responses come from one class.

Other changes in this lab:
- `UserService.createUser` throws `EntityExistsException` for a taken username, so
  `AuthenticationController` no longer has its own `if` (homework 1).
- Restaurant `name` is unique (`@Column(unique = true)`), with `existsByName` and an `Optional`
  `findByName`; `RestaurantService` uses `orElseThrow` instead of `.get()`, so an unknown id is a
  clean `404` instead of a `500`.
- The JWT filter skips signup, login and logout, so an old or broken token can never stop someone from logging in (or logging out).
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
  (`util/LogSanitizer`), so a username such as `evil\nINFO FAKE ...` cannot forge extra log lines. (Since Lab 9, signup refuses such usernames anyway; the cleaning stays for everything else a client can send, such as a Google display name.)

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
curl -b cookies.txt "https://localhost:8443/api/restaurants"                       # page 1
curl -b cookies.txt "https://localhost:8443/api/restaurants?offset=1&pageSize=10"  # page 2
curl -b cookies.txt "https://localhost:8443/api/restaurants?sortBy=rating&pageSize=5"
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

## Lab 7: database encryption

Two layers, which protect against different things.

### 1. Transparent Data Encryption (TDE): the database file at rest

The whole database file is encrypted, so someone who steals the disk, a backup or the file itself
sees only random bytes. It does **not** hide anything from someone who can log in to the database:
the DBMS decrypts for them.

| Database | How | Status here |
| --- | --- | --- |
| H2 (`test` profile) | add `;CIPHER=AES` to the URL and give a **two-part password**: `<file password> <user password>` | done: `jdbc:h2:mem:restaurant;CIPHER=AES`, password `filepwd userpwd` (throwaway values) |
| MySQL | `SET GLOBAL default_table_encryption=ON` (or `ENCRYPTION='Y'` per schema/table) plus a keyring plugin | not used: this project uses PostgreSQL |
| PostgreSQL (`dev` profile) | no built-in TDE. Needs an extension (EDB, Percona `pg_tde`) or encryption of the disk/volume underneath (FileVault, LUKS, an encrypted Docker volume) | not installed: the lab says to skip it here, but a production setup should have one of them |

Important detail about H2: an **in-memory** database (`mem:`) has no file, so `CIPHER=AES` there only shows how the
option is written. To get real at-rest encryption, point the URL at a file (the git-ignored `data/` folder):

```bash
SPRING_PROFILES_ACTIVE=test SPRING_DATASOURCE_URL="jdbc:h2:file:./data/restaurant;CIPHER=AES" ./mvnw spring-boot:run
```

Checked: with a file database, the plain file contained the username, `ROLE_USER` and the password hash as readable text; the
`CIPHER=AES` file contained none of them, and opening it with a wrong file password failed. In the H2 console you
need the same URL and the two-part password, and you see the data decrypted (the console is "a developer using the DBMS").

### 2. Column-level encryption: one column, encrypted by the application

`User.name` is encrypted by the application before it is written, so even someone who **can** read the database (`psql`,
the H2 console, a backup) sees only ciphertext. It is decrypted only inside the application.

```text
 username | role      | name
 alice    | ROLE_USER | v1:DPI0rOj8dKpOqwOh57fjx4YXbOzAdpI...
```

How: `@Convert(converter = AttributeEncryptor.class)` on the attribute; `security/AttributeEncryptor` implements
JPA's `AttributeConverter` (encrypt in `convertToDatabaseColumn`, decrypt in `convertToEntityAttribute`).
The key is `DB_SECRET` from `.env` (`db.secret=${DB_SECRET}`).

What is **not** encrypted, and why: the `password` is already a one-way Argon2id hash and never needs to be read back;
the `username` is used in `WHERE` clauses and the unique constraint, which cannot work on randomized ciphertext.

The encryptor improves on the plain `AES` example in the lab:

| Lab example | Problem | Here |
| --- | --- | --- |
| `Cipher.getInstance("AES")` | means AES/ECB: equal names give equal ciphertext, and changed data is not detected | AES-256-**GCM**: authenticated, so a modified value is rejected instead of decrypting to garbage |
| no IV | same reason | a new random 12-byte IV per value, stored with the ciphertext (two users named "Alicia" get different ciphertext, tested) |
| one shared `Cipher` object | `Cipher` is not thread-safe, but the encryptor is a singleton used by many requests at once | a new `Cipher` per call |
| key = the text itself (a 32-character hex string) | that is only 128 bits of randomness, and the example key printed in the lab PDF is public | 64 hex characters = 32 random bytes (a full 256 bits), generated locally |
| `null` / default charset | `NullPointerException`; encoding depends on the machine | `null` allowed, UTF-8 |
| no format marker | no way to change the format or key later | stored as `v1:` + Base64 |

Behaviour worth knowing (all tested):
- **Key handling.** The app refuses to start when `DB_SECRET` is missing, empty or not exactly 64 hex characters, and never prints the key.
- **Wrong key or modified data** fails closed: the login or request gets `500 Internal server error`, the real cause
  (`Could not decrypt a database column value ...`) is logged at ERROR, and nothing about the data is logged. Spring wraps
  a failure while loading the user in an authentication exception, so `GlobalExceptionHandler` now treats that as a `500`
  (it used to be reported as a plain `401` with no cause in the log).
- **Existing rows** written before this lab (plain text in `name`) are still readable, with a WARN in the log, so existing users are not locked out;
  they are encrypted the next time the row is saved. In a development database you can also just start from a fresh one.
- **Lose the key, lose the data.** Back up `DB_SECRET` somewhere safe. Changing it makes the existing encrypted names unreadable.
  (The `v1:` prefix is there so a future key rotation can tell old and new formats apart.)
- For real deployments keep the key in a secrets manager (for example HashiCorp Vault), not in a file.

Tests: `AttributeEncryptorTest` (9 unit tests: round trip, random IV, tamper detection, wrong key, null/empty/Thai text,
legacy plain text, bad keys). `./mvnw test` supplies throwaway keys, so it still needs no `.env` and no Docker.

## Lab 8: cookie-based login, HTTPS and the React frontend

### Backend

**The login cookie.** `POST /api/auth/login` no longer returns the token. It sets it in a cookie named `__Host-token`
(`security/AuthCookies`, name constant in `SecurityConfig.AUTH_COOKIE_NAME`) and returns `{"message":"Successfully logged in"}`:

| Attribute | Why (OWASP ASVS 3.3) |
| --- | --- |
| `__Host-` name prefix | the browser only accepts it if it is `Secure`, `Path=/` and has **no** `Domain`, so another host cannot set or share it |
| `HttpOnly` | JavaScript cannot read the token, so a script injected into the page (XSS) cannot steal it |
| `Secure` | only sent over HTTPS |
| `SameSite=Strict` | not sent on requests started from another site |
| `Path=/`, `Max-Age` = token lifetime | the cookie and the token expire together (`jwt.expiration`, 1 hour; the lab hard-codes it) |

`JwtCookieAuthFilter` replaces `JwtAuthFilter`: same checks, but the token comes from the cookie, and errors go through
`GlobalExceptionHandler` as before. The old `Authorization: Bearer` header is **not accepted any more** (tested).

| Method | Path | Access | Description |
| --- | --- | --- | --- |
| POST | `/api/auth/signup` | public | register |
| POST | `/api/auth/login` | public | log in; sets the cookie |
| GET | `/api/auth/me` | logged in | `{"username": "...", "role": "ROLE_USER"}`. The browser cannot read the HttpOnly cookie, so the frontend asks the server who is logged in. Includes the **role** (Lab 8 homework) so the frontend can show different menus |
| POST | `/api/auth/logout` | public | invalidates the token and deletes the cookie. Always succeeds, even with a missing or expired cookie, so a stale cookie can always be cleared |

The public endpoints are now listed one by one (POST only; Lab 9 added `/api/auth/google`) instead of `/api/auth/**`, so `/me` needs a login and anything added
under `/api/auth` later is protected by default.

**Logout really invalidates the token.** Each token has an id (`jti`); `JwtUtil` keeps the ids of the tokens that are still allowed in memory,
and logout removes the id. A copy of an old token is then rejected (`JWT token is no longer valid`, tested). Expired entries are removed on every login,
so the list cannot grow forever (the lab's version could). Limits: the list is in memory, so **a server restart logs everyone out** (tested: fail closed), and with
several servers it would have to be shared, for example in Redis.

**HTTPS.** `server.port=8443`, `server.ssl.*` in `application.properties`, certificate from mkcert (see "Running the backend"). There is no
plain-HTTP port. Checked: TLS 1.2 and 1.3 work, TLS 1.0 and 1.1 are refused, and plain HTTP on the port gets "This combination of host and port requires TLS".

**CORS (`security/CorsConfig`).** The frontend (`https://localhost:3001`) and the API (`https://localhost:8443`) are different origins, so the
browser only lets the page read API responses if the API allows that origin. The allow-list is the `app.cors.allowed-origins` property: exact
origins only (the app refuses to start with a `*`), credentials allowed, methods GET/POST/PUT/DELETE, headers `Content-Type` and `Accept`.
Checked: the known origin gets `Access-Control-Allow-Origin` + `Allow-Credentials`; any other origin (for example the lab's `https://localhost:3002`,
or `http://` instead of `https://`) gets `403` and the request never reaches the login code. CORS is not a firewall: it only controls what a browser lets a web page
read. curl and other programs are unaffected, so authentication and authorization still do the real work.

**Security headers (lab part V).** Spring Security already sends `Cache-Control: no-store`, `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`,
`X-XSS-Protection: 0` and, on HTTPS, `Strict-Transport-Security: max-age=31536000 ; includeSubDomains`. Added: `Content-Security-Policy: default-src 'none'; frame-ancestors 'none'`
and `Referrer-Policy: no-referrer` (this API only sends JSON). If other `http://localhost` projects start redirecting to https, clear the browser's
HSTS entry for `localhost`.

**CSRF.** Spring's CSRF protection stays off. With a cookie this is only safe because of `SameSite=Strict`, the JSON-only API (an HTML form cannot send it), and the CORS allow-list.
If any of these change (for example the frontend moves to another site), add real CSRF tokens.

### Frontend (`restaurant-frontend/`)

React + Vite, created with `npm create vite@latest restaurant-frontend -- --template react` plus `axios`, `react-router-dom` and `vite-plugin-mkcert`
(`npm audit`: 0 vulnerabilities). The current `create-vite` ships **oxlint** instead of the ESLint named in the lab; `npm run lint` uses it.

```bash
# the backend must be running first (https://localhost:8443), with the mkcert steps done
cd restaurant-frontend
npm install
npm run dev            # https://localhost:3001  (port is fixed: it must match the backend's CORS setting)
```

Then open <https://localhost:3001/register>, then <https://localhost:3001/login>. On the first run `vite-plugin-mkcert` reuses the mkcert already on your PATH (the same
local CA you installed above); if it has to set one up it asks for your password. If Chrome still complains, try Firefox, as the lab suggests.

| Page | Route | What it does |
| --- | --- | --- |
| `Login.jsx` | `/login` | `POST /api/auth/login`; shows "Invalid username or password." (the same text whichever was wrong) |
| `Register.jsx` | `/register` | `POST /api/auth/signup`; shows the server's validation messages (for example "Username is already taken") |
| `Restaurant.jsx` | `/restaurant` | asks `/api/auth/me` who is logged in, shows "Welcome, name", the paginated list (Lab 6: Previous/Next), Logout |
| `RestaurantAdd.jsx` | `/restaurant/add` | `POST /api/restaurants`; **admins only** |

`src/api/axios.js` sets `baseURL` (`https://localhost:8443`, or `VITE_API_URL`) and `withCredentials: true`, so the browser sends the cookie. Nothing in the frontend ever sees the token
(`document.cookie` is empty and nothing is in localStorage, checked in the browser).

**Role-based menu (homework).** `/me` returns the role; `Restaurant.jsx` shows the "Add restaurant" link only to `ROLE_ADMIN`, and `RestaurantAdd.jsx` sends other users back to the list.
This is only for the screen: the server refuses `POST /api/restaurants` for everyone who is not an admin (a normal user gets `403`).
Because the lab says "add ROLE_USER to POST /api/restaurants or use Postman" for testing, note that this project does **not** loosen that rule; make an admin as described in Lab 3 and use the
Add page, or Postman.

### What was tested

- `./mvnw test`: 22 tests, including `AuthCookieFlowTest` (cookie attributes, `/me`, role from the database, logout and token revocation, Bearer refused, CORS allowed/refused, security headers).
- Against the real server over HTTPS (throwaway self-signed certificate, curl with a cookie jar): 52 checks (cookie attributes in `Set-Cookie` and in the jar, `/me`, logout, replay of an old token,
  CORS, headers, TLS versions, no token in the log) and a server restart (old cookies refused).
- The earlier labs' scripts, adapted to the cookie (Labs 4, 5, 6 and 7: 46 + 47 + 27 checks and the Lab 5 log run): unchanged results.
- In a real browser (temporary plain-HTTP localhost setup, because a certificate was not trusted yet): redirect to login, login, wrong password, paging, role-based menu, add restaurant
  (duplicate rejected, valid added), register (duplicate rejected), logout, expiry after the token lifetime (lab step 22) and the CORS misconfiguration (lab step 20: the console shows "blocked by CORS policy").
- Not tested: the final HTTPS-in-the-browser run with your own mkcert certificates (that needs the trust step on your machine).

## Lab 9: login with Google (OAuth / OpenID Connect)

Users can click "Continue with Google" instead of typing a password. **I could not try a real Google sign-in** (it needs your Google account and a client id
of your own), so the part that touches Google is tested with forged tokens against Google's real public keys, and the rest with a stand-in for Google's verification (see "What was tested").
Without a client id the app runs exactly as before: the button is replaced by a note, and `POST /api/auth/google` answers `503 Google login is not configured`.

### Part I: create the Google client id (you do this, once)

This is your Google account, so it is not something to automate. Summary of the lab's steps (the screenshots are in the Lab 9 PDF):

1. Sign in at <https://console.cloud.google.com> with your `@ku.th` account and create a project (for example "Restaurant App").
2. **APIs & Services > OAuth consent screen** (now "Google Auth Platform"): *Get started*, app name, your e-mail as support e-mail, audience **Internal** (only people in your organization), contact e-mail, *Create*.
3. **Clients > Create client**: type **Web application**, any name.
4. **Authorized JavaScript origins**: add `https://localhost:3001` (exactly this, with `https`). Authorized redirect URIs: leave empty (this flow does not use any).
5. Copy the **Client ID** (`....apps.googleusercontent.com`). The *client secret* is not needed and must not go into this project: Google's ID token is verified with Google's public keys.
6. Put the client id in **two** places, then restart both apps (Google can take a few minutes to start accepting a new client):
   - backend `restaurant/src/main/resources/.env`: `GOOGLE_CLIENT_ID=...`
   - frontend `restaurant-frontend/.env.local`: `VITE_GOOGLE_CLIENT_ID=...`

Optional: `GOOGLE_ALLOWED_DOMAIN=ku.th` in the backend `.env` makes the **server** accept only accounts of that domain, whatever the consent-screen setting.
Then open <https://localhost:3001/login> (Firefox is the lab's suggestion if Chrome complains about the certificate) and use the Google button. The first login creates the account.

### How it works

```text
[React]  user clicks "Continue with Google"
   |  Google Identity Services (script from accounts.google.com) signs the user in at Google
   v
[React]  receives the Google ID token ("credential", a JWT signed by Google)
   |  POST /api/auth/google  { "credential": "..." }
   v
[Spring] verifies the token with Google's public keys, finds or creates the user (username = e-mail),
         makes OUR OWN JWT and puts it in the same HttpOnly "__Host-token" cookie as the password login
   v
[React]  every later request carries the cookie automatically (/api/restaurants, /api/auth/me, ...)
```

The Google token is used once and never stored in the browser. After the first step both ways of logging in are the same code, so logout, expiry, roles, CORS and logging all behave the same.

### Backend

| File | Change |
| --- | --- |
| `pom.xml` | `google-api-client` 2.9.4 (the lab says 2.9.2; this is the current release) |
| `dto/GoogleAuthRequest` | `credential`, required, at most 4096 characters |
| `service/GoogleLoginService` | verifies the ID token and returns `{email, name}` (details below) |
| `entity/User` | new `provider` field: `LOCAL` or `GOOGLE`. Rows from before Lab 9 have none, which means `LOCAL` (Hibernate adds the column by itself; tested on a database that already had users) |
| `UserService.findOrCreateGoogleUser` | the user whose username is the verified e-mail address; created on the first login |
| `AuthenticationController` | `POST /api/auth/google`; login and Google login share one helper, so the cookie is identical |
| `SecurityConfig`, `JwtCookieAuthFilter` | `POST /api/auth/google` is public and ignores a stale cookie |
| `application.properties`, `.env` | `google.clientId=${GOOGLE_CLIENT_ID:}` and `google.allowed-domain=${GOOGLE_ALLOWED_DOMAIN:}`, both optional |

**What Google's library checks** (signature against Google's keys, issuer, **audience = our client id**, so a token made for another app is refused, and expiry),
**and what this project adds on top:**
- The e-mail must be **verified by Google** (`email_verified`). An unverified address is only a claim.
- Optional domain restriction on the server (`GOOGLE_ALLOWED_DOMAIN`): needs the `hd` claim to match and the address to end with that domain.
- The e-mail is lower-cased, so one address is one account.
- Every refusal is the same `401 Invalid Google login`, whatever the reason; the real reason goes to the log (`Failed login attempt [Google]: ...`), never the token.
- Google not reachable (its keys cannot be downloaded) is a `503`, not a wrong login, and password login keeps working.

**Problems in the lab's code that were fixed:**

| Lab code | Problem | Here |
| --- | --- | --- |
| Google users get the password `"NO_PASSWORD"` | anyone could log in as **any** Google user through the normal password login, with that password | a random 256-bit password that nobody knows (tested: `NO_PASSWORD` and other guesses fail) |
| `findByUsername(email)`, any provider | someone could sign up with another person's e-mail address as a username and a password they know; when the real owner later used Google they would land in the attacker's account | signup no longer allows `@` in usernames, **and** a Google login refuses an existing account that is not a Google account |
| e-mail used without `email_verified` | an unverified address could become an identity | must be verified |
| a new `GoogleIdTokenVerifier` for every request | downloads Google's public keys on every login | built once and reused |
| `throws Exception`; failures become 500 | an unreachable Google looks like a server bug; odd tokens may leak errors | 401 for bad tokens, 503 for Google being unavailable |
| cookie built a second time with a fixed 1 hour | can drift from the token lifetime | the same helper as the password login |
| `console.log("Google Response:", response)` in the frontend | writes the ID token (a credential) to the console | not logged |
| button set up in `useEffect` only if `window.google` already exists | the Google script is `async`, so on a normal page load it often is not ready and **no button appears** | waits for the script's `load` event; never two buttons |

Not done, and why: the lab's `npm install google-one-tap` is skipped, because nothing imports it (the button uses the script from `index.html`).
**Known limit:** the Google ID token has no `nonce` check, so a token stolen from the browser could be replayed to this API during its own short lifetime (about an hour).
Binding the login to a one-time nonce from the server (the `nonce` option of Google Identity Services) would close that.

### Frontend

`index.html` loads the Google script; `components/GoogleLoginButton.jsx` renders the button and posts the credential to `/api/auth/google`; `pages/Login.jsx` shows it under the password form.
After a Google login `Restaurant.jsx` greets you with your e-mail address, as in the lab. The Register page now tells you that usernames cannot contain `@`.

### What was tested

- **Unit tests** (`GoogleLoginServiceTest`, 11): verified e-mail required, missing/oversized/odd e-mail, library rejection, verification error, garbage input (Google not even asked), Google unreachable, switched off, domain restriction.
- **Integration tests** (`GoogleLoginFlowTest`, 12, Google's verification replaced by a stand-in): account created with provider `GOOGLE` and an Argon2 hash, the same cookie as the password login, `/me` and the API work with it, second login reuses the account, admin role, `NO_PASSWORD` login refused, different random passwords, an existing password account is not taken over, signup cannot use an e-mail as a username, 401 / 503 / 400 cases. Total: 45 tests with the earlier ones.
- **Live, against the real server and Google's real public keys:** forged tokens (signed with my own key but claiming to be Google, also expired, `alg: none`, garbage, truncated) are all refused with `401`, no cookie, no account; not configured gives `503` while password signup/login still work; Google unreachable (JVM proxy to a dead port) gives `503`.
- **Browser:** the login page shows exactly one Google button (the iframe from accounts.google.com) with no console errors, and the "not configured" note without a client id. The Lab 4, 6 and 7 scripts still pass (46 + 47 + 27 checks).
- **Not tested:** an actual Google sign-in (consent screen, real token from Google). After you add your client id, try it and check the backend log for `... has successfully logged in ... using [GOOGLE]`.

## Restaurant endpoints

Base path: `/api`. All of these need the login cookie (Lab 8). Ids are UUIDs.

| Method | Path | Role | Description |
| --- | --- | --- | --- |
| GET | `/api/restaurants` | user, admin | One page of restaurants (`offset`, `pageSize`, `sortBy`, see Lab 6) |
| POST | `/api/restaurants` | admin | Create a restaurant (JSON body: `name` (unique), `rating` 1-5, `location`) |
| GET | `/api/restaurants/{id}` | user, admin | Get one restaurant by id |
| PUT | `/api/restaurants` | admin | Update a restaurant (JSON body includes `id`) |
| DELETE | `/api/restaurants/{id}` | admin | Delete a restaurant |
| GET | `/api/restaurants/name/{name}` | user, admin | Find a restaurant by name |
| GET | `/api/restaurants/location/{location}` | user, admin | List restaurants at a location |
