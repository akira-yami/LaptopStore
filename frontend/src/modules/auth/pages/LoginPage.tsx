import { useAuth } from '@/app/providers/AuthProvider';
import { getLoginDestination, type ReturnLocation } from '@/app/router/workspacePaths';
import { apiErrorMessage, Icon, useToast } from '@/components/ui';
import React, { useId, useMemo, useState } from 'react';
import { Link, Navigate, useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import { authApi } from '../api/authApi';
import { AuthLayout } from '../components/AuthLayout';

const GoogleIcon: React.FC = () => (
  <svg viewBox="0 0 24 24" aria-hidden="true" style={{ width: 18, height: 18, flexShrink: 0 }}>
    <path fill="#4285F4" d="M21.6 12.23c0-.71-.06-1.4-.18-2.07H12v3.92h5.38a4.6 4.6 0 0 1-2 3.02v2.54h3.24c1.9-1.75 2.98-4.33 2.98-7.41Z" />
    <path fill="#34A853" d="M12 22c2.7 0 4.97-.9 6.62-2.36l-3.24-2.54c-.9.6-2.05.96-3.38.96-2.61 0-4.82-1.76-5.61-4.13H3.04v2.62A10 10 0 0 0 12 22Z" />
    <path fill="#FBBC05" d="M6.39 13.93A6.02 6.02 0 0 1 6.08 12c0-.67.11-1.32.31-1.93V7.45H3.04A10 10 0 0 0 2 12c0 1.61.39 3.14 1.04 4.55l3.35-2.62Z" />
    <path fill="#EA4335" d="M12 5.94c1.47 0 2.79.5 3.83 1.5l2.87-2.87A9.63 9.63 0 0 0 12 2a10 10 0 0 0-8.96 5.45l3.35 2.62C7.18 7.7 9.39 5.94 12 5.94Z" />
  </svg>
);

const EyeIcon: React.FC<{ visible: boolean }> = ({ visible }) => (
  <svg
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    strokeWidth={1.75}
    strokeLinecap="round"
    strokeLinejoin="round"
    aria-hidden="true"
    style={{ width: 18, height: 18 }}
  >
    {visible ? (
      <>
        <path d="M17.94 17.94A10.94 10.94 0 0 1 12 20c-7 0-11-8-11-8a21.77 21.77 0 0 1 5.06-5.94" />
        <path d="M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a21.8 21.8 0 0 1-2.16 3.19" />
        <path d="M14.12 14.12a3 3 0 1 1-4.24-4.24" />
        <path d="m1 1 22 22" />
      </>
    ) : (
      <>
        <path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8S1 12 1 12Z" />
        <circle cx="12" cy="12" r="3" />
      </>
    )}
  </svg>
);

export const LoginPage: React.FC = () => {
  const navigate = useNavigate();
  const location = useLocation();
  const [searchParams] = useSearchParams();
  const toast = useToast();
  const { login, user, isLoading } = useAuth();
  const usernameId = useId();
  const passwordId = useId();

  const [username, setUsername] = useState<string>('');
  const [password, setPassword] = useState<string>('');
  const [showPassword, setShowPassword] = useState(false);
  const [loading, setLoading] = useState<boolean>(false);
  const [oauthRedirecting, setOauthRedirecting] = useState<boolean>(false);
  const [error, setError] = useState<string | null>(null);

  const from = (location.state as { from?: ReturnLocation } | null)?.from;

  const oauthError = useMemo(() => {
    const reason = searchParams.get('reason');
    if (searchParams.get('oauth2Error') !== 'true' && !reason) return null;
    if (reason === 'session_not_established') {
      return 'Google đã xác thực nhưng LaptopStore không thể tạo phiên đăng nhập. Vui lòng thử lại.';
    }
    return 'Không thể đăng nhập bằng Google. Vui lòng thử lại hoặc dùng tài khoản LaptopStore.';
  }, [searchParams]);

  if (!isLoading && user && !loading) {
    return <Navigate to={getLoginDestination(user.roles, from)} replace />;
  }

  const busy = loading || oauthRedirecting;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);

    if (!username.trim() || !password) {
      setError('Vui lòng nhập đầy đủ tên đăng nhập và mật khẩu.');
      return;
    }

    try {
      setLoading(true);
      const profile = await login({ username: username.trim(), password });
      toast('Đăng nhập thành công. Chào mừng bạn trở lại!');
      navigate(getLoginDestination(profile.roles, from), { replace: true });
    } catch (err: unknown) {
      setError(apiErrorMessage(err, 'Đăng nhập không thành công. Vui lòng kiểm tra lại tên đăng nhập và mật khẩu.'));
    } finally {
      setLoading(false);
    }
  };

  const handleGoogleLogin = () => {
    setError(null);
    setOauthRedirecting(true);
    const returnTo = from?.pathname ? `${from.pathname}${from.search ?? ''}` : undefined;
    authApi.startGoogleLogin(returnTo);
  };

  return (
    <AuthLayout
      title="Chào mừng trở lại"
      subtitle="Đăng nhập để tiếp tục hành trình của bạn."
      error={error || oauthError}
      footer={
        <>
          Chưa có tài khoản?{' '}
          <Link to="/register" state={location.state} className="text-btn">
            Đăng ký
          </Link>
        </>
      }
    >
      <form onSubmit={handleSubmit} noValidate>
        <div className="field">
          <label htmlFor={usernameId}>Tên đăng nhập</label>
          <div className="auth-input-wrap">
            <Icon name="user" className="auth-input-icon" />
            <input
              id={usernameId}
              name="username"
              required
              maxLength={40}
              autoComplete="username"
              autoCapitalize="none"
              spellCheck={false}
              placeholder="nguyenvana"
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              disabled={busy}
            />
          </div>
        </div>

        <div className="field">
          <label htmlFor={passwordId}>Mật khẩu</label>
          <div className="auth-input-wrap">
            <Icon name="lock" className="auth-input-icon" />
            <input
              id={passwordId}
              type={showPassword ? 'text' : 'password'}
              required
              autoComplete="current-password"
              placeholder="••••••••"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              disabled={busy}
            />
            <button
              type="button"
              className="auth-pw-toggle"
              onClick={() => setShowPassword((v) => !v)}
              aria-label={showPassword ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
              disabled={busy}
            >
              <EyeIcon visible={showPassword} />
            </button>
          </div>
        </div>

        <button type="submit" className="btn primary full auth-submit-btn" disabled={busy}>
          {loading ? 'Đang xác thực...' : 'Đăng nhập'}
        </button>
      </form>

      <div className="auth-divider" aria-hidden="true">
        <span />
        <span>Hoặc</span>
        <span />
      </div>

      <button
        type="button"
        className="btn full auth-google-btn"
        onClick={handleGoogleLogin}
        disabled={busy}
      >
        <GoogleIcon />
        <span>{oauthRedirecting ? 'Đang chuyển tới Google...' : 'Đăng nhập bằng Google'}</span>
      </button>
    </AuthLayout>
  );
};
