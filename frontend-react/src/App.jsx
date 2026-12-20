import { useCallback, useEffect, useState } from 'react';
import LandingPage from './components/LandingPage.jsx';
import LoginPage from './components/LoginPage.jsx';
import Dashboard from './components/Dashboard.jsx';
import { getToken, getSavedUser, clearAuth, fetchMe } from './api.js';

// App — page-based navigation:
//   landing (Page 1) -> login / signup (Page 1a / 1b)
//   -> home (Page 2: prompt) -> run (Page 3: A1-A4 + code + output)
// The token is stored in localStorage, so login is remembered after refresh
// and the landing page shows "Open Dashboard".
export default function App() {
  const [user, setUser] = useState(() => (getToken() ? getSavedUser() : null));
  const [page, setPage] = useState('landing'); // landing | login | signup | home | run
  const [expiredMsg, setExpiredMsg] = useState('');

  const go = useCallback((next) => {
    setPage(next);
    window.scrollTo({ top: 0 });
  }, []);

  const logout = useCallback(() => {
    clearAuth();
    setUser(null);
    setExpiredMsg('');
    go('landing');
  }, [go]);

  const sessionExpired = useCallback(() => {
    clearAuth();
    setUser(null);
    setExpiredMsg('Session expired. Please log in again.');
    go('login');
  }, [go]);

  const handleLogin = useCallback(
    (u) => {
      setExpiredMsg('');
      setUser(u);
      go('home'); // after login/signup, go to Page 2 (prompt page)
    },
    [go]
  );

  // Confirm with the backend that the saved token is still valid.
  useEffect(() => {
    if (!getToken()) return;
    fetchMe()
      .then((me) => setUser(me))
      .catch((err) => {
        if (err.status === 401) {
          clearAuth();
          setUser(null);
        }
        // If the backend is offline, keep the saved user; a clear connection
        // error will be shown when a run is started.
      });
  }, []);

  if (page === 'login' || page === 'signup') {
    return (
      <>
        {expiredMsg && <div className="top-alert">{expiredMsg}</div>}
        <LoginPage
          key={page}
          initialMode={page === 'signup' ? 'register' : 'login'}
          onLogin={handleLogin}
          onBack={() => go('landing')}
        />
      </>
    );
  }

  if ((page === 'home' || page === 'run') && user) {
    return (
      <Dashboard
        user={user}
        page={page}
        onNavigate={go}
        onLogout={logout}
        onSessionExpired={sessionExpired}
      />
    );
  }

  // Page 1 — Landing (shows "Open Dashboard" when logged in)
  return (
    <LandingPage
      user={user}
      onLogin={() => go('login')}
      onSignup={() => go('signup')}
      onOpenDashboard={() => go('home')}
      onLogout={logout}
    />
  );
}
