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

// Which step (1-4) and progress % a backend status means on the run page.
const STEP_OF = { PLANNING: 1, CODING: 2, FIXING: 2, TESTING: 3, COMPLETED: 4, FAILED: 4 };
const PROGRESS_OF = { PLANNING: 18, CODING: 42, FIXING: 55, TESTING: 72, COMPLETED: 100, FAILED: 100 };

// Dashboard — simple white + teal multi-page UI with a left sidebar:
//   Home (prompt) | Check Code | History | Run page (A1-A4 + code tabs)
// Run state lives here, so the run continues if the user opens another page.
export default function Dashboard({ user, page, onNavigate, onLogout, onSessionExpired }) {
  const [tab, setTab] = useState('home'); // 'home' | 'check' | 'history'
  const [prompt, setPrompt] = useState('');
  const [language, setLanguage] = useState('auto');
  const [runLanguage, setRunLanguage] = useState('');
  const [runPrompt, setRunPrompt] = useState('');
  const [running, setRunning] = useState(false);
  const [events, setEvents] = useState([]);
  const [code, setCode] = useState('');
  const [output, setOutput] = useState('');
  const [analysis, setAnalysis] = useState(null); // complexity + dry run from Reviewer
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
    setAnalysis(null);
    setRunPrompt(text);
    setRunLanguage(LANGUAGES.find((l) => l.value === language)?.label || '');
    setRunning(true);
    onNavigate('run');

    try {
      await runAgent(text, (ev) => {
        setEvents((prev) => [...prev, ev]);
        if (ev.code) setCode(ev.code);
        if (ev.timeComplexity || ev.dryRun) {
          setAnalysis({
            timeComplexity: ev.timeComplexity || '',
            spaceComplexity: ev.spaceComplexity || '',
            complexityReason: ev.complexityReason || '',
            dryRun: ev.dryRun || '',
          });
        }
        if (ev.output && ev.status !== 'PLANNING') setOutput(ev.output);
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
      loadSessions();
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

  function goTab(next) {
    setTab(next);
    if (page !== 'home') onNavigate('home');
    if (next === 'history') loadSessions();
  }

  const lastStatus = events[events.length - 1]?.status;
  const firstName = (user.name || user.email || 'User').trim().split(' ')[0];
  const stepNo = STEP_OF[lastStatus] || 1;
  const progress = running || lastStatus ? PROGRESS_OF[lastStatus] || 8 : 0;
  const reviewText = [...events].reverse().find((ev) => ev.agentName === 'ReviewerAgent')?.message || '';
  const runTitle = runPrompt
    ? runPrompt.length > 58 ? runPrompt.slice(0, 58) + '…' : runPrompt
    : 'Agent Run';

  const sidebar = (
    <aside className="sidebar">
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
          <small>Multi-Agent AI</small>
        </div>
      </div>

      <nav className="side-nav" aria-label="Main">
        <button
          type="button"
          className={page === 'home' && tab === 'home' ? 'side-link active' : 'side-link'}
          onClick={() => goTab('home')}
        >
          <span className="side-ico" aria-hidden="true">⌂</span> Home
        </button>
        <button
          type="button"
          className={page === 'home' && tab === 'check' ? 'side-link active' : 'side-link'}
          onClick={() => goTab('check')}
        >
          <span className="side-ico" aria-hidden="true">✓</span> Check My Code
        </button>
        <button
          type="button"
          className={page === 'home' && tab === 'history' ? 'side-link active' : 'side-link'}
          onClick={() => goTab('history')}
        >
          <span className="side-ico" aria-hidden="true">◷</span> History
          {sessions.length > 0 && <span className="side-count">{sessions.length}</span>}
        </button>
        {events.length > 0 && (
          <button
            type="button"
            className={page === 'run' ? 'side-link active' : 'side-link'}
            onClick={() => onNavigate('run')}
          >
            <span className="side-ico" aria-hidden="true">{running ? '●' : '▶'}</span>
            {running ? 'Live Run' : 'Last Run'}
          </button>
        )}
      </nav>

      <div className="side-spacer" />

      <div className="side-user">
        <div className="avatar" aria-hidden="true">
          {(user.name || user.email || 'A').trim().charAt(0).toUpperCase()}
        </div>
        <div className="user-meta">
          <b>{user.name || 'User'}</b>
          <small>{user.email}</small>
        </div>
      </div>
      <button type="button" className="logout-btn" onClick={onLogout}>
        Logout
      </button>
    </aside>
  );

  // ---------------- Run page ----------------
  if (page === 'run') {
    return (
      <div className="dash-shell">
        {sidebar}
        <div className="dash-main">
          <div className="run-head">
            <div>
              <button type="button" className="back-btn" onClick={() => goTab('home')}>
                ← New Prompt
              </button>
              <div className="run-title">
                <h2>{runTitle}</h2>
                {lastStatus && (
                  <span className={`status-pill st-${lastStatus.toLowerCase()}`}>{lastStatus}</span>
                )}
                {running && <span className="live-badge">LIVE</span>}
              </div>
              {runPrompt && (
                <p className="run-prompt">
                  <b>Prompt:</b> {runPrompt}
                  {runLanguage && runLanguage !== 'Auto' ? ` · ${runLanguage}` : ''}
                  {` · Step ${stepNo} of 4`}
                </p>
              )}
            </div>
          </div>

          <div className="run-progress" aria-hidden="true">
            <i style={{ width: `${progress}%` }} />
          </div>

          {error && (
            <div className="alert alert-error" role="alert">
              {error}
            </div>
          )}
          {notice && !error && <div className="alert alert-ok">{notice}</div>}

          <main className="run-layout">
            <div className="run-left">
              <section className="card">
                <div className="card-head">
                  <span className="card-title">Agents</span>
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
            </div>

            <div className="run-right">
              <CodePanel code={code} output={output} language={runLanguage} review={reviewText} analysis={analysis} />
              <div className="run-actions">
                <button
                  type="button"
                  className="primary-btn"
                  onClick={handleRun}
                  disabled={running || !prompt.trim()}
                >
                  {running ? 'Agents are running…' : '↻ Run Again'}
                </button>
                <button type="button" className="copy-btn" onClick={() => goTab('home')}>
                  New Prompt
                </button>
                <button type="button" className="copy-btn" onClick={() => goTab('check')}>
                  Check My Code
                </button>
              </div>
            </div>
          </main>

          <footer className="app-foot">AgentCoder · Code runs safely in a sandbox</footer>
        </div>
      </div>
    );
  }

  // ---------------- Home / Check / History pages ----------------
  return (
    <div className="dash-shell">
      {sidebar}
      <div className="dash-main">
        {tab === 'check' ? (
          <>
            <section className="bolt-hero">
              <h2>Check My Code</h2>
              <p className="bolt-sub">
                Paste your code. It runs in the sandbox and the Reviewer gives a score out of 10.
              </p>
            </section>
            <CheckCodePanel onSessionExpired={onSessionExpired} onChecked={loadSessions} />
          </>
        ) : tab === 'history' ? (
          <>
            <section className="bolt-hero">
              <h2>History</h2>
              <p className="bolt-sub">Your previous runs and code checks, newest first.</p>
            </section>
            <HistoryPanel
              sessions={sessions}
              loading={historyLoading}
              error={historyError}
              selected={selected}
              onSelect={handleSelectSession}
              onRefresh={loadSessions}
            />
          </>
        ) : (
          <>
            <section className="bolt-hero">
              <p className="bolt-namaste">Namaste, {firstName}</p>
              <h2>What do you want to build?</h2>
              <p className="bolt-sub">
                Describe the program. Four agents will plan, write, test and review it.
              </p>
            </section>

            <main className="bolt-prompt">
              <section className="card prompt-card">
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
                  <div className="language-row">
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
          </>
        )}

        <footer className="app-foot">AgentCoder · Code runs safely in a sandbox</footer>
      </div>
    </div>
  );
}
