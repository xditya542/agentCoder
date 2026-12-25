import { useState } from 'react';
import { checkCode } from '../api.js';

// Languages the sandbox can run. No Auto here — the user must pick one.
// Value is what the backend expects.
const CHECK_LANGUAGES = [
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

const SAMPLE_CODE = `public class Main {
    public static void main(String[] args) {
        int n = 5;
        int fact = 1;
        for (int i = 1; i < n; i++) {
            fact = fact * i;
        }
        System.out.println("Factorial of " + n + " is " + fact);
    }
}`;

// CheckCodePanel — "Check My Code": paste your code, pick a language, and the
// backend runs it in the sandbox and reviews it (score, issues, fixed code).
export default function CheckCodePanel({ onSessionExpired, onChecked }) {
  const [code, setCode] = useState('');
  const [language, setLanguage] = useState('java');
  const [stdin, setStdin] = useState('');
  const [checking, setChecking] = useState(false);
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [copied, setCopied] = useState(false);

  async function handleCheck() {
    if (!code.trim()) {
      setError('Please paste your code first.');
      return;
    }
    setError('');
    setResult(null);
    setChecking(true);
    try {
      const res = await checkCode(code, language, stdin);
      setResult(res);
      if (onChecked) onChecked(); // refresh History (check is saved there)
    } catch (err) {
      if (err.status === 401) {
        onSessionExpired();
        return;
      }
      if (err.status === 429 || /rate limit|free limit/i.test(err.message || '')) {
        setError('AI free limit reached. Please wait a minute and try again.');
      } else {
        setError(err.message || 'Code check failed. Please try again.');
      }
    } finally {
      setChecking(false);
    }
  }

  function handleNewCheck() {
    setResult(null);
    setError('');
    setCopied(false);
  }

  async function copyFixedCode() {
    if (!result?.fixedCode) return;
    try {
      await navigator.clipboard.writeText(result.fixedCode);
    } catch {
      const ta = document.createElement('textarea');
      ta.value = result.fixedCode;
      document.body.appendChild(ta);
      ta.select();
      document.execCommand('copy');
      document.body.removeChild(ta);
    }
    setCopied(true);
    setTimeout(() => setCopied(false), 1600);
  }

  const scoreTone = !result ? '' : result.score >= 8 ? '' : result.score >= 5 ? 'mid' : 'bad';

  return (
    <>
      <div className="check-layout">
        <section className="card check-card">
          <div className="card-head">
            <span className="card-title">Your Code</span>
            <button
              type="button"
              className="copy-btn"
              disabled={checking}
              onClick={() => { setCode(SAMPLE_CODE); setLanguage('java'); }}
            >
              Try Sample Code
            </button>
          </div>

          <textarea
            className="prompt-box code-input"
            value={code}
            onChange={(e) => setCode(e.target.value)}
            placeholder="Paste your code here…"
            rows={14}
            spellCheck={false}
            disabled={checking}
          />

          <div className="check-controls">
            <div className="language-row">
              <label htmlFor="check-language-select">Language</label>
              <select
                id="check-language-select"
                className="language-select"
                value={language}
                onChange={(e) => setLanguage(e.target.value)}
                disabled={checking}
              >
                {CHECK_LANGUAGES.map((l) => (
                  <option key={l.value} value={l.value}>
                    {l.label}
                  </option>
                ))}
              </select>
            </div>
            <input
              className="stdin-input"
              type="text"
              value={stdin}
              onChange={(e) => setStdin(e.target.value)}
              placeholder="Input (stdin) — optional, e.g. 5"
              disabled={checking}
            />
          </div>

          {error && (
            <div className="alert alert-error" role="alert">
              {error}
            </div>
          )}

          <button
            type="button"
            className="primary-btn run-btn"
            onClick={handleCheck}
            disabled={checking}
          >
            {checking ? (
              <>
                <span className="spinner" aria-hidden="true" /> Running + Reviewing…
              </>
            ) : (
              '✓ Check Code'
            )}
          </button>
          {checking && (
            <p className="hint center">
              Sandbox is running your code and the Reviewer is reading it. This can take
              20–60 seconds. If the AI free limit comes, it waits and retries itself.
            </p>
          )}
        </section>

        <section className="card score-card" aria-live="polite">
          {result ? (
            <>
              <div
                className={`score-ring ${scoreTone}`}
                style={{ '--p': Math.max(0, Math.min(10, result.score)) * 10 }}
                aria-label={`Score ${result.score} out of 10`}
              >
                <div className="score-ring-inner">
                  <b>{result.score}</b>
                  <small>/ 10</small>
                </div>
              </div>
              <span className={`verdict-pill ${scoreTone}`}>{result.verdict}</span>
              <p className="score-summary">{result.summary}</p>
              <p style={{ marginTop: 14 }}>
                <span className={`status-pill ${result.ranSuccessfully ? 'st-completed' : 'st-failed'}`}>
                  {result.ranSuccessfully ? 'RAN OK' : 'DID NOT RUN'}
                </span>
              </p>

              {(result.timeComplexity || result.spaceComplexity) && (
                <>
                  <div className="complexity-grid">
                    <div className="complexity-box">
                      <small>Time Complexity</small>
                      <b>{result.timeComplexity || '—'}</b>
                    </div>
                    <div className="complexity-box">
                      <small>Space Complexity</small>
                      <b>{result.spaceComplexity || '—'}</b>
                    </div>
                  </div>
                  {result.complexityReason && (
                    <p className="complexity-reason">{result.complexityReason}</p>
                  )}
                </>
              )}

              {result.dryRun && (
                <>
                  <h4 className="check-subhead">Dry Run</h4>
                  <pre className="dry-run">{result.dryRun}</pre>
                </>
              )}

              {result.issues && result.issues.length > 0 ? (
                <>
                  <h4 className="check-subhead">Issues Found</h4>
                  <ul className="issue-list">
                    {result.issues.map((issue, i) => (
                      <li key={i}>{issue}</li>
                    ))}
                  </ul>
                </>
              ) : (
                <p className="alert alert-ok">No issues found. Your code looks correct.</p>
              )}
            </>
          ) : (
            <>
              <div className="score-ring empty-ring" aria-hidden="true">
                <div className="score-ring-inner">
                  <b>?</b>
                  <small>/ 10</small>
                </div>
              </div>
              <p className="score-summary">
                {checking
                  ? 'Running your code in the sandbox and reviewing it…'
                  : 'Paste your code and press Check Code. Your score, issues and fixed code will appear here.'}
              </p>
              <p className="hint" style={{ marginTop: 12 }}>
                No code ready? Press <b>Try Sample Code</b> — it has a small bug to find.
              </p>
            </>
          )}
        </section>
      </div>

      {result && (
        <>
          <div className="dashboard-grid">
            <div className="col">
              <section className="card">
                <div className="card-head">
                  <span className="card-title">Execution Output</span>
                </div>
                {result.executionOutput ? (
                  <pre className="output-block">{result.executionOutput}</pre>
                ) : (
                  <p className="empty">No output printed.</p>
                )}
                {result.executionError && (
                  <>
                    <h4 className="check-subhead error-head">Error</h4>
                    <pre className="output-block error-block">{result.executionError}</pre>
                  </>
                )}
              </section>
            </div>

            <div className="col">
              {result.fixedCode ? (
                <section className="card code-card">
                  <div className="card-head">
                    <span className="card-title">Fixed Code</span>
                    <button type="button" className="copy-btn" onClick={copyFixedCode}>
                      {copied ? 'Copied ✓' : 'Copy'}
                    </button>
                  </div>
                  <pre className="code-block">
                    <code>{result.fixedCode}</code>
                  </pre>
                </section>
              ) : (
                <section className="card">
                  <div className="card-head">
                    <span className="card-title">Fixed Code</span>
                  </div>
                  <p className="empty">No fix needed — your code is already correct.</p>
                </section>
              )}
            </div>
          </div>

          <div className="new-check-row">
            <button type="button" className="primary-btn" onClick={handleNewCheck}>
              ← New Check
            </button>
          </div>
        </>
      )}
    </>
  );
}
