// AgentTimeline — the four agents shown live in A1-A4 boxes on Page 3.
// Backend statuses: PLANNING, CODING, TESTING, FIXING, COMPLETED, FAILED.

const STEPS = [
  { key: 'planner', id: 'A1', title: 'PlannerAgent', desc: 'Creates the plan and selects the language' },
  { key: 'coder', id: 'A2', title: 'CoderAgent', desc: 'Writes the complete code from the plan' },
  { key: 'sandbox', id: 'A3', title: 'Sandbox', desc: 'Compiles and runs the code safely in a sandbox' },
  { key: 'reviewer', id: 'A4', title: 'ReviewerAgent', desc: 'Reviews the code and output and gives the final decision' },
];

const STATE_LABEL = {
  waiting: 'Waiting',
  active: 'Running…',
  done: 'Completed ✓',
  failed: 'Error',
};

// The status indicates which agent is currently running.
function activeStep(status) {
  switch (status) {
    case 'PLANNING':
      return 'planner';
    case 'CODING':
    case 'FIXING':
      return 'coder';
    case 'TESTING':
      return 'sandbox';
    case 'COMPLETED':
    case 'FAILED':
      return 'reviewer';
    default:
      return null;
  }
}

export default function AgentTimeline({ events, running }) {
  const last = events[events.length - 1];
  const status = last?.status;
  const active = running || status === 'COMPLETED' || status === 'FAILED' ? activeStep(status) : null;
  const activeIndex = STEPS.findIndex((s) => s.key === active);
  const finished = status === 'COMPLETED';
  const failed = status === 'FAILED';

  // Latest message from each agent.
  const stepMessage = {};
  for (const ev of events) {
    const key = activeStep(ev.status);
    if (key && ev.message) stepMessage[key] = ev.message;
  }

  return (
    <div className="agent-boxes">
      {STEPS.map((step, i) => {
        let state = 'waiting';
        if (finished) state = 'done';
        else if (failed && i === activeIndex) state = 'failed';
        else if (i < activeIndex) state = 'done';
        else if (i === activeIndex) state = running ? 'active' : 'done';

        return (
          <article key={step.key} className={`agent-box ${state}`}>
            <div className="agent-box-top">
              <span className="agent-id">{step.id}</span>
              {state === 'active' && <span className="live-badge">LIVE</span>}
              {state === 'done' && (
                <span className="agent-check" aria-hidden="true">
                  <svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round">
                    <polyline points="4 12.5 9.5 18 20 6" />
                  </svg>
                </span>
              )}
              {state === 'failed' && <span className="agent-check failed" aria-hidden="true">!</span>}
            </div>
            <h3>{step.title}</h3>
            <p className="agent-state">
              {state === 'active' && <span className="spinner small" aria-hidden="true" />}
              {STATE_LABEL[state]}
            </p>
            <p className="agent-msg">{stepMessage[step.key] || step.desc}</p>
          </article>
        );
      })}
    </div>
  );
}
