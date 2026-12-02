import {
  apiErrorMessage,
  Badge,
  formatDateTime,
  Icon,
  PageHeading,
  Pager,
  Spinner,
} from '@/components/ui';
import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { inventoryApi } from '../../api/inventoryApi';
import { StockMovement } from '../../types';

const PAGE_SIZE = 20;

const TYPE_FILTERS = [
  { value: '', label: 'Tất cả' },
  { value: 'PURCHASE_RECEIPT', label: 'Nhập kho' },
  { value: 'SALE', label: 'Bán hàng' },
  { value: 'CANCEL_RESTORE', label: 'Hoàn hủy' },
  { value: 'RETURN', label: 'Trả hàng' },
  { value: 'IN', label: 'Điều chỉnh tăng' },
  { value: 'OUT', label: 'Điều chỉnh giảm' },
];

const MOVEMENT_TYPE_META: Record<string, { label: string; tone: 'green' | 'red' | 'orange' | 'blue' | 'neutral' }> = {
  PURCHASE_RECEIPT: { label: 'Nhập kho', tone: 'green' },
  SALE: { label: 'Bán hàng', tone: 'red' },
  CANCEL_RESTORE: { label: 'Hoàn hủy', tone: 'blue' },
  RETURN: { label: 'Trả hàng', tone: 'orange' },
  IN: { label: 'Điều chỉnh tăng', tone: 'green' },
  OUT: { label: 'Điều chỉnh giảm', tone: 'red' },
};

const formatReference = (type?: string, id?: string): string => {
  if (!type) return '—';
  const map: Record<string, string> = {
    PURCHASE_ORDER: 'Phiếu nhập',
    ORDER: 'Đơn hàng',
    MANUAL_ADJUSTMENT: 'Điều chỉnh tay',
    DEMO_SEED: 'Khởi tạo dữ liệu',
  };
  const label = map[type] ?? type;
  if (!id || id === 'N/A') return label;
  return `${label} #${id}`;
};

const StockMovementHistoryPage: React.FC = () => {
  const [movements, setMovements] = useState<StockMovement[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [typeFilter, setTypeFilter] = useState('');
  const [keyword, setKeyword] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const fetchHistory = useCallback(async (targetPage: number, targetType: string) => {
    try {
      setLoading(true);
      setError(null);
      const response = await inventoryApi.getAllMovements(
        targetPage,
        PAGE_SIZE,
        targetType || undefined,
      );
      setMovements(response.data.content ?? []);
      setTotalPages(response.data.totalPages ?? 0);
      setTotalElements(response.data.totalElements ?? 0);
    } catch (err) {
      setError(apiErrorMessage(err, 'Không thể tải lịch sử biến động kho.'));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void fetchHistory(page, typeFilter);
  }, [fetchHistory, page, typeFilter]);

  const visible = useMemo(() => {
    const q = keyword.trim().toLowerCase();
    if (!q) return movements;
    return movements.filter((m) => {
      const actor = (m.createdByName || (m.createdByUserId ? `Người dùng #${m.createdByUserId}` : 'Hệ thống')).toLowerCase();
      return (
        (m.productName ?? '').toLowerCase().includes(q)
        || (m.sku ?? '').toLowerCase().includes(q)
        || actor.includes(q)
        || (m.referenceId ?? '').toLowerCase().includes(q)
        || (m.note ?? '').toLowerCase().includes(q)
      );
    });
  }, [movements, keyword]);

  return (
    <>
      <PageHeading
        eyebrow="Vận hành / Lịch sử kho"
        title="Lịch sử biến động kho"
        sub="Theo dõi đầy đủ mọi giao dịch nhập, xuất, hoàn hủy và điều chỉnh tồn kho kèm người thực hiện."
        actions={(
          <>
            <Link to="../inventory" className="btn sm">
              <Icon name="arrow-left" /> Tồn kho hiện tại
            </Link>
            <button type="button" className="btn sm" onClick={() => void fetchHistory(page, typeFilter)}>
              <Icon name="refresh" /> Làm mới
            </button>
          </>
        )}
      />

      <div className="ops-toolbar">
        <label className="search">
          <Icon name="search" />
          <input
            value={keyword}
            onChange={(e) => setKeyword(e.target.value)}
            placeholder="Tìm sản phẩm, SKU, người thực hiện, chứng từ hoặc ghi chú..."
            aria-label="Tìm lịch sử kho"
          />
        </label>
        <div className="chips" style={{ margin: 0 }}>
          {TYPE_FILTERS.map((f) => (
            <button
              key={f.value}
              type="button"
              className={`chip ${typeFilter === f.value ? 'active' : ''}`}
              onClick={() => {
                setTypeFilter(f.value);
                setPage(0);
              }}
            >
              {f.label}
            </button>
          ))}
        </div>
        <span className="small muted push">{totalElements} bản ghi</span>
      </div>

      {loading ? (
        <Spinner label="Đang tải lịch sử biến động kho" />
      ) : (
        <div className="table-wrap">
          <table className="data-table">
            <thead>
              <tr>
                <th>Thời gian</th>
                <th>Sản phẩm / SKU</th>
                <th>Loại</th>
                <th>Thay đổi</th>
                <th>Tồn trước → Sau</th>
                <th>Tham chiếu</th>
                <th>Người thực hiện</th>
                <th>Ghi chú</th>
              </tr>
            </thead>
            <tbody>
              {error ? (
                <tr>
                  <td colSpan={8} className="table-empty">{error}</td>
                </tr>
              ) : visible.length === 0 ? (
                <tr>
                  <td colSpan={8} className="table-empty">Chưa có biến động kho nào phù hợp bộ lọc.</td>
                </tr>
              ) : (
                visible.map((m) => {
                  const meta = MOVEMENT_TYPE_META[m.type] ?? { label: m.type, tone: 'neutral' as const };
                  const actorName = m.createdByName?.trim()
                    || (m.createdByUserId ? `Người dùng #${m.createdByUserId}` : 'Hệ thống');
                  return (
                    <tr key={m.id}>
                      <td className="small muted">{formatDateTime(m.createdAt)}</td>
                      <td>
                        <div className="primary-cell">{m.productName}</div>
                        <div className="subcell">{m.sku}{m.variantName ? ` · ${m.variantName}` : ''}</div>
                      </td>
                      <td>
                        <Badge tone={meta.tone}>{meta.label}</Badge>
                      </td>
                      <td style={{ color: m.delta > 0 ? 'var(--green)' : 'var(--red)', fontWeight: 700 }}>
                        {m.delta > 0 ? `+${m.delta}` : m.delta}
                      </td>
                      <td>{m.quantityBefore} → {m.quantityAfter}</td>
                      <td className="small">
                        {m.referenceType === 'ORDER' && m.referenceId && m.referenceId !== 'N/A' ? (
                          <Link to={`../orders/${m.referenceId}`} className="primary-cell">
                            {formatReference(m.referenceType, m.referenceId)}
                          </Link>
                        ) : (
                          <span>{formatReference(m.referenceType, m.referenceId)}</span>
                        )}
                      </td>
                      <td>
                        <div className="primary-cell">{actorName}</div>
                        {m.createdByUserId && <div className="subcell">ID #{m.createdByUserId}</div>}
                      </td>
                      <td style={{ whiteSpace: 'normal', maxWidth: 260 }}>{m.note || '—'}</td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      )}

      <Pager page={page} totalPages={totalPages} onChange={setPage} />
    </>
  );
};

export default StockMovementHistoryPage;
