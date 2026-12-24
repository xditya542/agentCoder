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

// CodePanel — generated code + output, with a copy button.
// If HTML is found, the "HTML Preview" button shows the page live.
export default function CodePanel({ code, output, language }) {
  const [copied, setCopied] = useState(false);
  const [showPreview, setShowPreview] = useState(false);
  const html = useMemo(() => extractHtml(code, output), [code, output]);

  // Open the preview automatically when new HTML arrives; close it when removed.
  useEffect(() => {
    setShowPreview(Boolean(html));
  }, [html]);

  async function copyCode() {
    try {
      await navigator.clipboard.writeText(code);
    } catch {
      // Clipboard API fallback for older browsers / file:// pages.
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
      <section className="card code-card">
        <div className="card-head">
          <span className="card-title">
            Generated Code{language && language !== 'Auto' ? ` · ${language}` : ''}
          </span>
          {code && (
            <button type="button" className="copy-btn" onClick={copyCode}>
              {copied ? 'Copied ✓' : 'Copy'}
            </button>
          )}
        </div>
        {code ? (
          <pre className="code-block">
            <code>{code}</code>
          </pre>
        ) : (
          <p className="empty">Run a prompt — the CoderAgent code will appear here live.</p>
        )}
      </section>

      <section className="card">
        <div className="card-head">
          <span className="card-title">Output / Result</span>
          {html && (
            <button
              type="button"
              className="copy-btn preview-btn"
              onClick={() => setShowPreview((v) => !v)}
            >
              {showPreview ? 'Hide Preview' : '🌐 HTML Preview'}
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
          <p className="empty">The sandbox output and reviewer decision will appear here.</p>
        )}
      </section>
    </div>
  );
}
