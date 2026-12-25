import { useEffect, useMemo, useState } from 'react';

// Extract an HTML page from the output or code (printed by Python/Java or
// returned directly by the Coder). If found, a live preview is shown.
export function extractHtml(code, output) {
  for (const text of [code, output]) {
    if (!text) continue;
    const start = text.search(/<!doctype\s+html|<html[\s>]/i);
    if (start === -1) continue;
    const end = text.toLowerCase().lastIndexOf('</html>');
    if (end === -1) continue;
    // Never preview a sandbox/Cloudflare error page as if it were output.
    if (/cloudflare|you have been blocked|attention required/i.test(text)) continue;
    return text.slice(start, end + '</html>'.length);
  }
  return '';
}

const FILE_NAME = {
  Java: 'Main.java',
  Python: 'main.py',
  'C++': 'main.cpp',
  C: 'main.c',
  JavaScript: 'main.js',
  TypeScript: 'main.ts',
  Go: 'main.go',
  Rust: 'main.rs',
  PHP: 'main.php',
  Ruby: 'main.rb',
  'C#': 'Program.cs',
};

// CodePanel — run page right side with Code / Output / Review tabs.
export default function CodePanel({ code, output, language, review, analysis }) {
  const [tab, setTab] = useState('code');
  const [copied, setCopied] = useState(false);
  const [showPreview, setShowPreview] = useState(false);
  const html = useMemo(() => extractHtml(code, output), [code, output]);

  useEffect(() => {
    setShowPreview(Boolean(html));
  }, [html]);

  async function copyCode() {
    try {
      await navigator.clipboard.writeText(code);
    } catch {
      const ta = document.createElement('textarea');
      ta.value = code;
      document.body.appendChild(ta);
      ta.select();
      document.execCommand('copy');
      document.body.removeChild(ta);
    }
    setCopied(true);
    setTimeout(() => setCopied(false), 1600);
  }

  return (
    <div className="code-stack">
      <div className="panel-tabs" role="tablist" aria-label="Code, output and review">
        <button
          type="button"
          role="tab"
          aria-selected={tab === 'code'}
          className={tab === 'code' ? 'panel-tab active' : 'panel-tab'}
          onClick={() => setTab('code')}
        >
          Code{code && tab !== 'code' ? <span className="tab-dot" /> : null}
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={tab === 'output'}
          className={tab === 'output' ? 'panel-tab active' : 'panel-tab'}
          onClick={() => setTab('output')}
        >
          Output{output && tab !== 'output' ? <span className="tab-dot" /> : null}
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={tab === 'review'}
          className={tab === 'review' ? 'panel-tab active' : 'panel-tab'}
          onClick={() => setTab('review')}
        >
          Review{(review || analysis) && tab !== 'review' ? <span className="tab-dot" /> : null}
        </button>
      </div>

      {tab === 'code' && (
        <section className="card code-card">
          <div className="file-head">
            <b>{FILE_NAME[language] || 'Generated Code'}{language && language !== 'Auto' ? ` · ${language}` : ''}</b>
            {code && (
              <button type="button" className="copy-btn" onClick={copyCode}>
                {copied ? 'Copied ✓' : 'Copy'}
              </button>
            )}
          </div>
          {code ? (
            <pre className="code-block attached">
              <code>{code}</code>
            </pre>
          ) : (
            <p className="empty">The CoderAgent code will appear here live.</p>
          )}
        </section>
      )}

      {tab === 'output' && (
        <section className="card">
          <div className="card-head">
            <span className="card-title">Sandbox Output</span>
            {html && (
              <button
                type="button"
                className="copy-btn"
                onClick={() => setShowPreview((v) => !v)}
              >
                {showPreview ? 'Hide Preview' : 'HTML Preview'}
              </button>
            )}
          </div>
          {html && showPreview && (
            <iframe
              className="html-preview"
              title="Generated HTML preview"
              srcDoc={html}
              sandbox="allow-scripts"
            />
          )}
          {output ? (
            <pre className="output-block">{output}</pre>
          ) : (
            <p className="empty">The sandbox output will appear here after the code runs.</p>
          )}
        </section>
      )}

      {tab === 'review' && (
        <section className="card">
          <div className="card-head">
            <span className="card-title">Reviewer Decision</span>
          </div>
          {review ? (
            <div className="review-box">{review}</div>
          ) : (
            <p className="empty">
              The ReviewerAgent will check the code and output here after the sandbox run.
            </p>
          )}

          {analysis && (analysis.timeComplexity || analysis.spaceComplexity) && (
            <>
              <div className="complexity-grid">
                <div className="complexity-box">
                  <small>Time Complexity</small>
                  <b>{analysis.timeComplexity || '—'}</b>
                </div>
                <div className="complexity-box">
                  <small>Space Complexity</small>
                  <b>{analysis.spaceComplexity || '—'}</b>
                </div>
              </div>
              {analysis.complexityReason && (
                <p className="complexity-reason">{analysis.complexityReason}</p>
              )}
            </>
          )}

          {analysis?.dryRun && (
            <>
              <h4 className="check-subhead">Dry Run</h4>
              <pre className="dry-run">{analysis.dryRun}</pre>
            </>
          )}
        </section>
      )}
    </div>
  );
}
