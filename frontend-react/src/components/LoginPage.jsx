import { useEffect, useRef, useState } from 'react';
import { login, register, verifyOtp, resendOtp, saveAuth } from '../api.js';

// LoginPage — Page 1(a) Login / Page 1(b) Signup.
// Opens in the mode selected on the landing page; the toggle switches modes.
export default function LoginPage({ onLogin, onBack, initialMode = 'login' }) {
  const [mode, setMode] = useState(initialMode); // 'login' | 'register' (signup)
  const [name, setName] = useState('');
  // The demo account is prefilled for quick login.
  const [email, setEmail] = useState('aditya@example.com');
  const [password, setPassword] = useState('password123');
  const [showPassword, setShowPassword] = useState(false);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  // OTP step: shown after signup, or when login says email is not verified.
  const [step, setStep] = useState('form'); // 'form' | 'otp'
  const [otp, setOtp] = useState('');
  const [info, setInfo] = useState('');
  const [resendIn, setResendIn] = useState(0);
  const otpRefs = useRef([]);

  // Focus the first OTP box when the OTP screen opens.
  useEffect(() => {
    if (step === 'otp') otpRefs.current[0]?.focus();
  }, [step]);

  // 6-box OTP: type a digit -> next box; paste full code -> fills all boxes.
  function handleOtpChange(index, value) {
    const digits = value.replace(/\D/g, '');
    if (!digits) {
      setOtp((prev) => prev.slice(0, index) + prev.slice(index + 1));
      return;
    }
    const chars = otp.padEnd(6, ' ').split('');
    digits.slice(0, 6 - index).split('').forEach((d, i) => { chars[index + i] = d; });
    setOtp(chars.join('').replace(/ /g, '').slice(0, 6));
    const next = Math.min(index + digits.length, 5);
    otpRefs.current[next]?.focus();
  }

  function handleOtpKeyDown(index, e) {
    if (e.key === 'Backspace' && !otp[index] && index > 0) {
      otpRefs.current[index - 1]?.focus();
    }
    if (e.key === 'ArrowLeft' && index > 0) otpRefs.current[index - 1]?.focus();
    if (e.key === 'ArrowRight' && index < 5) otpRefs.current[index + 1]?.focus();
  }

  useEffect(() => {
    if (resendIn <= 0) return;
    const timer = setTimeout(() => setResendIn((v) => v - 1), 1000);
    return () => clearTimeout(timer);
  }, [resendIn]);

  function showOtpScreen(message) {
    setStep('otp');
    setOtp('');
    setError('');
    setInfo(message);
    setResendIn(60);
  }

  function validate() {
    if (mode === 'register' && !name.trim()) return 'Please enter your name.';
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim()))
      return 'Please enter a valid email, for example aditya@example.com.';
    if (!password) return 'Please enter your password.';
    if (mode === 'register' && password.length < 8)
      return 'Password must be at least 8 characters.';
    return '';
  }

  async function handleSubmit(e) {
    e.preventDefault();
    const problem = validate();
    if (problem) {
      setError(problem);
      return;
    }
    setError('');
    setLoading(true);
    try {
      if (mode === 'register') {
        const result = await register(name.trim(), email.trim(), password);
        showOtpScreen(
          result.message ||
            'A 6-digit verification code has been sent to your email. Enter it to complete signup.'
        );
        return;
      }
      const auth = await login(email.trim(), password);
      saveAuth(auth);
      onLogin({ userId: auth.userId, name: auth.name, email: auth.email, role: auth.role });
    } catch (err) {
      if (err.code === 'EMAIL_NOT_VERIFIED' || err.status === 403) {
        // Account exists but email is not verified: go to the OTP screen
        // and send a fresh code (ignored if the 60-second cooldown applies).
        showOtpScreen(err.message);
        resendOtp(email.trim()).catch(() => {});
      } else {
        setError(err.message);
      }
    } finally {
      setLoading(false);
    }
  }

  async function handleVerify(e) {
    e.preventDefault();
    if (!/^\d{6}$/.test(otp.trim())) {
      setError('Please enter the 6-digit verification code.');
      return;
    }
    setError('');
    setLoading(true);
    try {
      const auth = await verifyOtp(email.trim(), otp.trim());
      saveAuth(auth);
      onLogin({ userId: auth.userId, name: auth.name, email: auth.email, role: auth.role });
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }

  async function handleResend() {
    if (resendIn > 0 || loading) return;
    setError('');
    setLoading(true);
    try {
      const result = await resendOtp(email.trim());
      setInfo(result.message || 'A new verification code has been sent to your email.');
      setResendIn(60);
    } catch (err) {
      setError(err.message);
      if (err.status === 429) setResendIn(60);
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="login-wrap">
      <div className="login-card">
        <button type="button" className="back-btn" onClick={onBack}>
          ← Home Page
        </button>
        <div className="brand">
          <div className="brand-mark" aria-hidden="true">
            <svg viewBox="0 0 24 24" width="26" height="26" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round">
              <polyline points="8 6 3 12 8 18" />
              <polyline points="16 6 21 12 16 18" />
            </svg>
          </div>
          <h1>
            Agent<span>Coder</span>
          </h1>
          <p className="brand-sub">
            {step === 'otp' ? 'Email Verification' : mode === 'login' ? 'Login Page' : 'Signup Page'} · Multi-Agent Coding Assistant
          </p>
        </div>

        {step === 'otp' ? (
          <form onSubmit={handleVerify} noValidate>
            {info && (
              <div className="alert alert-ok" role="status">
                {info}
              </div>
            )}
            <div className="field">
              <span>Verification Code (sent to {email.trim()})</span>
              <div className="otp-boxes">
                {[0, 1, 2, 3, 4, 5].map((i) => (
                  <input
                    key={i}
                    ref={(el) => { otpRefs.current[i] = el; }}
                    type="text"
                    inputMode="numeric"
                    autoComplete={i === 0 ? 'one-time-code' : 'off'}
                    aria-label={`OTP digit ${i + 1}`}
                    value={otp[i] || ''}
                    onChange={(e) => handleOtpChange(i, e.target.value)}
                    onKeyDown={(e) => handleOtpKeyDown(i, e)}
                    onFocus={(e) => e.target.select()}
                    className={otp[i] ? 'otp-box filled' : 'otp-box'}
                  />
                ))}
              </div>
            </div>
            {error && (
              <div className="alert alert-error" role="alert">
                {error}
              </div>
            )}
            <button type="submit" className="primary-btn" disabled={loading}>
              {loading ? (
                <>
                  <span className="spinner" aria-hidden="true" />
                  Verifying…
                </>
              ) : (
                'Verify Email'
              )}
            </button>
            <button
              type="button"
              className="link-btn"
              onClick={handleResend}
              disabled={resendIn > 0 || loading}
            >
              {resendIn > 0 ? `Resend code in ${resendIn}s` : 'Resend Code'}
            </button>
            <button
              type="button"
              className="link-btn"
              onClick={() => { setStep('form'); setMode('login'); setError(''); setInfo(''); }}
            >
              Back to Login
            </button>
          </form>
        ) : (
          <>
        <div className="toggle" role="tablist" aria-label="Login or Signup">
          <button
            type="button"
            role="tab"
            aria-selected={mode === 'login'}
            className={mode === 'login' ? 'toggle-btn active' : 'toggle-btn'}
            onClick={() => { setMode('login'); setError(''); }}
          >
            Login
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={mode === 'register'}
            className={mode === 'register' ? 'toggle-btn active' : 'toggle-btn'}
            onClick={() => { setMode('register'); setError(''); }}
          >
            Signup
          </button>
        </div>

        <form onSubmit={handleSubmit} noValidate>
          {mode === 'register' && (
            <label className="field">
              <span>Name</span>
              <input
                type="text"
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder="Aditya Kumar"
                autoComplete="name"
              />
            </label>
          )}

          <label className="field">
            <span>Email</span>
            <input
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="aditya@example.com"
              autoComplete="email"
            />
          </label>

          <label className="field">
            <span>Password</span>
            <div className="password-row">
              <input
                type={showPassword ? 'text' : 'password'}
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="••••••••"
                autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
              />
              <button
                type="button"
                className="show-btn"
                onClick={() => setShowPassword((v) => !v)}
                aria-label={showPassword ? 'Hide password' : 'Show password'}
              >
                {showPassword ? 'Hide' : 'Show'}
              </button>
            </div>
          </label>

          {error && (
            <div className="alert alert-error" role="alert">
              {error}
            </div>
          )}

          <button type="submit" className="primary-btn" disabled={loading}>
            {loading ? (
              <>
                <span className="spinner" aria-hidden="true" />
                {mode === 'login' ? 'Logging in…' : 'Creating account…'}
              </>
            ) : mode === 'login' ? (
              'Login'
            ) : (
              'Create Account'
            )}
          </button>
        </form>


          </>
        )}

        <p className="login-foot">
          {step === 'otp'
            ? 'The code expires in 10 minutes. Check your spam folder if you do not see the email.'
            : 'The demo account is prefilled — just click Login. New users verify their email with a code sent to their inbox.'}
        </p>
      </div>
    </div>
  );
}
