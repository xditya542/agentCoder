import { useCallback, useEffect, useRef, useState } from 'react';
import { runAgent, fetchSessions, fetchSessionDetail } from '../api.js';
import AgentTimeline from './AgentTimeline.jsx';
import CodePanel from './CodePanel.jsx';
import HistoryPanel from './HistoryPanel.jsx';
import CheckCodePanel from './CheckCodePanel.jsx';

// Languages the sandbox can run. Value is what the backend expects.
const LANGUAGES = [
  { value: 'auto', label: 'Auto' },
  { value: 'java', label: 'Java' },
  { value: 'python', label: 'Python' },
  { value: 'cpp', label: 'C++' },
  { value: 'c', label: 'C' },
  { value: 'javascript', label: 'JavaScript' },
  { value: 'typescript', label: 'TypeScript' },
  { value: 'go', label: 'Go' },
  { value: 'rust', label: 'Rust' },
  { value: 'php', label: 'PHP' },
  { value: 'ruby', label: 'Ruby' },
  { value: 'csharp', label: 'C#' },
];

const EXAMPLES = [
  { label: 'Fibonacci · Java', prompt: 'Write a Java program that reads n and prints the first n Fibonacci numbers' },
  { label: 'Prime Number · Python', prompt: 'Write a Python program to check if a number is prime' },
  { label: 'Factorial · Java', prompt: 'Write a Java program to find factorial of a number' },
  { label: 'Bubble Sort · Python', prompt: 'Write a Python program for bubble sort' },
  { label: 'Palindrome · Java', prompt: 'Write a Java program to check if a string is palindrome' },
  { label: 'HTML Page · Python', prompt: 'Write a Python program that prints a complete HTML page with a heading "My College" and a table of 3 students with name and marks, with CSS styling' },
];

// Dashboard — Page 2 and Page 3:
//   Page 2 (home): greeting, example prompts on the left, prompt box on the
//                  right with the Run Agent button, and History.
//   Page 3 (run):  opens when a run starts — A1-A4 boxes live, code + output below.
// Run state lives here, so the run continues if the user returns to Page 2.
export default function Dashboard({ user, page, onNavigate, onLogout, onSessionExpired }) {
  const [tab, setTab] = useState('home'); // within Page 2: 'home' | 'check' | 'history'
  const [prompt, setPrompt] = useState('');
  const [language, setLanguage] = useState('auto');
  const [runLanguage, setRunLanguage] = useState(''); // label shown on Page 3
  const [runPrompt, setRunPrompt] = useState(''); // shown on Page 3
  const [running, setRunning] = useState(false);
  const [events, setEvents] = useState([]);
  const [code, setCode] = useState('');
  const [output, setOutput] = useState('');
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const [sessions, setSessions] = useState([]);
  const [historyLoading, setHistoryLoading] = useState(false);
  const [historyError, setHistoryError] = useState('');
  const [selected, setSelected] = useState(null);

  const feedRef = useRef(null);

  const loadSessions = useCallback(async () => {
    setHistoryLoading(true);
    setHistoryError('');
    try {
      setSessions(await fetchSessions());
    } catch (err) {
      if (err.status === 401) onSessionExpired();
      else setHistoryError(err.message);
    } finally {
      setHistoryLoading(false);
    }
  }, [onSessionExpired]);

  useEffect(() => {
    loadSessions();
  }, [loadSessions]);

  // Scroll the feed down as new events arrive.
  useEffect(() => {
    const el = feedRef.current;
    if (el) el.scrollTop = el.scrollHeight;
  }, [events, page]);

  async function handleRun() {
    const text = prompt.trim();
    if (!text) {
      setError('Please enter a prompt first.');
      return;
    }
    setError('');
    setNotice('');
    setEvents([]);
    setCode('');
    setOutput('');
    setRunPrompt(text);
    setRunLanguage(LANGUAGES.find((l) => l.value === language)?.label || '');
    setRunning(true);
    onNavigate('run'); // open the result page (Page 3) when the run starts

    try {
      await runAgent(text, (ev) => {
        setEvents((prev) => [...prev, ev]);
        if (ev.code) setCode(ev.code);
        if (ev.output) setOutput(ev.output);
        if (ev.status === 'COMPLETED') setNotice('Run completed. Code is ready.');
        if (ev.status === 'FAILED') setError(ev.message || 'Run failed. Please try again.');
      }, language);
    } catch (err) {
      if (err.status === 401) {
        onSessionExpired();
        return;
      }
      setError(err.message);
    } finally {
      setRunning(false);
      loadSessions(); // refresh history with the new run
    }
  }

  async function handleSelectSession(id) {
    setHistoryError('');
    try {
      setSelected(await fetchSessionDetail(id));
    } catch (err) {
      if (err.status === 401) onSessionExpired();
      else setHistoryError(err.message);
    }
  }

  const lastStatus = events[events.length - 1]?.status;
  const firstName = (user.name || user.email || 'User').trim().split(' ')[0];

  const header = (
    <header className="topbar">
      <div className="topbar-brand">
        <div className="brand-mark small-mark" aria-hidden="true">
          <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round">
            <polyline points="8 6 3 12 8 18" />
            <polyline points="16 6 21 12 16 18" />
          </svg>
        </div>
        <div>
          <b className="topbar-title">
            Agent<span>Coder</span>
          </b>
          <small>Planner · Coder · Sandbox · Reviewer</small>
        </div>
      </div>
      <div className="topbar-user">
        <div className="avatar" aria-hidden="true">
          {(user.name || user.email || 'A').trim().charAt(0).toUpperCase()}
        </div>
        <div className="user-meta">
          <b>{user.name || 'User'}</b>
          <small>{user.email}</small>
        </div>
        <button type="button" className="logout-btn" onClick={onLogout}>
          Logout
        </button>
      </div>
    </header>
  );

  // ---------------- Page 3: agent run / result page ----------------
  if (page === 'run') {
    return (
      <div className="app-shell">
        {header}

        <div className="run-head">
          <button type="button" className="back-btn" onClick={() => onNavigate('home')}>
            ← {running ? 'Prompt Page' : 'New Prompt'}
          </button>
          <div className="run-title">
            <h2>Agent Run</h2>
            {lastStatus && (
              <span className={`status-pill st-${lastStatus.toLowerCase()}`}>{lastStatus}</span>
            )}
            {running && <span className="live-badge">LIVE</span>}
          </div>
        </div>

        {runPrompt && (
          <p className="run-prompt">
            <b>Prompt:</b> {runPrompt}
          </p>
        )}

        {error && (
          <div className="alert alert-error" role="alert">
            {error}
          </div>
        )}
        {notice && !error && <div className="alert alert-ok">{notice}</div>}

        {/* Replit-style run page: agent checklist on the left,
            generated code and output on the right. */}
        <main className="run-layout">
          <div className="run-left">
            <section className="card">
              <div className="card-head">
                <span className="card-title">Agents — Live Status</span>
                {running && <span className="live-badge">LIVE</span>}
              </div>
              <AgentTimeline events={events} running={running} />
            </section>

            <section className="card">
              <div className="card-head">
                <span className="card-title">Agent Messages / Plan</span>
              </div>
              {events.length === 0 ? (
                <p className="empty">
                  {running
                    ? 'PlannerAgent is working… the plan will appear here live.'
                    : 'The plan and agent messages will appear here live during the run.'}
                </p>
              ) : (
                <div className="feed" ref={feedRef}>
                  {events.map((ev, i) => (
                    <article key={i} className="feed-item">
                      <div className="feed-meta">
                        <b>{ev.agentName}</b>
                        <span className="feed-status">{ev.status}</span>
                        {ev.iteration > 0 && <span>Try {ev.iteration}/3</span>}
                      </div>
                      {ev.message && <p>{ev.message}</p>}
                      {ev.output && ev.status === 'PLANNING' && (
                        <pre className="plan-block">{ev.output}</pre>
                      )}
                    </article>
                  ))}
                </div>
              )}
            </section>

            {!running && (
              <button
                type="button"
                className="primary-btn"
                onClick={() => onNavigate('home')}
              >
                ← New Prompt
              </button>
            )}
          </div>

          <div className="run-right">
            <CodePanel code={code} output={output} language={runLanguage} />
          </div>
        </main>

        <footer className="app-foot">
          AgentCoder · Spring Boot + LangChain4j + Judge0 · Code runs safely in a sandbox
        </footer>
      </div>
    );
  }

  // ---------------- Page 2: prompt page ----------------
  return (
    <div className="app-shell">
      {header}

      <section className="bolt-hero">
        <p className="bolt-namaste">Namaste, {firstName} 👋</p>
        <h2>What do you want to build?</h2>
        <p className="bolt-sub">
          Describe the program. Four agents will plan, write, test and review it.
        </p>
      </section>

      <nav className="tabs tabs-center" aria-label="Main">
        <button
          type="button"
          className={tab === 'home' ? 'tab active' : 'tab'}
          onClick={() => setTab('home')}
        >
          Prompt
        </button>
        <button
          type="button"
          className={tab === 'check' ? 'tab active' : 'tab'}
          onClick={() => setTab('check')}
        >
          Check Code
        </button>
        <button
          type="button"
          className={tab === 'history' ? 'tab active' : 'tab'}
          onClick={() => { setTab('history'); loadSessions(); }}
        >
          History{sessions.length ? ` (${sessions.length})` : ''}
        </button>
        {events.length > 0 && (
          <button type="button" className="tab" onClick={() => onNavigate('run')}>
            {running ? '● Live Run' : 'Last Run'}
          </button>
        )}
      </nav>

      {tab === 'check' ? (
        <CheckCodePanel onSessionExpired={onSessionExpired} onChecked={loadSessions} />
      ) : tab === 'history' ? (
        <HistoryPanel
          sessions={sessions}
          loading={historyLoading}
          error={historyError}
          selected={selected}
          onSelect={handleSelectSession}
          onRefresh={loadSessions}
        />
      ) : (
        <main className="bolt-prompt">
          <section className="card prompt-card bolt-card">
            <textarea
              className="prompt-box bolt-box"
              value={prompt}
              onChange={(e) => setPrompt(e.target.value)}
              onKeyDown={(e) => {
                if ((e.ctrlKey || e.metaKey) && e.key === 'Enter' && !running) handleRun();
              }}
              placeholder="Describe the program you want…  Example: Write a Python program for bubble sort"
              rows={5}
              disabled={running}
              aria-label="Prompt"
            />

            {error && (
              <div className="alert alert-error" role="alert">
                {error}
              </div>
            )}
            {notice && !error && <div className="alert alert-ok">{notice}</div>}

            <div className="bolt-controls">
              <div className="language-row bolt-language">
                <label htmlFor="language-select">Language</label>
                <select
                  id="language-select"
                  className="language-select"
                  value={language}
                  onChange={(e) => setLanguage(e.target.value)}
                  disabled={running}
                >
                  {LANGUAGES.map((l) => (
                    <option key={l.value} value={l.value}>
                      {l.label}
                    </option>
                  ))}
                </select>
              </div>

              {lastStatus && (
                <span className={`status-pill st-${lastStatus.toLowerCase()}`}>{lastStatus}</span>
              )}

              <button
                type="button"
                className="primary-btn bolt-run-btn"
                onClick={handleRun}
                disabled={running}
              >
                {running ? (
                  <>
                    <span className="spinner" aria-hidden="true" /> Agents are running…
                  </>
                ) : (
                  '▶ Run Agent'
                )}
              </button>
            </div>
            <p className="bolt-hint">Tip: press Ctrl + Enter to run</p>
          </section>

          <div className="bolt-chips" aria-label="Example prompts">
            {EXAMPLES.map((ex) => (
              <button
                key={ex.label}
                type="button"
                className="bolt-chip"
                disabled={running}
                onClick={() => setPrompt(ex.prompt)}
              >
                {ex.label}
              </button>
            ))}
          </div>
        </main>
      )}

      <footer className="app-foot">
        AgentCoder · Spring Boot + LangChain4j + Judge0 · Code runs safely in a sandbox
      </footer>
    </div>
  );
}
