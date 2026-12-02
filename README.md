# URL Shortener

A serverless URL shortener (like bit.ly) with click tracking, written in **Java 21** for **AWS Lambda**, **API Gateway** and **DynamoDB**.

Paste a long link, get a short one like `/JYvqG3x`. Opening the short link redirects to the original URL, and every click is counted.

<p>
  <img src="docs/screenshot-desktop-dark.png" alt="The web page in dark mode showing a shortened link with 3 clicks" width="468">
  &nbsp;
  <img src="docs/screenshot-mobile-light.png" alt="The web page in light mode at phone width" width="250">
</p>

> **Status:** runs locally with one command and is covered by 140 tests. The AWS SAM template is included, but this project is **not deployed**. See [Deploying](#deploying-not-done).

---

## API

| Method | Path | Success | Errors |
|---|---|---|---|
| `POST` | `/shorten` with body `{"url": "https://..."}` | **201** with `code`, `shortUrl`, `originalUrl`, `createdAt` and a `Location` header | **400** invalid JSON or URL, **503** no free code after 5 tries |
| `GET` | `/{code}` | **302** redirect to the original URL, `Cache-Control: no-store` | **404** unknown code |
| `GET` | `/stats/{code}` | **200** with `code`, `originalUrl`, `createdAt`, `clicks` | **404** unknown code |
| `GET` | `/` | **200** the web page | |

Example:

```bash
curl -i -X POST http://localhost:8080/shorten -H "Content-Type: application/json" -d '{"url":"https://example.com/a/very/long/path"}'
```

```http
HTTP/1.1 201 Created
Location: http://localhost:8080/cpzzzxQ
Content-Type: application/json

{"code":"cpzzzxQ","shortUrl":"http://localhost:8080/cpzzzxQ","originalUrl":"https://example.com/a/very/long/path","createdAt":"2026-12-01T02:13:45.409901800Z"}
```

---

## Architecture

```mermaid
flowchart LR
    client["Browser or curl"] --> apigw["API Gateway (HTTP API)"]
    apigw -->|"GET /"| home["HomeHandler"]
    apigw -->|"POST /shorten"| shorten["ShortenHandler"]
    apigw -->|"GET /{code}"| redirect["RedirectHandler"]
    apigw -->|"GET /stats/{code}"| stats["StatsHandler"]
    shorten --> service["UrlService"]
    redirect --> service
    stats --> service
    service --> repo["DynamoUrlRepository"]
    repo --> table[("DynamoDB table: urls")]
```

Each route is its own Lambda function, defined in [`template.yaml`](template.yaml) (AWS SAM). The code is split into layers that only depend downward:

| Layer | Package | Classes | Job |
|---|---|---|---|
| HTTP | `handler` | `ShortenHandler`, `RedirectHandler`, `StatsHandler`, `HomeHandler` | Turn API Gateway events into calls, and results or exceptions into status codes |
| Logic | `service` | `UrlService`, `CodeGenerator`, `UrlValidator` | Validate, generate codes, retry on collisions |
| Data | `repo` | `UrlRepository` (interface), `DynamoUrlRepository` | Conditional writes, atomic click counter |
| Model | `model` | `UrlMapping` | One table row: `code`, `originalUrl`, `createdAt`, `clicks` |

Because `UrlService` only knows the `UrlRepository` interface, its unit tests use a fake repository, and the integration tests use a real (local) DynamoDB.

---

## Design decisions

**Random codes + conditional write, not a counter.**
Codes are 7 random characters from `0-9a-zA-Z` (base62), so there are 62^7 ≈ 3.5 trillion possibilities. A counter would need one shared number that every Lambda instance updates, which is shared state and a bottleneck, and its codes are guessable. Instead, each code is saved with the condition `attribute_not_exists(code)`. If two requests ever pick the same code, DynamoDB accepts the first and rejects the second, which simply tries a new code (up to 5 times). Codes come from `SecureRandom`, so they can't be predicted.

**302, not 301.**
Browsers cache a `301 Moved Permanently`, so repeat clicks would skip the server and never be counted. A `302` plus `Cache-Control: no-store` makes every click reach the server.

**Atomic click counter, one round trip per redirect.**
A redirect runs a single `UpdateItem` with `ADD clicks 1`, the condition `attribute_exists(code)`, and `ReturnValues=ALL_NEW`. That one call checks that the code exists, increments the count atomically, and returns the original URL. A "read the count, add 1, write it back" approach loses clicks under concurrent load. A test with 8 threads and 200 clicks proves this version doesn't.

**DynamoDB.**
Every lookup is by a single key (the code), with no joins or complex queries, which is exactly what a key-value store does best. The table uses on-demand billing, and only the key is declared, since DynamoDB is schemaless.

**Least-privilege IAM.**
Each Lambda only gets the DynamoDB actions it needs, on this table only. Shorten can only `PutItem`, Redirect can only `GetItem`/`UpdateItem`, Stats can only `GetItem`, and the page handler gets no database access.

**Small, fast Lambdas.**
The AWS SDK uses the lightweight `url-connection-client` instead of the default Apache/Netty clients. The DynamoDB client is created once per Lambda container and reused across requests. The jar is one shaded "fat jar", with the SDK's `META-INF/services` files merged correctly.

**Safe input and errors.**
Only `http`/`https` URLs with a host, up to 2048 characters, are accepted (no `javascript:`, `file:`, `data:` or `ftp:`). Impossible codes like `favicon.ico` are rejected before touching the database. Unexpected errors return a generic `500` and are logged with the full stack trace, so internal details never reach the client.

**A strict Content-Security-Policy on the page.**
The page's inline script and styles are allowed by their **SHA-256 hashes**, computed when the handler loads, instead of `'unsafe-inline'`. Any injected script would have a different hash and be blocked. The page also only writes text with `textContent` (never `innerHTML`), can only call its own origin, and can't be framed.

---

## Running it locally

Requirements: **JDK 21 or newer**. Nothing else: no Maven install, no AWS account, no Docker.

```bash
./mvnw test-compile exec:exec
```

On Windows Command Prompt or PowerShell, use `mvnw.cmd` instead of `./mvnw`.

Then open **http://localhost:8080**, or use curl:

```bash
curl -i -X POST http://localhost:8080/shorten -H "Content-Type: application/json" -d '{"url":"https://example.com"}'
```

```bash
curl -i http://localhost:8080/<code>
```

```bash
curl -i http://localhost:8080/stats/<code>
```

How it works: [`LocalServer`](src/test/java/com/adam/shortener/handler/LocalServer.java) uses Java's built-in HTTP server to turn each request into the same event API Gateway would send, then calls the real Lambda handlers. Those use the real service and repository, backed by [DynamoDB Local](https://docs.aws.amazon.com/amazondynamodb/latest/developerguide/DynamoDBLocal.html) running in the same process. Data is kept in memory and resets on restart. The local server lives in the test sources, so it's never packaged into the Lambda jar.

---

## Testing

```bash
./mvnw test
```

**140 tests**, all passing:

| Kind | Tests | What they cover |
|---|---|---|
| Unit | 123 | Code generator (length, alphabet, uniqueness over 20,000 codes), URL validator (31 good and bad cases), service logic with a Mockito fake repository (retry, give up after 5, click vs. stats), each handler's status codes, headers and error bodies, the page's security headers |
| Integration | 14 | The DynamoDB repository and full handler → service → DynamoDB flow against DynamoDB Local: no overwrite on collision, unknown codes create nothing, 200 concurrent clicks all counted, a real collision retried with a new code |
| End-to-end over HTTP | 3 | Real HTTP requests to the local server: shorten → redirect → stats, the page, wrong methods and paths |

**Checking the tests themselves.** After each part was built, bugs were deliberately planted in the code one at a time (off-by-one errors, a missing condition on the database write, a read-modify-write click counter, a 301 instead of a 302, a weaker security policy, and so on) to confirm that a test fails. Out of **73 planted bugs, 68 were caught on the first try**. The 5 misses each led to a fix:
- 3 pointed at dead code (checks another layer already does), which was deleted.
- 1 showed a test timeout that couldn't stop an infinite loop. It now runs on a separate thread.
- 1 showed a missing test for a specific error message.

**Testing by hand** in a real browser caught one bug the unit tests missed: on Windows, the HTML file had CRLF line endings. Browsers normalize those to LF before hashing inline scripts, so the Content-Security-Policy hashes didn't match and the browser blocked the page's script and styles. The handler now normalizes line endings before hashing, and a test reproduces the browser's behaviour.

Verified on JDK 25 (compiling for Java 21) on Windows 11.

---

## Deploying (not done)

The project is built to run on AWS. [`template.yaml`](template.yaml) defines the DynamoDB table, the four Lambda functions, their API Gateway routes and their permissions. Deploying would look like this (requires the AWS CLI, the SAM CLI and an AWS account):

```bash
./mvnw package
```

```bash
sam deploy --guided
```

**This has not been done**, so the template has not been checked with `sam validate` or deployed. `sam deploy` uploads the jar that `./mvnw package` builds (`CodeUri: target/url-shortener.jar`) instead of running `sam build`, which would need a globally installed Maven.

---

## Project structure

```
├── template.yaml                AWS SAM: DynamoDB table, 4 Lambdas, API routes, IAM
├── pom.xml                      Java 21, AWS SDK v2, Jackson, JUnit 5, Mockito, DynamoDB Local
├── mvnw, mvnw.cmd, .mvn/        Maven Wrapper (no Maven install needed)
├── docs/                        Screenshots
└── src/
    ├── main/java/com/adam/shortener/
    │   ├── handler/             Lambda handlers, request/response helpers, wiring
    │   ├── service/             UrlService, CodeGenerator, UrlValidator, exceptions
    │   ├── repo/                UrlRepository, DynamoUrlRepository
    │   └── model/               UrlMapping
    ├── main/resources/          index.html (the web page)
    └── test/java/com/adam/shortener/
                                 Unit, integration and HTTP tests, plus LocalServer
```

---

## What I'd add next

- **Caching hot links** (DynamoDB Accelerator or CloudFront) so popular codes don't hit the database on every click.
- **Rate limiting** with API Gateway throttling, to stop abuse.
- **Custom aliases** (`/my-link`) and **expiring links** with DynamoDB TTL.
- **Lambda SnapStart** to cut Java cold starts.
- **GitHub Actions** to run the tests on every push. The tests need nothing but a JDK, so this is straightforward.

---

## How I used AI

I built this with **[Claude Code](https://claude.com/claude-code)**, Anthropic's AI coding assistant.

- **What I decided:** the project, its scope, the stack (Java on Lambda + API Gateway + DynamoDB), and the main design choices, like random codes with a conditional write instead of a counter, and 302 instead of 301. I split the work into small blocks, each ending in something testable.
- **What the AI did:** Claude Code wrote the code and tests block by block, ran the test suite after every change, planted bugs to check that the tests catch them, and used the app in a browser to test it by hand.
- **What I did after each block:** checked the result and made the commit myself.

The AI also made mistakes that the process caught: a heavy HTTP client it had missed excluding from the jar, a test timeout that couldn't stop an infinite loop, and the CSP line-ending bug described above. Each was found by a test, a planted bug or the hand test, and is fixed.
