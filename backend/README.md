# Multi-Agent Coding Assistant — Backend

Java 17 · Spring Boot 3.3 · Spring Security (JWT) · Spring Data JPA (PostgreSQL) · LangChain4j · Judge0 CE

## Architecture

```
User prompt
   │
   ▼
PlannerAgent ──► structured plan + target language + example stdin
   │
   ▼
CoderAgent ────► single-file program
   │
   ▼
SandboxService ─► Judge0 CE compile/run (untrusted code never runs on this host)
   │
   ▼
ReviewerAgent ─► approved? ── yes ──► COMPLETED
                    │
                    no / sandbox errors
                    └──► back to CoderAgent with error logs (max 3 rounds) ──► FAILED
```

Every transition (`PLANNING`, `CODING`, `TESTING`, `FIXING`, `COMPLETED`, `FAILED`)
is saved as an `AgentMessage` and streamed live to the client via Server-Sent Events.

## Folder structure

```
backend/
├── pom.xml
├── docker-compose.yml          # local PostgreSQL
├── .env.example
└── src/main/java/com/agentcoder/
    ├── AgentCoderApplication.java
    ├── config/                 # SecurityConfig, JwtService, JwtAuthenticationFilter,
    │                           # CorsConfig, LangChain4jConfig, AsyncConfig
    ├── entity/                 # User, ChatSession, AgentMessage (+ enums)
    ├── repository/             # Spring Data JPA repositories
    ├── dto/                    # Auth + agent request/response records
    ├── exception/              # ApiException, GlobalExceptionHandler
    ├── service/
    │   ├── agents/             # PlannerAgent, CoderAgent, ReviewerAgent (@AiService)
    │   ├── AuthService.java
    │   ├── SandboxService.java # Judge0 CE REST client
    │   └── OrchestratorService.java  # stateful loop + SseEmitter streaming
    └── controller/             # AuthController, AgentController
```

## Run locally

1. Start PostgreSQL: `docker compose up -d`
2. Start Judge0 CE (or use the RapidAPI-hosted Judge0 and set `JUDGE0_API_KEY`/`JUDGE0_API_HOST`):
   follow https://github.com/judge0/judge0 — it listens on `http://localhost:2358` by default.
   If Judge0 is down, runs still complete via static review and say so in the final event.
3. Set environment variables (see `.env.example`), at minimum `LLM_API_KEY` and `JWT_SECRET`.
4. Run: `mvn spring-boot:run`

LLM provider is OpenAI-compatible, so Groq (default), Gemini, or OpenAI all work by
changing `LLM_BASE_URL` + `LLM_MODEL` + `LLM_API_KEY` — no code change.

## API

| Method | Endpoint | Auth | Description |
|---|---|---|---|
| POST | `/api/auth/register` | — | `{name, email, password}` → `{token, ...}` |
| POST | `/api/auth/login` | — | `{email, password}` → `{token, ...}` |
| GET | `/api/auth/me` | Bearer | Current user |
| POST | `/api/agent/run` | Bearer | `{prompt, title?}` → SSE stream of `agent-event` |
| GET | `/api/agent/sessions` | Bearer | Your past runs |
| GET | `/api/agent/sessions/{id}` | Bearer | One run with all agent messages |

### Example

```bash
TOKEN=$(curl -s -X POST localhost:8080/api/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"name":"Aditya","email":"aditya@example.com","password":"password123"}' | jq -r .token)

curl -N -X POST localhost:8080/api/agent/run \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"prompt":"Write a Java program that reads n and prints the first n Fibonacci numbers"}'
```

Each SSE event looks like:

```
event:agent-event
data:{"sessionId":"...","status":"TESTING","agentName":"SandboxService","message":"Sandbox run succeeded.","code":"...","output":"Judge0 status: Accepted\nStdout:\n...","iteration":1,"timestamp":"..."}
```

> Browser note: `EventSource` cannot send an `Authorization` header.
> Consume `/api/agent/run` with `fetch()` and a `ReadableStream` reader instead.

## Guardrails

- `OrchestratorService.MAX_ITERATIONS = 3` — the fix loop always terminates.
- Generated code only ever executes inside Judge0's sandbox.
- Sessions/messages are scoped to the owning user; other users' sessions return 404.
- Passwords are BCrypt-hashed; JWTs are HS256 with a ≥32-char secret from the environment.
