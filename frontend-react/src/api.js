// api.js — all backend calls in one place.
// Backend: Spring Boot. Default base URL is http://localhost:8080.
// It can be overridden with the VITE_API_BASE_URL environment variable.

const TOKEN_KEY = 'agentcoder_token';
const USER_KEY = 'agentcoder_user';

export function getApiBase() {
  return (import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080').replace(/\/+$/, '');
}

export function getToken() {
  return localStorage.getItem(TOKEN_KEY);
}

export function saveAuth(auth) {
  // auth = { token, userId, name, email, role } from backend AuthResponse
  localStorage.setItem(TOKEN_KEY, auth.token);
  localStorage.setItem(
    USER_KEY,
    JSON.stringify({ userId: auth.userId, name: auth.name, email: auth.email, role: auth.role })
  );
}

export function getSavedUser() {
  try {
    return JSON.parse(localStorage.getItem(USER_KEY));
  } catch {
    return null;
  }
}

export function clearAuth() {
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(USER_KEY);
}

// Friendly error when the backend is offline or there is a network problem.
export const CONNECTION_ERROR =
  'Cannot connect to the backend. Please check: Docker Desktop is running, ' +
  'the backend is running in IntelliJ (console shows "Started AgentCoderApplication"), ' +
  'and the backend is available at http://localhost:8080.';

async function parseError(res) {
  // Backend error shape: { status, error, message, timestamp, code? }
  try {
    const body = await res.json();
    if (body && body.message) return { message: body.message, code: body.code || '' };
  } catch {
    /* response body was not JSON; ignore */
  }
  if (res.status === 401)
    return { message: 'Incorrect email or password, or the session has expired. Please log in again.', code: '' };
  return { message: `Request failed (HTTP ${res.status}).`, code: '' };
}

async function request(path, options = {}) {
  let res;
  try {
    res = await fetch(getApiBase() + path, {
      ...options,
      headers: {
        'Content-Type': 'application/json',
        ...(getToken() ? { Authorization: `Bearer ${getToken()}` } : {}),
        ...(options.headers || {}),
      },
    });
  } catch {
    throw new Error(CONNECTION_ERROR);
  }
  if (!res.ok) {
    const { message, code } = await parseError(res);
    const err = new Error(message);
    err.status = res.status;
    err.code = code;
    throw err;
  }
  return res.json();
}

export function login(email, password) {
  return request('/api/auth/login', {
    method: 'POST',
    body: JSON.stringify({ email, password }),
  });
}

export function register(name, email, password) {
  return request('/api/auth/register', {
    method: 'POST',
    body: JSON.stringify({ name, email, password }),
  });
}

export function verifyOtp(email, otp) {
  return request('/api/auth/verify-otp', {
    method: 'POST',
    body: JSON.stringify({ email, otp }),
  });
}

export function resendOtp(email) {
  return request('/api/auth/resend-otp', {
    method: 'POST',
    body: JSON.stringify({ email }),
  });
}

// Check My Code: paste code, backend runs it in the sandbox + AI review.
// Returns { language, score, verdict, summary, issues, fixedCode,
//           executionOutput, executionError, ranSuccessfully }
export function checkCode(code, language, stdin) {
  return request('/api/agent/check-code', {
    method: 'POST',
    body: JSON.stringify({ code, language, stdin: stdin || '' }),
  });
}

export function fetchMe() {
  return request('/api/auth/me');
}

export function fetchSessions() {
  return request('/api/agent/sessions');
}

export function fetchSessionDetail(id) {
  return request(`/api/agent/sessions/${id}`);
}

/**
 * Agent run: POST /api/agent/run returns a live SSE stream.
 * The browser EventSource API cannot send an Authorization header,
 * so the stream is read with fetch + ReadableStream.
 * Each event: { sessionId, status, agentName, message, code, output, iteration, timestamp }
 */
export async function runAgent(prompt, onEvent, language = 'auto') {
  let res;
  try {
    res = await fetch(getApiBase() + '/api/agent/run', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${getToken()}`,
        Accept: 'text/event-stream',
      },
      body: JSON.stringify({ prompt, language }),
    });
  } catch {
    throw new Error(CONNECTION_ERROR);
  }

  if (!res.ok) {
    const { message, code } = await parseError(res);
    const err = new Error(message);
    err.status = res.status;
    err.code = code;
    throw err;
  }
  if (!res.body) throw new Error('The backend did not send a live stream. Please try again.');

  const reader = res.body.getReader();
  const decoder = new TextDecoder();
  let buffer = '';

  const handleChunk = (chunk) => {
    // Each SSE event contains "event:agent-event" and "data:{...}" lines.
    for (const line of chunk.split('\n')) {
      const trimmed = line.trim();
      if (!trimmed.startsWith('data:')) continue;
      const json = trimmed.slice(5).trim();
      if (!json) continue;
      try {
        onEvent(JSON.parse(json));
      } catch {
        /* ignore partial JSON; the next chunk will complete it */
      }
    }
  };

  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true }).replace(/\r\n/g, '\n');
    let sep;
    while ((sep = buffer.indexOf('\n\n')) >= 0) {
      handleChunk(buffer.slice(0, sep));
      buffer = buffer.slice(sep + 2);
    }
  }
  if (buffer.trim()) handleChunk(buffer);
}
