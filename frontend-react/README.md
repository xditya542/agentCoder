# AgentCoder — React Frontend

React frontend for the Multi-Agent Coding Assistant, with a 3-page flow:

- **Page 1 — Landing:** project name and details, with **Login / Signup** buttons in the top corner and cards for the four agents.
- **Page 1(a)/(b) — Login / Signup:** separate screens. The demo account is prefilled. Signup sends a 6-digit OTP to the email; enter it on the Email Verification screen (Resend Code has a 60-second countdown) to finish signup.
- **Page 2 — Prompt page:** greeting, **Example Prompts** on the left, the **Prompt** box and **Run Agent** button on the right, plus **History** of previous runs.
- **Page 3 — Result page:** opens when a run starts — **A1, A2, A3, A4** agent boxes with live status, generated code, output, and HTML preview.

The Spring Boot backend must be running first; the frontend connects to it at
`http://localhost:8080` by default.

---

## Before you start (backend)

1. Open **Docker Desktop** and wait until the engine is running.
2. Open the backend project in IntelliJ and run this in the Terminal:

   ```powershell
   docker compose up -d
   ```

3. Click the green **Run** button in IntelliJ. The console should show:

   ```text
   Started AgentCoderApplication
   ```

   This means the backend is running at `http://localhost:8080`.

## Run the frontend (Windows, step by step)

### Step 1 — Install Node.js (first time only)
1. Open https://nodejs.org in your browser.
2. Download and install the **LTS** version (Next, Next, Finish).
3. Verify in PowerShell:

   ```powershell
   node -v
   npm -v
   ```

   Both commands should print a version number.

### Step 2 — Unzip
Unzip `agentcoder-react-frontend.zip`. You will get a `frontend-react` folder.

### Step 3 — Open a terminal in the folder
1. Open the `frontend-react` folder.
2. Type `powershell` in the address bar and press Enter.

### Step 4 — Install packages (first time only, 1-2 minutes)

```powershell
npm install
```

### Step 5 — Start the frontend

```powershell
npm run dev
```

The terminal will show something like:

```text
VITE ready
Local: http://localhost:5173/
```

### Step 6 — Open in the browser
Open **http://localhost:5173** in Chrome.

The landing page will appear. Click **Login** — the demo email and password
(`aditya@example.com` / `password123`) are prefilled. Then enter a prompt,
click **Run Agent**, and watch the four agents work live on the result page.

> To stop the frontend, press **Ctrl + C** in the terminal.
> Next time, only Step 5 (`npm run dev`) is needed; do not run `npm install` again.
> If port 5173 is already in use, Vite uses port 5174 — open the `Local:` address shown in the terminal.

---

## Troubleshooting

| Problem | Fix |
| --- | --- |
| "Cannot connect to the backend" | The backend is not running. Check Docker Desktop and IntelliJ Run; the console must show `Started AgentCoderApplication`. |
| "Incorrect email or password" on login | The demo account may not be registered yet — create the account from the **Signup** page first, then log in. |
| OTP email not received | Check the spam folder. If `MAIL_USERNAME`/`MAIL_PASSWORD` are not set in the backend, it runs in DEV MODE and prints the OTP in the IntelliJ console. |
| `npm` is not recognized | Node.js is not installed, or the terminal is old. Install Node.js LTS and open a new PowerShell window. |
| Port 5173 is busy | Vite automatically uses another port (5174). Open the `Local:` address shown in the terminal. |
| Session expired | The token is old. Simply log in again. |

## Project structure

```text
frontend-react/
|-- index.html
|-- package.json
|-- vite.config.js
|-- .env.example
`-- src/
    |-- main.jsx
    |-- App.jsx                  Page navigation: landing / login / signup / prompt / result
    |-- api.js                   All backend API calls
    |-- styles.css
    `-- components/
        |-- LandingPage.jsx      Page 1 — landing page
        |-- LoginPage.jsx        Page 1(a)/(b) — login / signup
        |-- Dashboard.jsx        Page 2 (prompt) and Page 3 (result)
        |-- AgentTimeline.jsx    A1-A4 live agent boxes
        |-- CodePanel.jsx        Generated code, output, HTML preview
        `-- HistoryPanel.jsx     Previous runs and session details
```

## Backend API used by this frontend

- `POST /api/auth/login`, `POST /api/auth/register`, `POST /api/auth/verify-otp`, `POST /api/auth/resend-otp`, `GET /api/auth/me`
- `POST /api/agent/run` (live SSE stream)
- `GET /api/agent/sessions`, `GET /api/agent/sessions/{id}`

The backend base URL defaults to `http://localhost:8080`. To change it, create
a `.env` file (see `.env.example`) and set `VITE_API_BASE_URL`.
