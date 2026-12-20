// LandingPage — Page 1.
// Project name and Login/Signup buttons at the top, project details in the
// center, and the four agent (A1-A4) cards below.

const AGENTS = [
  {
    id: 'A1',
    name: 'PlannerAgent',
    desc: 'Understands your prompt, selects the language, and creates a step-by-step plan.',
  },
  {
    id: 'A2',
    name: 'CoderAgent',
    desc: 'Writes complete, clean, and runnable code based on the plan.',
  },
  {
    id: 'A3',
    name: 'Sandbox',
    desc: 'Compiles and runs the code safely in a sandbox and returns the real output.',
  },
  {
    id: 'A4',
    name: 'ReviewerAgent',
    desc: 'Reviews the code and output. If there is an error, it sends the code back to the Coder for correction.',
  },
];

function BrandMark({ small = false }) {
  return (
    <div className={small ? 'brand-mark small-mark' : 'brand-mark'} aria-hidden="true">
      <svg viewBox="0 0 24 24" width={small ? 18 : 26} height={small ? 18 : 26} fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round">
        <polyline points="8 6 3 12 8 18" />
        <polyline points="16 6 21 12 16 18" />
      </svg>
    </div>
  );
}

export default function LandingPage({ user, onLogin, onSignup, onOpenDashboard, onLogout }) {
  return (
    <div className="landing">
      {/* Top bar: project name on the left, Login / Signup on the right */}
      <header className="landing-nav">
        <div className="topbar-brand">
          <BrandMark small />
          <div>
            <b className="topbar-title">
              Agent<span>Coder</span>
            </b>
            <small>Multi-Agent AI</small>
          </div>
        </div>
        <div className="landing-nav-actions">
          {user ? (
            <>
              <span className="landing-user">Namaste, {user.name || user.email}</span>
              <button type="button" className="nav-btn primary" onClick={onOpenDashboard}>
                Open Dashboard
              </button>
              <button type="button" className="nav-btn" onClick={onLogout}>
                Logout
              </button>
            </>
          ) : (
            <>
              <button type="button" className="nav-btn" onClick={onLogin}>
                Login
              </button>
              <button type="button" className="nav-btn primary" onClick={onSignup}>
                Signup
              </button>
            </>
          )}
        </div>
      </header>

      {/* Hero: project name + details */}
      <main className="landing-hero">
        <span className="hero-badge">Multi-Agent AI</span>
        <h1>
          Agent<span>Coder</span>
        </h1>
        <p className="hero-sub">Multi-Agent Coding Assistant</p>
        <p className="hero-detail">
          Enter a prompt — for example, <i>“Write a Java program for Fibonacci numbers”</i> —
          and four AI agents work together: first a plan is created, then the code is
          written, then the code is executed to produce output, and finally the result
          is reviewed. Every step is shown live.
        </p>
        <div className="hero-cta">
          {user ? (
            <button type="button" className="cta-btn" onClick={onOpenDashboard}>
              Open Dashboard →
            </button>
          ) : (
            <>
              <button type="button" className="cta-btn" onClick={onSignup}>
                Get Started — Signup
              </button>
              <button type="button" className="cta-btn ghost" onClick={onLogin}>
                Already have an account? Login
              </button>
            </>
          )}
        </div>
        <p className="hero-tech">
          Java 17 · Spring Boot · LangChain4j · Groq LLM · Judge0 Sandbox · React
        </p>
      </main>

      {/* The four agents */}
      <section className="landing-agents" aria-label="The four agents">
        <h2>Four Agents, One Team</h2>
        <div className="agent-cards">
          {AGENTS.map((a) => (
            <article key={a.id} className="agent-card">
              <span className="agent-id">{a.id}</span>
              <h3>{a.name}</h3>
              <p>{a.desc}</p>
            </article>
          ))}
        </div>
        <p className="landing-flow">
          Prompt → <b>A1 Planner</b> → <b>A2 Coder</b> → <b>A3 Sandbox</b> → <b>A4 Reviewer</b> → Code + Output
        </p>
      </section>

      <footer className="app-foot">
        AgentCoder · Code always runs safely in a sandbox · Agents fix errors automatically (max 3 attempts)
      </footer>
    </div>
  );
}
