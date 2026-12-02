import React, { useMemo, useState } from 'react';
import { formatMoney } from '@/components/ui';
import { RevenuePoint } from '@/modules/order/types';

interface RevenueOverTimeChartProps {
  data: RevenuePoint[] | null;
  loading: boolean;
  error: boolean;
  days: number;
  onChangeDays: (days: number) => void;
}

const RANGE_OPTIONS = [
  { label: '7 ngày', value: 7 },
  { label: '14 ngày', value: 14 },
  { label: '30 ngày', value: 30 },
];

function formatCompactVnd(value: number): string {
  if (value >= 1_000_000_000) {
    return `${(value / 1_000_000_000).toFixed(1).replace(/\.0$/, '')}tỷ`;
  }
  if (value >= 1_000_000) {
    return `${(value / 1_000_000).toFixed(1).replace(/\.0$/, '')}tr`;
  }
  if (value >= 1_000) {
    return `${Math.round(value / 1_000)}k`;
  }
  return String(Math.round(value));
}

function formatShortDate(isoDate: string): string {
  const parts = isoDate.split('-');
  if (parts.length !== 3) return isoDate;
  return `${parts[2]}/${parts[1]}`;
}

export const RevenueOverTimeChart: React.FC<RevenueOverTimeChartProps> = ({
  data,
  loading,
  error,
  days,
  onChangeDays,
}) => {
  const [hoveredIdx, setHoveredIdx] = useState<number | null>(null);

  const summary = useMemo(() => {
    if (!data || data.length === 0) {
      return { totalRevenue: 0, totalOrders: 0, maxRevenue: 0 };
    }
    let totalRevenue = 0;
    let totalOrders = 0;
    let maxRevenue = 0;
    for (const point of data) {
      const rev = Number(point.revenue) || 0;
      totalRevenue += rev;
      totalOrders += Number(point.orderCount) || 0;
      if (rev > maxRevenue) maxRevenue = rev;
    }
    return { totalRevenue, totalOrders, maxRevenue };
  }, [data]);

  const width = 760;
  const height = 240;
  const padLeft = 58;
  const padRight = 18;
  const padTop = 18;
  const padBottom = 34;
  const plotW = width - padLeft - padRight;
  const plotH = height - padTop - padBottom;

  const yMax = summary.maxRevenue > 0 ? summary.maxRevenue * 1.15 : 1_000_000;
  const yTicks = [0, 0.25, 0.5, 0.75, 1];

  const points = useMemo(() => {
    if (!data || data.length === 0) return [];
    const divisor = Math.max(data.length - 1, 1);
    return data.map((item, idx) => {
      const rev = Number(item.revenue) || 0;
      const x = data.length === 1 ? padLeft + plotW / 2 : padLeft + (idx / divisor) * plotW;
      const y = padTop + plotH - (rev / yMax) * plotH;
      return { ...item, revenue: rev, x, y, idx };
    });
  }, [data, plotH, plotW, yMax]);

  const linePath = points
    .map((p, idx) => `${idx === 0 ? 'M' : 'L'} ${p.x.toFixed(1)} ${p.y.toFixed(1)}`)
    .join(' ');

  const areaPath = points.length > 0
    ? `${linePath} L ${points[points.length - 1].x.toFixed(1)} ${(padTop + plotH).toFixed(1)} L ${points[0].x.toFixed(1)} ${(padTop + plotH).toFixed(1)} Z`
    : '';

  const activePoint = hoveredIdx !== null && points[hoveredIdx]
    ? points[hoveredIdx]
    : points[points.length - 1] ?? null;

  const xLabelStep = points.length <= 7 ? 1 : points.length <= 14 ? 2 : 5;

  return (
    <section className="panel">
      <div className="chart-panel-head">
        <div>
          <h3>Doanh thu theo thời gian</h3>
          <p className="chart-panel-sub">Tổng hợp đơn hàng đã giao thành công trong {days} ngày gần nhất</p>
        </div>
        <div className="chart-range-tabs" role="group" aria-label="Chọn khoảng thời gian doanh thu">
          {RANGE_OPTIONS.map((opt) => (
            <button
              key={opt.value}
              type="button"
              className={`chart-range-btn ${days === opt.value ? 'active' : ''}`}
              onClick={() => onChangeDays(opt.value)}
            >
              {opt.label}
            </button>
          ))}
        </div>
      </div>

      {error ? (
        <p className="small muted">Không tải được biểu đồ doanh thu.</p>
      ) : loading && !data ? (
        <p className="small muted">Đang tải biểu đồ doanh thu...</p>
      ) : !data || data.length === 0 ? (
        <p className="small muted">Chưa có dữ liệu doanh thu trong khoảng thời gian này.</p>
      ) : (
        <>
          <div className="chart-summary-strip">
            <div>
              Tổng kỳ ({days} ngày): <strong>{formatMoney(summary.totalRevenue)}</strong> ·{' '}
              <strong>{summary.totalOrders}</strong> đơn đã giao
            </div>
            {activePoint && (
              <div className="muted">
                Ngày <strong>{formatShortDate(activePoint.date)}</strong>:{' '}
                <strong>{formatMoney(activePoint.revenue)}</strong> ({activePoint.orderCount} đơn)
              </div>
            )}
          </div>

          <div className="revenue-svg-wrap">
            <svg
              className="revenue-svg"
              viewBox={`0 0 ${width} ${height}`}
              role="img"
              aria-label="Biểu đồ doanh thu theo thời gian"
            >
              <defs>
                <linearGradient id="revenueAreaGrad" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="0%" stopColor="var(--admin-accent, var(--orange))" stopOpacity="0.24" />
                  <stop offset="100%" stopColor="var(--admin-accent, var(--orange))" stopOpacity="0.02" />
                </linearGradient>
              </defs>

              {yTicks.map((ratio) => {
                const y = padTop + plotH - ratio * plotH;
                const tickVal = ratio * yMax;
                return (
                  <g key={ratio}>
                    <line
                      className="revenue-grid-line"
                      x1={padLeft}
                      y1={y}
                      x2={width - padRight}
                      y2={y}
                    />
                    <text className="revenue-axis-label" x={padLeft - 8} y={y + 4} textAnchor="end">
                      {formatCompactVnd(tickVal)}
                    </text>
                  </g>
                );
              })}

              {areaPath && <path d={areaPath} fill="url(#revenueAreaGrad)" />}
              {linePath && <path className="revenue-line" d={linePath} />}

              {points.map((p) => {
                const showLabel = p.idx === 0 || p.idx === points.length - 1 || p.idx % xLabelStep === 0;
                const isActive = activePoint?.idx === p.idx;
                return (
                  <g key={p.date}>
                    {showLabel && (
                      <text className="revenue-axis-label" x={p.x} y={height - 10} textAnchor="middle">
                        {formatShortDate(p.date)}
                      </text>
                    )}
                    <circle
                      className={`revenue-dot ${isActive ? 'active' : ''}`}
                      cx={p.x}
                      cy={p.y}
                      r={isActive ? 5 : 3.2}
                      onMouseEnter={() => setHoveredIdx(p.idx)}
                      onMouseLeave={() => setHoveredIdx(null)}
                    >
                      <title>{`${formatShortDate(p.date)}: ${formatMoney(p.revenue)} (${p.orderCount} đơn)`}</title>
                    </circle>
                  </g>
                );
              })}
            </svg>
          </div>
        </>
      )}
    </section>
  );
};
