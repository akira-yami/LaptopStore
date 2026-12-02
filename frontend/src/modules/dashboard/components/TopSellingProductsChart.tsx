import React from 'react';
import { formatMoney } from '@/components/ui';
import { TopSellingProduct } from '@/modules/order/types';

interface TopSellingProductsChartProps {
  items: TopSellingProduct[] | null;
  loading: boolean;
  error: boolean;
  showRevenue: boolean;
}

export const TopSellingProductsChart: React.FC<TopSellingProductsChartProps> = ({
  items,
  loading,
  error,
  showRevenue,
}) => {
  const maxSold = items && items.length > 0
    ? Math.max(...items.map((item) => item.totalQuantitySold), 1)
    : 1;

  return (
    <section className="panel">
      <div className="chart-panel-head">
        <div>
          <h3>Top sản phẩm bán chạy</h3>
          <p className="chart-panel-sub">Xếp hạng theo số lượng máy từ đơn đã giao</p>
        </div>
      </div>

      {error ? (
        <p className="small muted">Không tải được dữ liệu sản phẩm bán chạy.</p>
      ) : loading && !items ? (
        <p className="small muted">Đang tải dữ liệu bán chạy...</p>
      ) : !items || items.length === 0 ? (
        <p className="small muted">Chưa có dữ liệu đơn đã giao.</p>
      ) : (
        <div className="hbar-list" role="img" aria-label="Biểu đồ top sản phẩm bán chạy">
          {items.map((item, idx) => {
            const pct = Math.max(6, Math.round((item.totalQuantitySold / maxSold) * 100));
            return (
              <div key={item.productId} className="hbar-item">
                <div className="hbar-head">
                  <div className="hbar-title-group">
                    <span className={`hbar-rank ${idx < 3 ? 'top' : ''}`}>#{idx + 1}</span>
                    <span className="hbar-name" title={item.productName}>{item.productName}</span>
                  </div>
                  <div className="hbar-meta">
                    <strong>{item.totalQuantitySold} máy</strong>
                    {showRevenue && item.totalRevenue !== null && (
                      <span className="muted">· {formatMoney(item.totalRevenue)}</span>
                    )}
                  </div>
                </div>
                <div className="hbar-track">
                  <div className="hbar-fill sales" style={{ width: `${pct}%` }} />
                </div>
              </div>
            );
          })}
        </div>
      )}
    </section>
  );
};
