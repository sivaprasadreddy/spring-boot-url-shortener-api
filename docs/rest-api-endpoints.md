# URL Shortener – REST API Endpoints

Base URL (local): `http://localhost:8080`
Content type: `application/json` (request and response)
OpenAPI / Swagger UI: `GET /swagger-ui/index.html`, spec at `GET /v3/api-docs`

---

## 0. Conventions

### Authentication
- Stateless JWT (RS256, issuer `SivaLabs`, valid for 7 days by default — `app.jwt.expires-in-seconds=604800`).
- Get a token from `POST /api/login`, then send it on every protected request:
  ```
  Authorization: Bearer <token>
  ```
- The admin endpoint needs a user with role `ROLE_ADMIN`.

### Pagination
Paginated endpoints take an optional `page` query parameter (**1-based**, default `1`).
The page size is fixed by the server (`app.page-size`, default `10`). Results are sorted by `createdAt` descending.

`PagedResult<T>` response shape:
```json
{
  "data": [ /* T items */ ],
  "pageNumber": 1,
  "totalPages": 3,
  "totalElements": 25,
  "isFirst": true,
  "isLast": false,
  "hasNext": true,
  "hasPrevious": false
}
```

### ShortUrlDto
```json
{
  "id": 1,
  "shortKey": "rs1Aed",
  "originalUrl": "https://www.sivalabs.in/code-simple-spring-boot-application",
  "isPrivate": false,
  "createdBy": { "id": 1, "name": "Administrator" },
  "clickCount": 12,
  "createdAt": "2026-12-06T10:15:30",
  "expiresAt": "2027-01-05T10:15:30"
}
```
- `createdBy` is `null` for URLs created anonymously.
- `expiresAt` is `null` when the URL never expires.

### Error responses
All errors raised inside controllers/services are rendered by
[`error-handling-spring-boot-starter`](https://github.com/wimdeblauwe/error-handling-spring-boot-starter).
Because `error.handling.http-status-in-json-response=true`, every body includes `httpStatus`.

Base shape:
```json
{
  "code": "ERROR_CODE",
  "message": "Human readable message",
  "httpStatus": 400
}
```

| Status | `code` | When |
|---|---|---|
| 400 | `VALIDATION_FAILED` | Bean validation fails on a `@Valid` request body (adds a `fieldErrors` array) |
| 400 | `MESSAGE_NOT_READABLE` | Malformed / unparseable JSON body |
| 400 | `ARGUMENT_TYPE_MISMATCH` | Query/path parameter of the wrong type (e.g. `?page=abc`) |
| 400 | `BAD_REQUEST` | `InvalidURLException` (malformed/unreachable URL) or `BadRequestException` |
| 401 | `BAD_CREDENTIALS` | Wrong email/password on login |
| 401 | — (**empty body**) | Missing/invalid/expired JWT on a protected endpoint. Rejected by the Spring Security filter chain (`HttpStatusEntryPoint`) before the starter runs. |
| 403 | `ACCESS_DENIED` | Regular user deleting short URLs they don't own |
| 403 | — (**empty body**) | Non-admin calling `/api/admin/**`. Rejected by the security filter chain. |
| 404 | `RESOURCE_NOT_FOUND` | `ResourceNotFoundException` |
| 409 | `CONFLICT` | Registering an email that already exists |
| 500 | `INTERNAL_SERVER_ERROR` | Unexpected failure |

Validation error example (400):
```json
{
  "code": "VALIDATION_FAILED",
  "message": "Validation failed for object='registrationRequest'. Error count: 1",
  "httpStatus": 400,
  "fieldErrors": [
    {
      "code": "INVALID_EMAIL",
      "property": "email",
      "message": "Invalid email address",
      "rejectedValue": "abc",
      "path": "email"
    }
  ]
}
```
Field error codes come from the constraint annotation: `@NotBlank` → `REQUIRED_NOT_BLANK`,
`@NotEmpty` → `REQUIRED_NOT_EMPTY`, `@Email` → `INVALID_EMAIL`.

---

## Endpoint Summary

| Group | Method | Path | Auth | Success |
|---|---|---|---|---|
| Users | POST | `/api/users` | Public | 201 |
| Users | POST | `/api/login` | Public | 200 |
| Short URLs | GET | `/api/short-urls` | Public | 200 |
| Short URLs | POST | `/api/short-urls` | Public / Bearer | 201 |
| Short URLs | GET | `/api/my-urls` | Bearer | 200 |
| Short URLs | DELETE | `/api/short-urls` | Bearer | 200 |
| Redirect | GET | `/s/{shortKey}` | Public / Bearer | 302 |
| Admin | GET | `/api/admin/short-urls` | Bearer (ADMIN) | 200 |

---

## 1. Users & Authentication

### 1.1 Register a user
`POST /api/users` — **Public**

Request:
```json
{
  "email": "john@example.com",
  "password": "secret",
  "name": "John Doe"
}
```
| Field | Type | Rules |
|---|---|---|
| email | string | required, not blank, valid email (`"Email is required"`, `"Invalid email address"`) |
| password | string | required, not blank (`"Password is required"`) |
| name | string | required, not blank (`"Name is required"`) |

New users always get `ROLE_USER`.

Response `201 Created`:
```json
{
  "email": "john@example.com",
  "name": "John Doe",
  "role": "ROLE_USER"
}
```

Errors:
- `400` — `VALIDATION_FAILED` (missing/blank fields, invalid email) or `MESSAGE_NOT_READABLE` (malformed JSON).
- `409` — email already registered:
  ```json
  {
    "code": "CONFLICT",
    "message": "Email already exists: john@example.com",
    "httpStatus": 409
  }
  ```

### 1.2 Login
`POST /api/login` — **Public**

Request:
```json
{
  "email": "john@example.com",
  "password": "secret"
}
```
| Field | Type | Rules |
|---|---|---|
| email | string | required, valid email (`"Email is required"`, `"Invalid email"`) |
| password | string | required (`"Password is required"`) |

Response `200 OK`:
```json
{
  "token": "eyJhbGciOiJSUzI1NiJ9...",
  "expiresAt": "2026-12-13T10:15:30Z",
  "email": "john@example.com",
  "name": "John Doe",
  "role": "ROLE_USER"
}
```

Errors:
- `400` — `VALIDATION_FAILED` or `MESSAGE_NOT_READABLE`.
- `401` — unknown email or wrong password:
  ```json
  {
    "code": "BAD_CREDENTIALS",
    "message": "Invalid credentials",
    "httpStatus": 401
  }
  ```

---

## 2. Short URLs

### 2.1 List public short URLs
`GET /api/short-urls?page={page}` — **Public**

| Query param | Type | Default | Description |
|---|---|---|---|
| page | int | 1 | 1-based page number |

Response `200 OK`: `PagedResult<ShortUrlDto>` containing only public (non-private) short URLs.

Errors:
- `400` — `ARGUMENT_TYPE_MISMATCH` when `page` is not an integer.

### 2.2 Create a short URL
`POST /api/short-urls` — **Public** (anonymous) or **Authenticated** (send the Bearer token to own the URL)

Request:
```json
{
  "originalUrl": "https://www.sivalabs.in",
  "isPrivate": false,
  "expirationInDays": 7
}
```
| Field | Type | Rules |
|---|---|---|
| originalUrl | string | required, not blank (`"Original URL is required"`). If it has no `http://`/`https://` prefix, `http://` is added. |
| isPrivate | boolean | optional, default `false`. **Ignored for anonymous requests.** |
| expirationInDays | integer | optional. **Ignored for anonymous requests.** |

Behaviour:
- If `app.validate-original-url=true` (default), the server sends a `GET` to `originalUrl` (5s connect/read timeout); it must return 2xx or 3xx.
- **Anonymous:** `isPrivate=false`, `expiresAt = now + app.default-expiration-days` (default 30), `createdBy = null`.
- **Authenticated:** `isPrivate` honoured; `expiresAt = now + expirationInDays` if > 0, otherwise `null` (never expires); `createdBy` = current user.

Response `201 Created`: `ShortUrlDto`
```json
{
  "id": 42,
  "shortKey": "aB3dE9",
  "originalUrl": "https://www.sivalabs.in",
  "isPrivate": false,
  "createdBy": { "id": 2, "name": "John Doe" },
  "clickCount": 0,
  "createdAt": "2026-12-06T10:15:30",
  "expiresAt": "2026-12-13T10:15:30"
}
```

Errors:
- `400` — `VALIDATION_FAILED` (`originalUrl` missing/blank) or `MESSAGE_NOT_READABLE` (malformed JSON).
- `400` — URL is malformed or unreachable:
  ```json
  {
    "code": "BAD_REQUEST",
    "message": "Invalid URL: http://this-domain-does-not-exist.xyz",
    "httpStatus": 400
  }
  ```
- `401` — Bearer token sent but invalid/expired (empty body).

### 2.3 List my short URLs
`GET /api/my-urls?page={page}` — **Authenticated**

| Query param | Type | Default | Description |
|---|---|---|---|
| page | int | 1 | 1-based page number |

Response `200 OK`: `PagedResult<ShortUrlDto>` with all URLs (public and private) created by the current user.

Errors:
- `401` — missing/invalid token (empty body).
- `400` — `ARGUMENT_TYPE_MISMATCH` when `page` is not an integer.

### 2.4 Delete short URLs
`DELETE /api/short-urls` — **Authenticated**

Request:
```json
{
  "ids": [1, 2, 3]
}
```
| Field | Type | Rules |
|---|---|---|
| ids | array of long | required, not empty |

Behaviour:
- **Admin:** deletes the given IDs whatever their owner. Missing IDs are ignored.
- **Regular user:** deletes only URLs the user owns. If any ID is not owned by the user (or doesn't exist), the request fails with `403` and the transaction is rolled back, so nothing is deleted.

Response `200 OK` — empty body.

Errors:
- `400` — `VALIDATION_FAILED` (`ids` missing or empty) or `MESSAGE_NOT_READABLE` (malformed JSON).
- `401` — missing/invalid token (empty body).
- `403` — some IDs are not owned by the current user:
  ```json
  {
    "code": "ACCESS_DENIED",
    "message": "You don't have permission to delete the given short urls",
    "httpStatus": 403
  }
  ```

---

## 3. Redirect

### 3.1 Resolve a short URL
`GET /s/{shortKey}` — **Public** (send the Bearer token to open your own private URLs)

| Path param | Type | Description |
|---|---|---|
| shortKey | string | The short key, e.g. `aB3dE9` |

Response `302 Found` — always a redirect, never a JSON error:
- **Success:** `Location: <originalUrl>`; `clickCount` goes up by 1.
- **Not found / expired / private and not owned by the caller:**
  `Location: {app.base-url}/not-found` (default `http://localhost:4200/not-found`); `clickCount` stays the same.

Errors:
- `401` — Bearer token sent but invalid/expired (empty body).

---

## 4. Administration

### 4.1 List all short URLs
`GET /api/admin/short-urls?page={page}` — **Admin only** (`ROLE_ADMIN`)

| Query param | Type | Default | Description |
|---|---|---|---|
| page | int | 1 | 1-based page number |

Response `200 OK`: `PagedResult<ShortUrlDto>` with every short URL (public, private, anonymous, expired).

Errors:
- `401` — missing/invalid token (empty body).
- `403` — authenticated user is not an admin (empty body; rejected by the security filter chain).
- `400` — `ARGUMENT_TYPE_MISMATCH` when `page` is not an integer.

---
