# kb-auth-service

Authentication microservice for **Kissan Bandhu** — a multi-microservice agricultural platform for Indian farmers. This service is the single source of truth for identity: it verifies Google Sign-In, issues JWT access tokens, and manages refresh token rotation for every other Kissan Bandhu service (weather, mandi, news, recommend, rag).

> No other microservice issues or refreshes tokens. They only **validate** tokens issued here, via the shared [`kb-common`](https://github.com/Ashutosh-NITH/kb-common) library.

---

## Architecture

<!--
  Add your architecture diagram at docs/architecture.png (or update the path below)
  and it will render here on GitHub.
-->
![Architecture Diagram](images/auth_microservice_system_design.png)

**High-level flow:**

```
Flutter App
    │
    │ 1. Google ID token
    ▼
kb-auth-service ──► Verifies with Google
    │
    │ 2. Issues access token (JWT, short-lived)
    │    + refresh token (opaque, long-lived, stored in DB)
    ▼
Flutter App
    │
    │ 3. Calls other services with access token
    ▼
kb-weather-service / kb-mandi-service / ... ──► Validates JWT via kb-common
    │
    │ 4. On 401 { "error": "TOKEN_EXPIRED" }
    ▼
kb-auth-service /auth/refresh ──► Rotates refresh token, issues new pair
```

---

## Tech Stack

| Layer            | Technology                                  |
|-------------------|----------------------------------------------|
| Language / Runtime | Java 21, Spring Boot 3.5.x                 |
| Auth              | Google Sign-In (OAuth ID token verification) |
| Tokens            | JWT (access) via `jjwt`, opaque refresh tokens (DB-backed, rotated) |
| Database          | PostgreSQL (Neon, serverless)               |
| Shared security   | [`kb-common`](https://github.com/Ashutosh-NITH/kb-common) — `JwtValidator`, `JwtAuthFilter`, `JwtAuthenticationEntryPoint` |
| Build             | Gradle                                       |
| Deployment        | Render (free tier)                          |

---

## Features

- Google Sign-In login (`POST /auth/google`) — creates the user on first login
- JWT access token issuance (short-lived, signed HMAC)
- Refresh token rotation — every refresh revokes the old token and issues a new pair, so a reused/leaked refresh token is detectable and rejected
- Structured `401` error contract shared with every Kissan Bandhu service via `kb-common`:
    - `TOKEN_EXPIRED` — client should refresh and retry
    - `TOKEN_INVALID` — client should force logout
    - `TOKEN_MISSING` — no `Authorization` header sent
- Logout (refresh token revocation)
- Current user lookup (`GET /auth/me`)

---

## Prerequisites

- JDK 21
- Gradle (wrapper included, no local install needed)
- A GitHub Personal Access Token with `read:packages` scope (to pull `kb-common` from GitHub Packages)
- A Neon PostgreSQL connection string
- A Google OAuth Client ID (Web application type)

---

## Environment Variables

| Variable                | Description                                              |
|--------------------------|------------------------------------------------------------|
| `SPRING_DATASOURCE_URL`  | Neon Postgres JDBC connection string                     |
| `SPRING_DATASOURCE_USERNAME` | Neon DB username                                     |
| `SPRING_DATASOURCE_PASSWORD` | Neon DB password                                     |
| `jwt.secret`             | HMAC signing secret for access tokens — **must match** the secret configured in every downstream service (e.g. `kb.security.jwt.secret` in kb-weather-service) |
| `jwt.expiration.ms`      | Access token TTL in milliseconds                         |
| `google.client.id`       | Google OAuth Web Client ID, used to verify ID tokens      |
| `GPR_USER`               | GitHub username, used to pull `kb-common` from GitHub Packages (build-time only) |
| `GPR_TOKEN`              | GitHub PAT with `read:packages` scope (build-time only)   |

`GPR_USER` / `GPR_TOKEN` are **build-time only** — they authenticate Gradle against GitHub Packages while compiling. They are never read by the running application.

---

## Local Setup

### 1. Clone the repo

```bash
git clone https://github.com/Ashutosh-NITH/kb-auth-service.git
cd kb-auth-service
```

### 2. Configure GitHub Packages credentials

`kb-common` is a private dependency hosted on GitHub Packages. Gradle needs credentials to pull it — create a `gradle.properties` file in the project root (already gitignored):

```properties
gpr.user=YOUR_GITHUB_USERNAME
gpr.token=YOUR_GITHUB_PAT_WITH_read:packages_SCOPE
```

Alternatively, export `GPR_USER` / `GPR_TOKEN` as environment variables — but note these only apply to the shell/IDE process that has them set. `gradle.properties` is the more reliable option across terminals and IDEs.

### 3. Set application secrets

Configure the environment variables listed above, either via your IDE's run configuration, a local `.env` loader, or `application-local.yml` (gitignored).

### 4. Run

```bash
./gradlew clean build --refresh-dependencies
./gradlew bootRun
```

Flyway will run migrations automatically against your configured Neon database on startup.

---

## API Endpoints

| Method | Endpoint         | Auth required | Description                                  |
|--------|------------------|:--------------:|-----------------------------------------------|
| POST   | `/auth/google`   | No             | Exchange a Google ID token for an access + refresh token pair |
| POST   | `/auth/refresh`  | No             | Exchange a valid refresh token for a new access + refresh pair (rotates the refresh token) |
| POST   | `/auth/logout`   | No             | Revoke a refresh token                        |
| GET    | `/auth/me`       | Yes            | Return the authenticated user's profile        |

### Token error contract (returned by every Kissan Bandhu service via `kb-common`)

```json
{ "error": "TOKEN_EXPIRED" }
```

| Error code       | Meaning                                  | Client action                |
|-------------------|--------------------------------------------|-------------------------------|
| `TOKEN_EXPIRED`   | Access token signature valid but expired  | Call `/auth/refresh`, retry original request once |
| `TOKEN_INVALID`   | Signature invalid / malformed token       | Force logout                  |
| `TOKEN_MISSING`   | No `Authorization: Bearer` header sent    | Force logout / redirect to login |

---

## Refresh Token Rotation

Every call to `/auth/refresh`:

1. Looks up the refresh token in the database.
2. Rejects it if already revoked or expired.
3. Marks the presented token as **revoked**.
4. Issues a brand-new access token **and** a brand-new refresh token.

This means a refresh token can only ever be used once. If a revoked token is presented again — e.g. because it was leaked and an attacker replayed it after the legitimate client already refreshed — the request is rejected, which is a strong signal that the token was compromised.

---

## Project Structure

```
kb-auth-service/
├── src/main/java/com/kissanbandhu/auth/
│   ├── config/          # SecurityConfig — wires kb-common's JwtAuthFilter & entry point
│   ├── controllers/     # AuthController
│   ├── dto/             # Request/response payloads
│   ├── entity/          # User, RefreshToken
│   ├── repository/      # Spring Data JPA repositories
│   ├── security/        # JwtUtil (token issuance only — validation lives in kb-common)
│   └── services/        # AuthService
├── src/main/resources/
│   ├── application.yml
│   └── db/migration/    # Flyway migrations
├── gradle.properties    # gitignored — GitHub Packages credentials
└── build.gradle
```

---

## Related Repositories

| Repo | Purpose |
|------|---------|
| [`kb-common`](https://github.com/Ashutosh-NITH/kb-common) | Shared JWT validation library consumed by every Kissan Bandhu service |
| `kb-weather-service` | Weather microservice (current / forecast / history) |
| `kb-mandi-service` | Mandi price service *(planned)* |
| `kb-gateway` | API gateway *(planned)* |

---

## Deployment

Deployed on [Render](https://render.com) (free tier). The Docker build pulls `kb-common` from GitHub Packages, so `GPR_USER` / `GPR_TOKEN` must be set as environment variables in the Render service dashboard in addition to the runtime secrets listed above.

**Important:** `jwt.secret` must be identical across every deployed Kissan Bandhu service — tokens signed here are validated independently by each downstream service using the same secret.