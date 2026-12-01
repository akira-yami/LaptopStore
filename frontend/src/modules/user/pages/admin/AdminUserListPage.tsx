import { useAuth } from '@/app/providers/AuthProvider';
import { apiErrorMessage, Badge, formatDateTime, Icon, Modal, PageHeading, Pager, Spinner, useToast } from '@/components/ui';
import { ROLES } from '@/constants/roles';
import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { adminUserApi } from '../../api/userApi';
import { UserProfile } from '../../types';

const ALL_ROLES = [
  { value: ROLES.USER, label: 'Khách hàng (ROLE_USER)' },
  { value: ROLES.STAFF, label: 'Nhân viên (ROLE_STAFF)' },
  { value: ROLES.ADMIN, label: 'Quản trị viên (ROLE_ADMIN)' },
];

const ROLE_RANK: Record<string, number> = {
  [ROLES.USER]: 1,
  [ROLES.STAFF]: 2,
  [ROLES.ADMIN]: 3,
};

const getMaxRoleRank = (roles?: string[]): number => {
  if (!roles || roles.length === 0) return 0;
  return roles.reduce((max, r) => Math.max(max, ROLE_RANK[r] ?? Number.MAX_SAFE_INTEGER), 0);
};

const STATUS_FILTERS = [
  { value: '', label: 'Tất cả' },
  { value: 'ACTIVE', label: 'Đang hoạt động' },
  { value: 'LOCKED', label: 'Đã khóa' },
];
const PAGE_SIZE = 20;

const roleLabel = (role: string) => {
  if (role === ROLES.ADMIN) return 'Admin';
  if (role === ROLES.STAFF) return 'Staff';
  if (role === ROLES.USER) return 'User';
  return role;
};

export const AdminUserListPage: React.FC = () => {
  const { user: currentUser } = useAuth();
  const toast = useToast();
  const [users, setUsers] = useState<UserProfile[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [keyword, setKeyword] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [roleFilter, setRoleFilter] = useState('');

  const [roleTarget, setRoleTarget] = useState<UserProfile | null>(null);
  const [selectedRoles, setSelectedRoles] = useState<string[]>([]);
  const [savingRoles, setSavingRoles] = useState(false);
  const [togglingId, setTogglingId] = useState<number | null>(null);

  const actorMaxRank = useMemo(() => getMaxRoleRank(currentUser?.roles), [currentUser?.roles]);

  const canManageUser = useCallback(
    (target: UserProfile) => {
      if (!currentUser || currentUser.id === target.id) return false;
      return getMaxRoleRank(target.roles) < actorMaxRank;
    },
    [currentUser, actorMaxRank],
  );

  const loadUsers = useCallback(async (targetPage: number, searchKeyword: string, status: string, role: string) => {
    try {
      setLoading(true);
      setError(null);
      const res = await adminUserApi.getAllUsers({
        page: targetPage,
        size: PAGE_SIZE,
        ...(searchKeyword.trim() ? { keyword: searchKeyword.trim() } : {}),
        ...(status ? { status } : {}),
        ...(role ? { role } : {}),
      });
      setUsers(res.content);
      setTotalPages(res.totalPages);
      setTotalElements(res.totalElements);
    } catch (err) {
      setError(apiErrorMessage(err, 'Không thể tải danh sách người dùng.'));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadUsers(page, keyword, statusFilter, roleFilter);
  }, [loadUsers, page, keyword, statusFilter, roleFilter]);

  const visible = users;

  const handleToggleStatus = async (user: UserProfile) => {
    if (!canManageUser(user)) {
      toast('Không thể tự khóa hoặc thao tác với tài khoản ngang cấp/cao hơn.', { tone: 'error' });
      return;
    }
    const nextStatus = user.status === 'ACTIVE' ? 'LOCKED' : 'ACTIVE';
    const actionLabel = nextStatus === 'LOCKED' ? 'khóa' : 'mở khóa';
    if (!window.confirm(`Xác nhận ${actionLabel} tài khoản ${user.username}? Phiên đăng nhập hiện tại của tài khoản này sẽ bị thu hồi.`)) {
      return;
    }
    try {
      setTogglingId(user.id);
      const updated = await adminUserApi.updateUserStatus(user.id, nextStatus);
      setUsers((prev) => prev.map((item) => (item.id === updated.id ? updated : item)));
      toast(`Đã ${actionLabel} tài khoản ${updated.username}.`);
    } catch (err) {
      toast(apiErrorMessage(err, `Không thể ${actionLabel} tài khoản.`), { tone: 'error' });
    } finally {
      setTogglingId(null);
    }
  };

  const openRoleModal = (user: UserProfile) => {
    if (!canManageUser(user)) {
      toast('Không thể tự phân quyền hoặc thay đổi vai trò tài khoản ngang cấp/cao hơn.', { tone: 'error' });
      return;
    }
    setRoleTarget(user);
    setSelectedRoles([...user.roles]);
  };

  const toggleRoleChoice = (role: string) => {
    setSelectedRoles((prev) =>
      prev.includes(role) ? prev.filter((r) => r !== role) : [...prev, role]
    );
  };

  const saveRoles = async () => {
    if (!roleTarget) return;
    if (selectedRoles.length === 0) {
      toast('Mỗi tài khoản phải có ít nhất một vai trò.', { tone: 'error' });
      return;
    }
    try {
      setSavingRoles(true);
      const updated = await adminUserApi.updateUserRoles(roleTarget.id, selectedRoles);
      setUsers((prev) => prev.map((item) => (item.id === updated.id ? updated : item)));
      toast(`Đã cập nhật vai trò cho ${updated.username}.`);
      setRoleTarget(null);
    } catch (err) {
      toast(apiErrorMessage(err, 'Không thể cập nhật vai trò tài khoản.'), { tone: 'error' });
    } finally {
      setSavingRoles(false);
    }
  };

  return (
    <>
      <PageHeading
        eyebrow="Quản trị hệ thống / Tài khoản"
        title="Quản lý người dùng"
        sub="Tra cứu tài khoản, phân quyền vai trò và kiểm soát trạng thái truy cập."
        actions={(
          <button type="button" className="btn sm" onClick={() => void loadUsers(page, keyword, statusFilter, roleFilter)}>
            <Icon name="refresh" /> Làm mới
          </button>
        )}
      />

      <div className="ops-toolbar">
        <label className="search">
          <Icon name="search" />
          <input
            value={keyword}
            onChange={(e) => {
              setKeyword(e.target.value);
              setPage(0);
            }}
            placeholder="Tìm tên đăng nhập, họ tên, email hoặc số điện thoại..."
            aria-label="Tìm người dùng"
          />
        </label>
        <div className="chips" style={{ margin: 0 }}>
          {STATUS_FILTERS.map((f) => (
            <button
              key={f.value}
              type="button"
              className={`chip ${statusFilter === f.value ? 'active' : ''}`}
              onClick={() => { setStatusFilter(f.value); setPage(0); }}
            >
              {f.label}
            </button>
          ))}
        </div>
        <select
          className="btn sm"
          value={roleFilter}
          onChange={(e) => { setRoleFilter(e.target.value); setPage(0); }}
          aria-label="Lọc vai trò"
        >
          <option value="">Tất cả vai trò</option>
          {ALL_ROLES.map((r) => (
            <option key={r.value} value={r.value}>{r.label}</option>
          ))}
        </select>
        <span className="small muted push">{totalElements} người dùng</span>
      </div>

      {loading ? <Spinner label="Đang tải danh sách người dùng" /> : (
        <div className="table-wrap">
          <table className="data-table">
            <thead>
              <tr>
                <th>Tài khoản</th>
                <th>Số điện thoại</th>
                <th>Vai trò</th>
                <th>Trạng thái</th>
                <th>Ngày tạo</th>
                <th style={{ textAlign: 'right' }}>Thao tác</th>
              </tr>
            </thead>
            <tbody>
              {error ? (
                <tr><td colSpan={6} className="table-empty">{error}</td></tr>
              ) : visible.length === 0 ? (
                <tr><td colSpan={6} className="table-empty">Không có người dùng nào phù hợp bộ lọc.</td></tr>
              ) : visible.map((u) => {
                const isActive = u.status === 'ACTIVE';
                const isSelf = currentUser?.id === u.id;
                const manageable = canManageUser(u);
                const disabledReason = isSelf
                  ? 'Không thể tự phân quyền hoặc tự khóa tài khoản của chính mình'
                  : 'Role ngang cấp hoặc thấp hơn không có quyền thay đổi tài khoản này';
                return (
                  <tr key={u.id}>
                    <td>
                      <div className="row wrap" style={{ gap: 6 }}>
                        <span className="primary-cell">{u.fullName || 'Chưa cập nhật tên'}</span>
                        {isSelf && <Badge tone="blue">Bạn</Badge>}
                      </div>
                      <div className="subcell">{u.username}</div>
                      {u.email && <div className="subcell">{u.email}</div>}
                    </td>
                    <td>{u.phone || '—'}</td>
                    <td>
                      <div className="row wrap" style={{ gap: 6 }}>
                        {u.roles.map((r) => (
                          <Badge key={r} tone={r === ROLES.ADMIN ? 'orange' : r === ROLES.STAFF ? 'blue' : 'neutral'}>
                            {roleLabel(r)}
                          </Badge>
                        ))}
                      </div>
                    </td>
                    <td>
                      <Badge tone={isActive ? 'green' : 'red'}>
                        {isActive ? 'Hoạt động' : u.status}
                      </Badge>
                    </td>
                    <td className="small muted">{formatDateTime(u.createdAt)}</td>
                    <td>
                      <div className="row" style={{ justifyContent: 'flex-end', gap: 8 }}>
                        <button
                          type="button"
                          className="btn sm"
                          disabled={!manageable}
                          title={!manageable ? disabledReason : undefined}
                          onClick={() => openRoleModal(u)}
                        >
                          Phân quyền
                        </button>
                        <button
                          type="button"
                          className={`btn sm ${isActive ? 'danger' : 'soft'}`}
                          disabled={!manageable || togglingId === u.id}
                          title={!manageable ? disabledReason : undefined}
                          onClick={() => void handleToggleStatus(u)}
                        >
                          {togglingId === u.id ? 'Đang lưu...' : isActive ? 'Khóa' : 'Mở khóa'}
                        </button>
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      <Pager page={page} totalPages={totalPages} onChange={setPage} />

      <Modal
        open={!!roleTarget}
        title={roleTarget ? `Phân quyền cho ${roleTarget.username}` : ''}
        onClose={() => setRoleTarget(null)}
        actions={(
          <>
            <button type="button" className="btn" onClick={() => setRoleTarget(null)}>Hủy</button>
            <button type="button" className="btn primary" disabled={savingRoles} onClick={() => void saveRoles()}>
              {savingRoles ? 'Đang lưu...' : 'Lưu vai trò'}
            </button>
          </>
        )}
      >
        <p className="muted" style={{ marginBottom: 14 }}>
          Chọn các vai trò áp dụng cho tài khoản này. Sau khi lưu, phiên đăng nhập cũ sẽ hết hiệu lực để áp dụng quyền mới ngay lập tức.
        </p>
        <div className="stack" style={{ gap: 10 }}>
          {ALL_ROLES.filter((r) => (ROLE_RANK[r.value] ?? 0) < actorMaxRank).map((r) => (
            <label key={r.value} className="row" style={{ gap: 10, cursor: 'pointer' }}>
              <input
                type="checkbox"
                checked={selectedRoles.includes(r.value)}
                onChange={() => toggleRoleChoice(r.value)}
              />
              <span>{r.label}</span>
            </label>
          ))}
        </div>
      </Modal>
    </>
  );
};

export default AdminUserListPage;
