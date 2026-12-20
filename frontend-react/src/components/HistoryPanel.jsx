// HistoryPanel — list of previous sessions with full detail on click.
// Data: GET /api/agent/sessions and GET /api/agent/sessions/{id}

function formatDate(iso) {
  if (!iso) return '';
  const d = new Date(iso);
  return d.toLocaleString('en-IN', {
    day: 'numeric',
    month: 'short',
    hour: 'numeric',
    minute: '2-digit',
  });
}

export default function HistoryPanel({ sessions, loading, error, selected, onSelect, onRefresh }) {
  return (
    <div className="history-layout">
      <section className="card">
        <div className="card-head">
          <span className="card-title">Previous Runs</span>
          <button type="button" className="copy-btn" onClick={onRefresh} disabled={loading}>
            {loading ? 'Loading…' : 'Refresh'}
          </button>
        </div>

        {error && <div className="alert alert-error">{error}</div>}
        {!loading && !error && sessions.length === 0 && (
          <p className="empty">No runs yet. Run your first prompt from the Prompt tab.</p>
        )}

        <ul className="session-list">
          {sessions.map((s) => (
            <li key={s.id}>
              <button
                type="button"
                className={selected?.id === s.id ? 'session-item active' : 'session-item'}
                onClick={() => onSelect(s.id)}
              >
                <span className="session-top">
                  <b>{s.title || s.prompt}</b>
                  <span className={`status-pill st-${(s.status || '').toLowerCase()}`}>
                    {s.status}
                  </span>
                </span>
                <small>
                  {s.language ? `${s.language} · ` : ''}
                  {formatDate(s.createdAt)}
                </small>
                <small className="session-prompt">{s.prompt}</small>
              </button>
            </li>
          ))}
        </ul>
      </section>

      <section className="card">
        <div className="card-head">
          <span className="card-title">Session Detail</span>
          {selected && (
            <span className={`status-pill st-${(selected.status || '').toLowerCase()}`}>
              {selected.status}
            </span>
          )}
        </div>

        {!selected && <p className="empty">Select a run from the list to view its full details here.</p>}

        {selected && (
          <>
            <p className="detail-prompt">
              <b>Prompt:</b> {selected.prompt}
            </p>
            <div className="feed">
              {(selected.messages || []).map((m) => (
                <article key={m.id} className="feed-item">
                  <div className="feed-meta">
                    <b>{m.agentName || m.role}</b>
                    {m.status && <span className="feed-status">{m.status}</span>}
                    <span>{formatDate(m.createdAt)}</span>
                  </div>
                  {m.content && <p>{m.content}</p>}
                  {m.codeOutput && (
                    <pre className="code-block small-code">
                      <code>{m.codeOutput}</code>
                    </pre>
                  )}
                </article>
              ))}
            </div>
          </>
        )}
      </section>
    </div>
  );
}
