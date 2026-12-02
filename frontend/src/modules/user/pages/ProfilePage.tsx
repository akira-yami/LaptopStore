import { useAuth } from '@/app/providers/AuthProvider';
import { apiErrorMessage, Badge, EmptyState, Icon, Modal, Spinner, useToast } from '@/components/ui';
import { resolveAvatarUrl } from '@/utils/image';
import { isValidVietnamPhone, normalizeVietnamPhone, VIETNAM_PHONE_ERROR } from '@/utils/phone';
import React, { useCallback, useEffect, useState } from 'react';
import { useLocation } from 'react-router-dom';
import { userApi } from '../api/userApi';
import { AccountLayout } from '../components/AccountLayout';
import { Address, CreateAddressRequest } from '../types';

const ROLE_LABEL: Record<string, string> = { ROLE_USER: 'Khách hàng', ROLE_STAFF: 'Nhân viên', ROLE_ADMIN: 'Quản trị viên' };
const EMPTY_ADDRESS: CreateAddressRequest = { recipientName: '', phone: '', street: '', ward: '', district: '', city: '', postalCode: '', isDefault: false };
const MAX_AVATAR_BYTES = 2 * 1024 * 1024;

const initials = (name?: string, username?: string) => {
  const parts = (name?.trim() || username || 'LS').split(/\s+/);
  return (parts.length > 1 ? parts[parts.length - 2][0] + parts[parts.length - 1][0] : parts[0].slice(0, 2)).toUpperCase();
};

const ProfileForm: React.FC = () => {
  const { user, isGoogleLogin, refreshProfile } = useAuth();
  const toast = useToast();
  const [fullName, setFullName] = useState('');
  const [phone, setPhone] = useState('');
  const [saving, setSaving] = useState(false);

  // Avatar upload state
  const [uploadingAvatar, setUploadingAvatar] = useState(false);

  // Email binding + Gmail OTP state
  const [editingEmail, setEditingEmail] = useState(false);
  const [emailInput, setEmailInput] = useState('');
  const [pendingEmail, setPendingEmail] = useState<string | null>(null);
  const [otpInput, setOtpInput] = useState('');
  const [sendingOtp, setSendingOtp] = useState(false);
  const [verifyingOtp, setVerifyingOtp] = useState(false);
  const [cooldown, setCooldown] = useState(0);
  const [emailError, setEmailError] = useState<string | null>(null);

  // Change password + Gmail OTP state
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [pwEmailInput, setPwEmailInput] = useState('');
  const [pwPendingEmail, setPwPendingEmail] = useState<string | null>(null);
  const [pwOtpInput, setPwOtpInput] = useState('');
  const [sendingPwOtp, setSendingPwOtp] = useState(false);
  const [changingPassword, setChangingPassword] = useState(false);
  const [pwCooldown, setPwCooldown] = useState(0);
  const [pwError, setPwError] = useState<string | null>(null);

  useEffect(() => {
    setFullName(user?.fullName || '');
    setPhone(user?.phone || '');
  }, [user]);

  useEffect(() => {
    if (cooldown <= 0) return;
    const timer = window.setInterval(() => {
      setCooldown((prev) => (prev > 1 ? prev - 1 : 0));
    }, 1000);
    return () => window.clearInterval(timer);
  }, [cooldown]);

  useEffect(() => {
    if (pwCooldown <= 0) return;
    const timer = window.setInterval(() => {
      setPwCooldown((prev) => (prev > 1 ? prev - 1 : 0));
    }, 1000);
    return () => window.clearInterval(timer);
  }, [pwCooldown]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!fullName.trim()) {
      toast('Họ và tên không được để trống.', { tone: 'error' });
      return;
    }
    const trimmedPhone = phone.trim();
    if (trimmedPhone && !isValidVietnamPhone(trimmedPhone)) {
      toast(VIETNAM_PHONE_ERROR, { tone: 'error' });
      return;
    }
    try {
      setSaving(true);
      await userApi.updateProfile({
        fullName: fullName.trim(),
        phone: trimmedPhone ? normalizeVietnamPhone(trimmedPhone) : undefined,
      });
      await refreshProfile();
      toast('Đã lưu hồ sơ.');
    } catch (err) {
      toast(apiErrorMessage(err, 'Không thể cập nhật thông tin. Vui lòng thử lại.'), { tone: 'error' });
    } finally {
      setSaving(false);
    }
  };

  const handleAvatarChange = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    if (file.size > MAX_AVATAR_BYTES) {
      toast('Ảnh đại diện phải có dung lượng tối đa 2 MB.', { tone: 'error' });
      return;
    }
    try {
      setUploadingAvatar(true);
      await userApi.uploadAvatar(file);
      await refreshProfile();
      toast('Đã cập nhật ảnh đại diện.');
    } catch (err) {
      toast(apiErrorMessage(err, 'Không thể tải ảnh đại diện. Vui lòng thử ảnh JPEG, PNG hoặc WebP.'), { tone: 'error' });
    } finally {
      setUploadingAvatar(false);
    }
  };

  const handleSendOtp = async () => {
    const normalized = emailInput.trim();
    setEmailError(null);
    if (!normalized) {
      setEmailError('Vui lòng nhập địa chỉ Gmail của bạn.');
      return;
    }
    try {
      setSendingOtp(true);
      const res = await userApi.sendEmailOtp(normalized);
      setPendingEmail(res.email);
      setOtpInput('');
      setCooldown(res.resendCooldownSeconds || 60);
      toast(res.message || `Đã gửi mã xác thực tới ${res.email}.`);
    } catch (err) {
      const msg = apiErrorMessage(err, 'Không thể gửi mã xác thực tới Gmail. Vui lòng thử lại.');
      setEmailError(msg);
      toast(msg, { tone: 'error' });
    } finally {
      setSendingOtp(false);
    }
  };

  const handleVerifyOtp = async () => {
    if (!pendingEmail) return;
    const otp = otpInput.trim();
    setEmailError(null);
    if (!/^\d{6}$/.test(otp)) {
      setEmailError('Mã xác thực phải gồm đúng 6 chữ số.');
      return;
    }
    try {
      setVerifyingOtp(true);
      await userApi.verifyEmailOtp(pendingEmail, otp);
      await refreshProfile();
      setPendingEmail(null);
      setOtpInput('');
      setEmailInput('');
      setEditingEmail(false);
      setCooldown(0);
      toast('Đã xác thực và liên kết email thành công.');
    } catch (err) {
      const msg = apiErrorMessage(err, 'Mã xác thực không chính xác hoặc đã hết hạn.');
      setEmailError(msg);
      toast(msg, { tone: 'error' });
    } finally {
      setVerifyingOtp(false);
    }
  };

  const showEmailVerificationForm = !user?.email || editingEmail;
  const hasVerifiedEmail = !!user?.email;

  const handleSendPasswordOtp = async () => {
    const normalized = pwEmailInput.trim();
    setPwError(null);
    if (!normalized) {
      setPwError('Vui lòng nhập lại email đã xác thực của tài khoản.');
      return;
    }
    try {
      setSendingPwOtp(true);
      const res = await userApi.sendPasswordChangeOtp(normalized);
      setPwPendingEmail(res.email);
      setPwOtpInput('');
      setPwCooldown(res.resendCooldownSeconds || 60);
      toast(res.message || `Đã gửi mã xác thực đổi mật khẩu tới ${res.email}.`);
    } catch (err) {
      const msg = apiErrorMessage(err, 'Không thể gửi mã xác thực đổi mật khẩu tới Gmail.');
      setPwError(msg);
      toast(msg, { tone: 'error' });
    } finally {
      setSendingPwOtp(false);
    }
  };

  const handleChangePassword = async (e: React.FormEvent) => {
    e.preventDefault();
    setPwError(null);
    if (!currentPassword) {
      setPwError('Vui lòng nhập mật khẩu hiện tại.');
      return;
    }
    if (newPassword.length < 6) {
      setPwError('Mật khẩu mới phải có ít nhất 6 ký tự.');
      return;
    }
    if (newPassword !== confirmPassword) {
      setPwError('Xác nhận mật khẩu mới không khớp.');
      return;
    }

    if (hasVerifiedEmail) {
      const targetEmail = (pwPendingEmail || pwEmailInput).trim();
      if (!targetEmail) {
        setPwError('Vui lòng nhập lại email đã xác thực và gửi mã về Gmail.');
        return;
      }
      if (!/^\d{6}$/.test(pwOtpInput.trim())) {
        setPwError('Vui lòng nhập mã xác thực 6 chữ số đã gửi về Gmail.');
        return;
      }
      try {
        setChangingPassword(true);
        const res = await userApi.changePassword({
          currentPassword,
          newPassword,
          email: targetEmail,
          otp: pwOtpInput.trim(),
        });
        setCurrentPassword('');
        setNewPassword('');
        setConfirmPassword('');
        setPwEmailInput('');
        setPwPendingEmail(null);
        setPwOtpInput('');
        setPwCooldown(0);
        toast(res.message || 'Đổi mật khẩu thành công.');
      } catch (err) {
        const msg = apiErrorMessage(err, 'Không thể đổi mật khẩu. Vui lòng kiểm tra lại thông tin.');
        setPwError(msg);
        toast(msg, { tone: 'error' });
      } finally {
        setChangingPassword(false);
      }
      return;
    }

    try {
      setChangingPassword(true);
      const res = await userApi.changePassword({
        currentPassword,
        newPassword,
      });
      setCurrentPassword('');
      setNewPassword('');
      setConfirmPassword('');
      toast(res.message || 'Đổi mật khẩu thành công.');
    } catch (err) {
      const msg = apiErrorMessage(err, 'Không thể đổi mật khẩu. Vui lòng kiểm tra mật khẩu hiện tại.');
      setPwError(msg);
      toast(msg, { tone: 'error' });
    } finally {
      setChangingPassword(false);
    }
  };

  return (
    <div className="stack" style={{ gap: 18 }}>
      <form className="panel stack" onSubmit={handleSubmit}>
        <div className="row wrap" style={{ gap: 16 }}>
          <div className="row" style={{ gap: 14, alignItems: 'center' }}>
            <div className="avatar" style={{ width: 64, height: 64, fontSize: 22, overflow: 'hidden', flexShrink: 0 }}>
              {user?.avatarUrl ? (
                <img
                  src={resolveAvatarUrl(user.avatarUrl)}
                  alt={user.fullName || user.username}
                  style={{ width: '100%', height: '100%', objectFit: 'cover' }}
                />
              ) : (
                initials(user?.fullName, user?.username)
              )}
            </div>
            <div>
              <h3>{user?.fullName || 'Khách hàng LaptopStore'}</h3>
              <small className="muted" style={{ display: 'block' }}>
                Thành viên từ {user?.createdAt ? new Date(user.createdAt).toLocaleDateString('vi-VN') : '—'}
              </small>
              <div style={{ marginTop: 8 }}>
                <label className="btn sm" style={{ cursor: uploadingAvatar ? 'wait' : 'pointer' }}>
                  <Icon name="user" />
                  <span>{uploadingAvatar ? 'Đang tải ảnh...' : 'Tải ảnh đại diện'}</span>
                  <input
                    type="file"
                    accept="image/png,image/jpeg,image/webp"
                    onChange={(e) => void handleAvatarChange(e)}
                    disabled={uploadingAvatar}
                    style={{ position: 'absolute', width: 1, height: 1, opacity: 0, pointerEvents: 'none' }}
                  />
                </label>
              </div>
            </div>
          </div>
          <div className="row wrap push gap8">
            {user?.roles.map((r) => <Badge key={r} tone={r === 'ROLE_USER' ? 'neutral' : 'orange'}>{ROLE_LABEL[r] ?? r}</Badge>)}
            <Badge tone="green">{user?.status === 'ACTIVE' || !user?.status ? 'Đang hoạt động' : user.status}</Badge>
          </div>
        </div>
        <hr className="divider" style={{ margin: 0 }} />
        <div className="field-row">
          <label className="field"><span>Họ và tên</span>
            <input required value={fullName} onChange={(e) => setFullName(e.target.value)} autoComplete="name" />
          </label>
          <label className="field"><span>Số điện thoại</span>
            <input type="tel" value={phone} onChange={(e) => setPhone(e.target.value)} autoComplete="tel" placeholder="0901234567" />
          </label>
        </div>
        <label className="field"><span>Tên đăng nhập</span>
          <input value={user?.username || ''} readOnly />
        </label>
        <div className="form-actions">
          <button type="submit" className="btn primary" disabled={saving}>{saving ? 'Đang lưu...' : 'Lưu hồ sơ'}</button>
        </div>
      </form>

      {!isGoogleLogin && (
        <>
          <section className="panel stack">
            <div className="row between wrap" style={{ gap: 12 }}>
              <div>
                <h4>Liên kết &amp; xác thực Email (Gmail)</h4>
                <small className="muted">
                  {user?.email
                    ? 'Email của bạn đã được xác thực để nhận thông báo đơn hàng và khôi phục tài khoản.'
                    : 'Tài khoản đăng ký bằng tên đăng nhập chưa có email. Thêm Gmail và nhập mã OTP 6 chữ số để xác thực.'}
                </small>
              </div>
              {user?.email && !editingEmail && (
                <button
                  type="button"
                  className="btn sm"
                  onClick={() => {
                    setEditingEmail(true);
                    setEmailInput('');
                    setPendingEmail(null);
                    setEmailError(null);
                  }}
                >
                  <Icon name="edit" /> Đổi email
                </button>
              )}
            </div>

            {user?.email && !editingEmail ? (
              <div className="row wrap gap8" style={{ alignItems: 'center' }}>
                <strong>{user.email}</strong>
                <Badge tone="green"><Icon name="check" /> Đã xác thực</Badge>
              </div>
            ) : (
              showEmailVerificationForm && (
                <div className="stack" style={{ gap: 12 }}>
                  {emailError && (
                    <div className="notice red">
                      <Icon name="alert" />
                      <div>{emailError}</div>
                    </div>
                  )}
                  <div className="field-row" style={{ alignItems: 'flex-end' }}>
                    <label className="field" style={{ flex: 1 }}>
                      <span>Địa chỉ Gmail</span>
                      <input
                        type="email"
                        value={emailInput}
                        onChange={(e) => setEmailInput(e.target.value)}
                        placeholder="tenban@gmail.com"
                        autoComplete="email"
                        disabled={sendingOtp || verifyingOtp}
                      />
                    </label>
                    <div className="row gap8">
                      <button
                        type="button"
                        className="btn primary"
                        onClick={() => void handleSendOtp()}
                        disabled={sendingOtp || cooldown > 0}
                      >
                        <Icon name="send" />
                        {sendingOtp
                          ? 'Đang gửi...'
                          : cooldown > 0
                            ? `Gửi lại sau ${cooldown}s`
                            : pendingEmail
                              ? 'Gửi lại mã'
                              : 'Gửi mã xác thực'}
                      </button>
                      {user?.email && (
                        <button
                          type="button"
                          className="btn"
                          onClick={() => {
                            setEditingEmail(false);
                            setPendingEmail(null);
                            setEmailError(null);
                          }}
                        >
                          Hủy
                        </button>
                      )}
                    </div>
                  </div>

                  {pendingEmail && (
                    <div className="stack" style={{ gap: 10, paddingTop: 6 }}>
                      <small className="muted">
                        Mã xác thực 6 chữ số đã được gửi tới <strong>{pendingEmail}</strong> (hiệu lực 5 phút).
                      </small>
                      <div className="field-row" style={{ alignItems: 'flex-end' }}>
                        <label className="field" style={{ maxWidth: 260 }}>
                          <span>Mã xác thực 6 chữ số</span>
                          <input
                            inputMode="numeric"
                            maxLength={6}
                            value={otpInput}
                            onChange={(e) => setOtpInput(e.target.value.replace(/\D/g, '').slice(0, 6))}
                            placeholder="123456"
                          />
                        </label>
                        <button
                          type="button"
                          className="btn primary"
                          onClick={() => void handleVerifyOtp()}
                          disabled={verifyingOtp || otpInput.trim().length !== 6}
                        >
                          <Icon name="shield" />
                          {verifyingOtp ? 'Đang xác thực...' : 'Xác nhận email'}
                        </button>
                      </div>
                    </div>
                  )}
                </div>
              )
            )}
          </section>

          <form className="panel stack" onSubmit={handleChangePassword}>
            <div>
              <h4>Đổi mật khẩu</h4>
              <small className="muted">
                {hasVerifiedEmail
                  ? 'Tài khoản đã xác thực email: vui lòng nhập lại email xác thực để nhận mã 6 chữ số qua Gmail trước khi đổi mật khẩu.'
                  : 'Nhập mật khẩu hiện tại để đổi mật khẩu. Bạn nên liên kết Gmail ở mục trên để bật thêm bước xác thực mã OTP khi đổi mật khẩu.'}
              </small>
            </div>

            {pwError && (
              <div className="notice red">
                <Icon name="alert" />
                <div>{pwError}</div>
              </div>
            )}

            <label className="field">
              <span>Mật khẩu hiện tại</span>
              <input
                type="password"
                required
                value={currentPassword}
                onChange={(e) => setCurrentPassword(e.target.value)}
                autoComplete="current-password"
              />
            </label>

            <div className="field-row">
              <label className="field">
                <span>Mật khẩu mới</span>
                <input
                  type="password"
                  required
                  minLength={6}
                  value={newPassword}
                  onChange={(e) => setNewPassword(e.target.value)}
                  autoComplete="new-password"
                />
              </label>
              <label className="field">
                <span>Xác nhận mật khẩu mới</span>
                <input
                  type="password"
                  required
                  minLength={6}
                  value={confirmPassword}
                  onChange={(e) => setConfirmPassword(e.target.value)}
                  autoComplete="new-password"
                />
              </label>
            </div>

            {hasVerifiedEmail && (
              <div className="stack" style={{ gap: 10 }}>
                <div className="field-row" style={{ alignItems: 'flex-end' }}>
                  <label className="field" style={{ flex: 1 }}>
                    <span>Nhập lại email đã xác thực</span>
                    <input
                      type="email"
                      required
                      value={pwEmailInput}
                      onChange={(e) => setPwEmailInput(e.target.value)}
                      placeholder="tenban@gmail.com"
                      autoComplete="email"
                      disabled={sendingPwOtp || changingPassword}
                    />
                  </label>
                  <button
                    type="button"
                    className="btn"
                    onClick={() => void handleSendPasswordOtp()}
                    disabled={sendingPwOtp || pwCooldown > 0}
                  >
                    <Icon name="send" />
                    {sendingPwOtp
                      ? 'Đang gửi...'
                      : pwCooldown > 0
                        ? `Gửi lại sau ${pwCooldown}s`
                        : 'Gửi mã đổi mật khẩu'}
                  </button>
                </div>

                {pwPendingEmail && (
                  <div className="stack" style={{ gap: 6 }}>
                    <small className="muted">
                      Mã xác thực 6 chữ số đã gửi tới <strong>{pwPendingEmail}</strong> (hiệu lực 5 phút).
                    </small>
                    <label className="field" style={{ maxWidth: 280 }}>
                      <span>Mã xác thực đổi mật khẩu (6 chữ số)</span>
                      <input
                        inputMode="numeric"
                        maxLength={6}
                        required
                        value={pwOtpInput}
                        onChange={(e) => setPwOtpInput(e.target.value.replace(/\D/g, '').slice(0, 6))}
                        placeholder="123456"
                      />
                    </label>
                  </div>
                )}
              </div>
            )}

            <div className="form-actions">
              <button type="submit" className="btn primary" disabled={changingPassword}>
                <Icon name="lock" />
                {changingPassword ? 'Đang cập nhật...' : 'Đổi mật khẩu'}
              </button>
            </div>
          </form>
        </>
      )}
    </div>
  );
};

const AddressBook: React.FC = () => {
  const toast = useToast();
  const [addresses, setAddresses] = useState<Address[]>([]);
  const [loading, setLoading] = useState(true);
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<Address | null>(null);
  const [form, setForm] = useState<CreateAddressRequest>(EMPTY_ADDRESS);
  const [saving, setSaving] = useState(false);
  const [settingDefaultId, setSettingDefaultId] = useState<number | null>(null);
  const [formError, setFormError] = useState<string | null>(null);
  const [deleting, setDeleting] = useState<Address | null>(null);

  const load = useCallback(async () => {
    try {
      setLoading(true);
      setAddresses(await userApi.getAddresses());
    } catch {
      toast('Không tải được sổ địa chỉ.', { tone: 'error' });
    } finally {
      setLoading(false);
    }
  }, [toast]);

  useEffect(() => { void load(); }, [load]);

  const set = (key: keyof CreateAddressRequest) => (e: React.ChangeEvent<HTMLInputElement>) =>
    setForm((f) => ({ ...f, [key]: key === 'isDefault' ? e.target.checked : e.target.value }));

  const openCreateModal = () => {
    setEditing(null);
    setForm(EMPTY_ADDRESS);
    setFormError(null);
    setModalOpen(true);
  };

  const openEditModal = (addr: Address) => {
    setEditing(addr);
    setForm({
      recipientName: addr.recipientName || '',
      phone: addr.phone || '',
      street: addr.street || '',
      ward: addr.ward || '',
      district: addr.district || '',
      city: addr.city || '',
      postalCode: addr.postalCode || '',
      isDefault: !!addr.isDefault,
    });
    setFormError(null);
    setModalOpen(true);
  };

  const handleSaveAddress = async (e: React.FormEvent) => {
    e.preventDefault();
    setFormError(null);
    if (!form.recipientName.trim() || !form.phone.trim() || !form.street.trim() || !form.city.trim()) {
      setFormError('Vui lòng điền đầy đủ các trường bắt buộc (*).');
      return;
    }
    if (!isValidVietnamPhone(form.phone)) {
      setFormError(VIETNAM_PHONE_ERROR);
      return;
    }
    const trimmed = (v?: string) => (v && v.trim() ? v.trim() : undefined);
    const payload: CreateAddressRequest = {
      recipientName: form.recipientName.trim(),
      phone: normalizeVietnamPhone(form.phone),
      street: form.street.trim(),
      city: form.city.trim(),
      ward: trimmed(form.ward),
      district: trimmed(form.district),
      postalCode: trimmed(form.postalCode),
      isDefault: editing ? !!form.isDefault : (form.isDefault || addresses.length === 0),
    };
    try {
      setSaving(true);
      if (editing) {
        await userApi.updateAddress(editing.id, payload);
        toast('Đã cập nhật địa chỉ.');
      } else {
        await userApi.createAddress(payload);
        toast('Đã lưu địa chỉ.');
      }
      setModalOpen(false);
      setEditing(null);
      setForm(EMPTY_ADDRESS);
      await load();
    } catch (err) {
      setFormError(apiErrorMessage(err, editing ? 'Lỗi khi cập nhật địa chỉ. Vui lòng thử lại.' : 'Lỗi khi thêm địa chỉ. Vui lòng thử lại.'));
    } finally {
      setSaving(false);
    }
  };

  const handleSetDefault = async (addr: Address) => {
    try {
      setSettingDefaultId(addr.id);
      await userApi.updateAddress(addr.id, {
        recipientName: addr.recipientName,
        phone: addr.phone,
        street: addr.street,
        ward: addr.ward,
        district: addr.district,
        city: addr.city,
        postalCode: addr.postalCode,
        isDefault: true,
      });
      toast('Đã đặt làm địa chỉ mặc định.');
      await load();
    } catch (err) {
      toast(apiErrorMessage(err, 'Không thể đặt địa chỉ mặc định.'), { tone: 'error' });
    } finally {
      setSettingDefaultId(null);
    }
  };

  const confirmDelete = async () => {
    if (!deleting) return;
    try {
      await userApi.deleteAddress(deleting.id);
      setAddresses((prev) => prev.filter((a) => a.id !== deleting.id));
      toast('Đã xóa địa chỉ.');
    } catch (err) {
      toast(apiErrorMessage(err, 'Không thể xóa địa chỉ.'), { tone: 'error' });
    } finally {
      setDeleting(null);
    }
  };

  return (
    <>
      <div className="row between" style={{ marginBottom: 16 }}>
        <span className="muted small">{addresses.length} địa chỉ đã lưu</span>
        <button type="button" className="btn primary sm" onClick={openCreateModal}>
          <Icon name="plus" /> Thêm địa chỉ
        </button>
      </div>

      {loading ? <Spinner /> : addresses.length === 0 ? (
        <EmptyState icon="home" title="Chưa có địa chỉ nhận hàng" copy="Thêm địa chỉ để thanh toán nhanh hơn trong lần mua tiếp theo.">
          <button type="button" className="btn primary" onClick={openCreateModal}>Thêm địa chỉ đầu tiên</button>
        </EmptyState>
      ) : (
        <div className="stack" style={{ gap: 14 }}>
          {addresses.map((addr) => (
            <article className="panel row between wrap" key={addr.id} style={addr.isDefault ? { borderColor: '#f2ceb8' } : undefined}>
              <div style={{ minWidth: 0 }}>
                <div className="row wrap gap8">
                  <strong>{addr.recipientName}</strong>
                  <span className="muted small">{addr.phone}</span>
                  {addr.isDefault && <Badge tone="orange">Mặc định</Badge>}
                </div>
                <p className="small muted" style={{ marginTop: 6 }}>
                  {[addr.street, addr.ward, addr.district, addr.city, addr.postalCode].filter(Boolean).join(', ')}
                </p>
              </div>
              <div className="row wrap gap8">
                {!addr.isDefault && (
                  <button
                    type="button"
                    className="btn sm"
                    disabled={settingDefaultId === addr.id}
                    onClick={() => void handleSetDefault(addr)}
                  >
                    <Icon name="check" /> {settingDefaultId === addr.id ? 'Đang đặt...' : 'Đặt mặc định'}
                  </button>
                )}
                <button type="button" className="btn sm" onClick={() => openEditModal(addr)}>
                  <Icon name="edit" /> Chỉnh sửa
                </button>
                <button type="button" className="btn sm danger" onClick={() => setDeleting(addr)}>
                  <Icon name="trash" /> Xóa
                </button>
              </div>
            </article>
          ))}
        </div>
      )}

      <Modal
        open={modalOpen}
        title={editing ? 'Chỉnh sửa địa chỉ' : 'Thêm địa chỉ nhận hàng'}
        onClose={() => { setModalOpen(false); setEditing(null); }}
        wide
        actions={<>
          <button type="button" className="btn" onClick={() => { setModalOpen(false); setEditing(null); }}>Hủy</button>
          <button type="submit" form="address-form" className="btn primary" disabled={saving}>
            {saving ? 'Đang lưu...' : editing ? 'Cập nhật địa chỉ' : 'Lưu địa chỉ'}
          </button>
        </>}
      >
        <form id="address-form" className="stack" onSubmit={handleSaveAddress}>
          {formError && <div className="notice red"><Icon name="alert" /><div>{formError}</div></div>}
          <div className="field-row">
            <label className="field"><span>Họ tên người nhận *</span><input required value={form.recipientName} onChange={set('recipientName')} autoComplete="name" /></label>
            <label className="field"><span>Số điện thoại *</span><input type="tel" required value={form.phone} onChange={set('phone')} autoComplete="tel" /></label>
          </div>
          <label className="field"><span>Số nhà, tên đường *</span><input required value={form.street} onChange={set('street')} placeholder="273 An Dương Vương" autoComplete="address-line1" /></label>
          <div className="field-row">
            <label className="field"><span>Phường / Xã</span><input value={form.ward} onChange={set('ward')} /></label>
            <label className="field"><span>Quận / Huyện</span><input value={form.district} onChange={set('district')} /></label>
          </div>
          <div className="field-row">
            <label className="field"><span>Tỉnh / Thành phố *</span><input required value={form.city} onChange={set('city')} placeholder="TP. Hồ Chí Minh" /></label>
            <label className="field"><span>Mã bưu chính</span><input value={form.postalCode} onChange={set('postalCode')} /></label>
          </div>
          <label className="check-label"><input type="checkbox" checked={!!form.isDefault} onChange={set('isDefault')} />Đặt làm địa chỉ mặc định</label>
        </form>
      </Modal>

      <Modal
        open={!!deleting}
        title="Xóa địa chỉ này?"
        onClose={() => setDeleting(null)}
        actions={<>
          <button type="button" className="btn" onClick={() => setDeleting(null)}>Hủy</button>
          <button type="button" className="btn primary" onClick={() => void confirmDelete()}>Xóa địa chỉ</button>
        </>}
      >
        <p className="muted">Địa chỉ của {deleting?.recipientName} sẽ được xóa khỏi sổ địa chỉ.</p>
      </Modal>
    </>
  );
};

/** /profile: hồ sơ cá nhân; /me/addresses: sổ địa chỉ. */
export const ProfilePage: React.FC = () => {
  const { pathname } = useLocation();
  const isAddresses = pathname.startsWith('/me/addresses');
  return (
    <AccountLayout title={isAddresses ? 'Sổ địa chỉ' : 'Hồ sơ của tôi'} sub={isAddresses ? 'Quản lý địa chỉ nhận hàng cho những lần mua sau.' : undefined}>
      {isAddresses ? <AddressBook /> : <ProfileForm />}
    </AccountLayout>
  );
};
