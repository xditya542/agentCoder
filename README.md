# AgentCoder — Multi-Agent Coding Assistant

AgentCoder is a full-stack AI web application where four specialized agents work together to turn a plain-English prompt into tested, working code — and can also review code you paste in.

**Live demo:** https://agent-coder-eight.vercel.app/
*(Free-tier backend — the first load after idle time can take a minute or two to wake up.)*

## How it works

1. **Planner Agent** — reads your prompt, creates a technical plan and picks the target language (or uses the one you selected).
2. **Coder Agent** — writes the code from the plan.
3. **Sandbox** — actually runs the code in an isolated sandbox and captures the real output or error.
4. **Reviewer Agent** — checks the code against the execution result. If something is wrong, the code goes back to the Coder with feedback. This loop runs at most **3 iterations**.

Every step is streamed live to the browser, so you can watch each agent work in real time.

## Features

- **Prompt to tested code** — describe what you want, get code that has actually been executed, with real output.
- **Check My Code** — paste your own code, pick a language, and get a score out of 10, a list of issues, the execution result, and a fixed version.
- **Language select** — Auto, Java, Python, C++, C, JavaScript, TypeScript, Go, Rust, PHP, Ruby, C#.
- **Live agent status** — watch Planner, Coder, Sandbox and Reviewer work step by step (Server-Sent Events).
- **HTML preview** — generated HTML/CSS pages can be previewed right in the app.
- **Email OTP verification** — fake emails cannot register; signup is verified with a one-time code sent to your inbox.
- **JWT authentication** — stateless login with BCrypt-hashed passwords.
- **Run history** — every run and code check is saved to your account.

## Tech stack

| Layer | Technology |
|---|---|
| Backend | Java 17, Spring Boot 3.3.5, Spring Security (JWT), Spring Data JPA |
| AI agents | LangChain4j with an OpenAI-compatible LLM API (Groq, `openai/gpt-oss-120b`) |
| Code execution | Judge0 → Piston → Wandbox fallback chain |
| Frontend | React 18 + Vite, plain CSS |
| Database | PostgreSQL (Neon) |
| Deployment | Render (backend, Docker), Vercel (frontend) |
| Email | Brevo API for OTP emails in production, Gmail SMTP locally |

## Project structure

```
agentCoder/
├── backend/          # Spring Boot API
│   └── src/main/java/com/agentcoder/
│       ├── config/       # Security, JWT, CORS, LLM beans
│       ├── controller/   # REST endpoints (auth, agent runs, code check)
│       ├── dto/          # Request/response shapes
│       ├── entity/       # JPA entities (User, ChatSession, AgentMessage)
│       ├── repository/   # Spring Data JPA repositories
│       └── service/
│           ├── agents/   # Planner, Coder, Reviewer, CodeChecker (@AiService)
│           ├── OrchestratorService.java  # the multi-agent loop (MAX_ITERATIONS = 3)
│           ├── SandboxService.java       # Judge0 → Piston → Wandbox execution
│           └── CodeCheckService.java     # Check My Code
└── frontend-react/   # React + Vite UI
    └── src/
        ├── components/   # Landing, Login/OTP, Dashboard, Check Code, History
        └── api.js        # all backend calls in one place
```

## Run it locally

**Prerequisites:** Java 17, Docker Desktop, Node.js LTS, and a free Groq API key.

### 1. Database

```powershell
cd backend
docker compose up -d
```

### 2. Backend

Open `backend/pom.xml` in IntelliJ as a project (trust it, select JDK 17), then in **Run → Edit Configurations** add these environment variables:

```
LLM_API_KEY=YOUR_GROQ_API_KEY
LLM_MODEL=openai/gpt-oss-120b
JWT_SECRET=YOUR_OWN_LONG_RANDOM_SECRET
MAIL_USERNAME=YOUR_GMAIL
MAIL_PASSWORD=YOUR_GMAIL_APP_PASSWORD
```

Run `AgentCoderApplication`. The backend starts on `http://localhost:8080`.
*(Without mail settings, OTP codes are printed in the console for local testing.)*

### 3. Frontend

```powershell
cd frontend-react
npm install
npm run dev
```

Open `http://localhost:5173`, sign up, verify the OTP, and run your first prompt.

## API overview

| Endpoint | Description |
|---|---|
| `POST /api/auth/register` | Register and send email OTP |
| `POST /api/auth/verify-otp` | Verify OTP, receive JWT |
| `POST /api/auth/resend-otp` | Resend OTP (60s cooldown) |
| `POST /api/auth/login` | Login, receive JWT |
| `POST /api/agent/run` | Run the multi-agent loop (SSE stream) |
| `POST /api/agent/check-code` | Check pasted code: score, issues, fixed code |
| `GET /api/agent/sessions` | Your run history |
| `GET /api/agent/sessions/{id}` | One run with all agent messages |

## Notes

- The sandbox tries Judge0 first, then Piston, then Wandbox (free, no key). If every sandbox is unreachable, the Reviewer falls back to a static code review instead of failing the run.
- The free LLM tier has a per-minute token limit, so back-to-back runs may need a short wait.

## Author

Built by **Aditya Kumar** — BE (AI & ML) student, ISBM College of Engineering, Pune.
