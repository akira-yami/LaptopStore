import React, { useMemo } from 'react';
import { Link } from 'react-router-dom';
import { Icon } from '@/components/ui';
import { InventoryStock } from '@/modules/inventory/types';

interface LowStockChartProps {
  items: InventoryStock[] | null;
  threshold?: number;
}

export const LowStockChart: React.FC<LowStockChartProps> = ({ items, threshold = 5 }) => {
  const sortedItems = useMemo(() => {
    if (!items) return [];
    return [...items]
      .sort((a, b) => a.quantity - b.quantity || a.sku.localeCompare(b.sku))
      .slice(0, 6);
  }, [items]);

  return (
    <section className="panel">
      <div className="chart-panel-head">
        <div>
          <h3>Tồn kho sắp hết</h3>
          <p className="chart-panel-sub">Biến thể có số lượng ≤ {threshold} máy cần ưu tiên nhập</p>
        </div>
        <Link to="../inventory?low=1" className="text-btn small">
          Kho hàng <Icon name="arrow-right" />
        </Link>
      </div>

      {items === null ? (
        <p className="small muted">Không tải được dữ liệu kho.</p>
      ) : sortedItems.length === 0 ? (
        <p className="small muted">Tồn kho đang ổn định.</p>
      ) : (
        <div className="hbar-list" role="img" aria-label="Biểu đồ tồn kho sắp hết">
          {sortedItems.map((s) => {
            const pct = s.quantity <= 0 ? 4 : Math.min(100, Math.round((s.quantity / threshold) * 100));
            const severity = s.quantity <= 0 ? 'critical' : s.quantity <= 2 ? 'high' : 'warn';
            return (
              <div key={s.variantId} className="hbar-item">
                <div className="hbar-head">
                  <div style={{ minWidth: 0 }}>
                    <div className="hbar-name" title={s.productName}>{s.productName}</div>
                    <div className="hbar-sku">{s.sku}</div>
                  </div>
                  <span className={`badge ${s.quantity === 0 ? 'red' : 'orange'}`}>
                    {s.quantity} máy
                  </span>
                </div>
                <div className="hbar-track">
                  <div className={`hbar-fill ${severity}`} style={{ width: `${pct}%` }} />
                </div>
              </div>
            );
          })}
        </div>
      )}
    </section>
  );
};
