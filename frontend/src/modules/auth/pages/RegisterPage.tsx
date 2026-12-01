import { useAuth } from '@/app/providers/AuthProvider';
import { apiErrorMessage, useToast } from '@/components/ui';
import { isValidVietnamPhone, normalizeVietnamPhone, VIETNAM_PHONE_ERROR } from '@/utils/phone';
import React, { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { AuthLayout } from '../components/AuthLayout';

type FromState = { from?: { pathname?: string; search?: string } };

export const RegisterPage: React.FC = () => {
  const navigate = useNavigate();
  const location = useLocation();
  const toast = useToast();
  const { register } = useAuth();

  const [fullName, setFullName] = useState<string>('');
  const [username, setUsername] = useState<string>('');
  const [phone, setPhone] = useState<string>('');
  const [password, setPassword] = useState<string>('');
  const [confirmPassword, setConfirmPassword] = useState<string>('');
  const [loading, setLoading] = useState<boolean>(false);
  const [error, setError] = useState<string | null>(null);

  const from = (location.state as FromState | null)?.from;
  const redirectPath = from?.pathname && !['/login', '/register'].includes(from.pathname) ? `${from.pathname}${from.search ?? ''}` : '/';

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);

    const trimmedUsername = username.trim();
    if (!fullName.trim() || !trimmedUsername || !password) {
      setError('Vui lòng điền đầy đủ các thông tin bắt buộc (*).');
      return;
    }
    if (!/^[a-zA-Z0-9][a-zA-Z0-9._-]{2,39}$/.test(trimmedUsername)) {
      setError('Tên đăng nhập gồm 3–40 ký tự, bắt đầu bằng chữ hoặc số và chỉ dùng chữ cái không dấu, số, dấu chấm, gạch dưới hoặc gạch ngang.');
      return;
    }
    if (password.length < 6) {
      setError('Mật khẩu phải chứa ít nhất 6 ký tự.');
      return;
    }
    if (password !== confirmPassword) {
      setError('Mật khẩu xác nhận không khớp.');
      return;
    }
    const trimmedPhone = phone.trim();
    if (trimmedPhone && !isValidVietnamPhone(trimmedPhone)) {
      setError(VIETNAM_PHONE_ERROR);
      return;
    }

    try {
      setLoading(true);
      await register({
        fullName: fullName.trim(),
        username: trimmedUsername,
        phone: trimmedPhone ? normalizeVietnamPhone(trimmedPhone) : undefined,
        password,
      });
      toast('Tạo tài khoản thành công. Chào mừng bạn đến với LaptopStore!');
      navigate(redirectPath, { replace: true });
    } catch (err: unknown) {
      setError(apiErrorMessage(err, 'Đăng ký không thành công. Vui lòng thử lại.'));
    } finally {
      setLoading(false);
    }
  };

  return (
    <AuthLayout
      variant="register"
      title="Tạo tài khoản"
      subtitle="Cùng bạn tìm chiếc laptop thật phù hợp."
      error={error}
      footer={<>Đã có tài khoản? <Link to="/login" state={location.state} className="text-btn">Đăng nhập</Link></>}
    >
      <form onSubmit={handleSubmit} noValidate>
        <label className="field">
          <span>Họ và tên *</span>
          <input required maxLength={150} autoComplete="name" placeholder="Nguyễn Văn A" value={fullName} onChange={(e) => setFullName(e.target.value)} disabled={loading} />
        </label>
        <div className="field-row">
          <label className="field">
            <span>Tên đăng nhập *</span>
            <input name="username" required minLength={3} maxLength={40} autoComplete="username" autoCapitalize="none" spellCheck={false} placeholder="nguyenvana" value={username} onChange={(e) => setUsername(e.target.value)} disabled={loading} />
          </label>
          <label className="field">
            <span>Số điện thoại</span>
            <input type="tel" autoComplete="tel" placeholder="0901234567" value={phone} onChange={(e) => setPhone(e.target.value)} disabled={loading} />
          </label>
        </div>
        <div className="field-row">
          <label className="field">
            <span>Mật khẩu *</span>
            <input type="password" required minLength={6} autoComplete="new-password" placeholder="Tối thiểu 6 ký tự" value={password} onChange={(e) => setPassword(e.target.value)} disabled={loading} />
          </label>
          <label className="field">
            <span>Xác nhận mật khẩu *</span>
            <input type="password" required minLength={6} autoComplete="new-password" placeholder="Nhập lại mật khẩu" value={confirmPassword} onChange={(e) => setConfirmPassword(e.target.value)} disabled={loading} />
          </label>
        </div>
        <button type="submit" className="btn primary full" disabled={loading} style={{ minHeight: 48 }}>
          {loading ? 'Đang tạo tài khoản...' : 'Đăng ký'}
        </button>
      </form>
    </AuthLayout>
  );
};
