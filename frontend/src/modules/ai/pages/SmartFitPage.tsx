import { formatMoney, Icon } from '@/components/ui';
import { resolveImageUrl } from '@/utils/image';
import { isCancel } from 'axios';
import React, { useEffect, useRef, useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import {
  smartFitApi,
  type SmartFitRecommendation,
  type SmartFitRequest,
  type SmartFitResponse,
} from '../api/smartFitApi';
import { openAssistant, publishRecommendationContext } from '../components/chatbotContext';
import { SmartCompare } from '../components/SmartCompare';
import {
  buildSmartFitRequest,
  priorityLabels,
  purposeLabels,
  readSmartFitParams,
  recommendationPath,
  selectedRecommendations,
  smartFitRamOptions,
  smartFitSsdOptions,
  specValue,
  toggleComparedVariant,
  type SmartFitFormValues,
} from '../utils/smartFit';
import './SmartFitPage.css';

export const SmartFitPage: React.FC = () => {
  const [searchParams] = useSearchParams();
  const query = searchParams.toString();
  const [values, setValues] = useState<SmartFitFormValues>(() => readSmartFitParams(searchParams));
  const [result, setResult] = useState<SmartFitResponse | null>(null);
  const [submitted, setSubmitted] = useState<SmartFitRequest | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState('');
  const [comparedIds, setComparedIds] = useState<number[]>([]);
  const requestRef = useRef<AbortController | null>(null);
  const generationRef = useRef(0);
  const resultHeadingRef = useRef<HTMLHeadingElement>(null);

  const cancelPending = () => {
    requestRef.current?.abort();
    generationRef.current += 1;
    setLoading(false);
  };

  useEffect(() => {
    requestRef.current?.abort();
    generationRef.current += 1;
    setValues(readSmartFitParams(new URLSearchParams(query)));
    setResult(null);
    setSubmitted(null);
    setComparedIds([]);
    setError(null);
    setLoading(false);
    setNotice('');
  }, [query]);

  useEffect(() => () => {
    requestRef.current?.abort();
    generationRef.current += 1;
  }, []);

  useEffect(() => {
    const items = comparedIds.length
      ? selectedRecommendations(result?.recommendations ?? [], comparedIds)
      : result?.recommendations ?? [];
    publishRecommendationContext(
      items.map((item) => item.variantId),
      items.map((item) => item.productId),
    );
  }, [result, comparedIds]);

  const update = <K extends keyof SmartFitFormValues>(key: K, value: SmartFitFormValues[K]) => {
    cancelPending();
    setValues((current) => ({ ...current, [key]: value }));
    setResult(null);
    setSubmitted(null);
    setComparedIds([]);
    setError(null);
    setNotice('');
  };

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const payload = buildSmartFitRequest(values);
    if (!payload) {
      setError('Kiểm tra ngân sách (từ 1 đến 1 tỷ đồng) và các nhu cầu đã chọn.');
      return;
    }
    cancelPending();
    const controller = new AbortController();
    requestRef.current = controller;
    const currentGen = generationRef.current;
    setLoading(true);
    setError(null);
    setNotice('');
    setResult(null);
    setComparedIds([]);
    setSubmitted(payload);

    try {
      const response = await smartFitApi.recommend(payload, controller.signal);
      if (controller.signal.aborted || generationRef.current !== currentGen) return;
      setResult(response);
      setLoading(false);
      requestAnimationFrame(() => {
        if (generationRef.current === currentGen) resultHeadingRef.current?.focus();
      });
    } catch (failure) {
      if (controller.signal.aborted || generationRef.current !== currentGen || isCancel(failure)) return;
      setError('Chưa thể tải tư vấn lúc này. Vui lòng thử lại sau ít phút.');
      setLoading(false);
    }
  };

  const compared = selectedRecommendations(result?.recommendations ?? [], comparedIds);

  const discussRecommendations = () => {
    const items = compared.length ? compared : result?.recommendations ?? [];
    publishRecommendationContext(
      items.map((item) => item.variantId),
      items.map((item) => item.productId),
    );
    openAssistant();
  };

  return (
    <div className="ls-container smartfit-page">
      <nav aria-label="Đường dẫn" className="smartfit-breadcrumb">
        <Link to="/">Trang chủ</Link>
        <span aria-hidden="true">/</span>
        <span>SmartFit &amp; So sánh</span>
      </nav>

      <section className="smartfit-hero" aria-labelledby="smartfit-title">
        <div>
          <p className="smartfit-eyebrow">
            <Icon name="sparkles" /> SMARTFIT ADVISOR &amp; COMPARE
          </p>
          <h1 id="smartfit-title">
            Laptop phù hợp,<br />
            <span>từ nhu cầu của bạn.</span>
          </h1>
          <p>
            Chọn ngân sách và mục đích sử dụng. SmartFit đối chiếu cấu hình đang bán và còn hàng để chấm điểm,
            so sánh trực tiếp 2–3 cấu hình và tiếp tục tư vấn với Ladux.
          </p>
        </div>
        <div className="smartfit-hero-note">
          <strong>Bạn chọn nhu cầu.<br />Dữ liệu dẫn đường.</strong>
          <span>Giá &amp; tồn kho xác thực từ catalog<br />So sánh cạnh nhau &amp; hỏi AI ngay</span>
        </div>
      </section>

      <div className="smartfit-layout">
        <form onSubmit={handleSubmit} className="smartfit-form smartfit-panel" aria-labelledby="smartfit-form-heading">
          <div>
            <p className="smartfit-eyebrow">01 / NHU CẦU CỦA BẠN</p>
            <h2 id="smartfit-form-heading">Bạn cần laptop như thế nào?</h2>
          </div>

          <div className="smartfit-field">
            <label htmlFor="smartfit-budget">Ngân sách tối đa (VNĐ)</label>
            <input
              id="smartfit-budget"
              type="number"
              inputMode="numeric"
              min={1}
              max={1_000_000_000}
              step={1}
              required
              value={values.budgetMax}
              onChange={(e) => update('budgetMax', e.target.value)}
            />
            <span>
              {values.budgetMax && Number(values.budgetMax) > 0
                ? formatMoney(Number(values.budgetMax))
                : 'Nhập ngân sách của bạn'}{' '}
              · Lọc theo giới hạn này
            </span>
          </div>

          <div className="smartfit-field">
            <label htmlFor="smartfit-purpose">Mục đích chính</label>
            <select
              id="smartfit-purpose"
              value={values.purpose}
              onChange={(e) => update('purpose', e.target.value as SmartFitFormValues['purpose'])}
            >
              {Object.entries(purposeLabels).map(([val, label]) => (
                <option key={val} value={val}>
                  {label}
                </option>
              ))}
            </select>
          </div>

          <div className="smartfit-field">
            <label htmlFor="smartfit-priority">Điều bạn ưu tiên</label>
            <select
              id="smartfit-priority"
              value={values.priority}
              onChange={(e) => update('priority', e.target.value as SmartFitFormValues['priority'])}
            >
              {Object.entries(priorityLabels).map(([val, label]) => (
                <option key={val} value={val}>
                  {label}
                </option>
              ))}
            </select>
          </div>

          <fieldset>
            <legend>
              Cấu hình tối thiểu <span>(tùy chọn)</span>
            </legend>
            <div className="smartfit-field-pair">
              <div className="smartfit-field">
                <label htmlFor="smartfit-ram">RAM</label>
                <select
                  id="smartfit-ram"
                  value={values.minRamGb}
                  onChange={(e) => update('minRamGb', e.target.value)}
                >
                  <option value="">Không yêu cầu</option>
                  {smartFitRamOptions.map((size) => (
                    <option key={size} value={size}>
                      {size} GB
                    </option>
                  ))}
                </select>
              </div>
              <div className="smartfit-field">
                <label htmlFor="smartfit-ssd">SSD</label>
                <select
                  id="smartfit-ssd"
                  value={values.minSsdGb}
                  onChange={(e) => update('minSsdGb', e.target.value)}
                >
                  <option value="">Không yêu cầu</option>
                  {smartFitSsdOptions.map((size) => (
                    <option key={size} value={size}>
                      {size} GB
                    </option>
                  ))}
                </select>
              </div>
            </div>
          </fieldset>

          <div className="smartfit-field">
            <label htmlFor="smartfit-limit">Số gợi ý tối đa</label>
            <select
              id="smartfit-limit"
              value={values.limit}
              onChange={(e) => update('limit', e.target.value as SmartFitFormValues['limit'])}
            >
              <option value="3">3 lựa chọn</option>
              <option value="4">4 lựa chọn</option>
              <option value="5">5 lựa chọn</option>
            </select>
          </div>

          <button className="btn primary full" type="submit" disabled={loading}>
            <Icon name="sparkles" />
            {loading ? 'Đang đối chiếu cấu hình...' : 'Tìm laptop phù hợp'}
          </button>

          {loading && (
            <button
              type="button"
              className="btn sm"
              onClick={() => {
                cancelPending();
                setNotice('Đã dừng tư vấn. Bạn có thể đổi nhu cầu và tìm lại.');
              }}
            >
              Dừng tư vấn
            </button>
          )}
          {error && (
            <p role="alert" className="smartfit-error">
              {error}
            </p>
          )}
          {notice && (
            <p role="status" className="smartfit-muted">
              {notice}
            </p>
          )}
        </form>

        <section className="smartfit-results" aria-labelledby="smartfit-results-heading" aria-busy={loading}>
          <div className="smartfit-section-heading">
            <div>
              <p className="smartfit-eyebrow">02 / LỰA CHỌN PHÙ HỢP</p>
              <h2 id="smartfit-results-heading" ref={resultHeadingRef} tabIndex={-1}>
                {result ? `${result.recommendations.length} cấu hình cho bạn` : 'Cùng tìm lựa chọn tiếp theo'}
              </h2>
            </div>
            {result && submitted && <span>{purposeLabels[submitted.purpose]} · {priorityLabels[submitted.priority]}</span>}
          </div>

          {!result && (
            <div className="smartfit-empty smartfit-panel">
              <Icon name="sparkles" />
              <h3>{loading ? 'Đang kiểm tra giá và cấu hình' : 'Một vài lựa chọn, đúng điều bạn cần'}</h3>
              <p>
                {loading
                  ? 'SmartFit đang lọc và xếp hạng theo nhu cầu đã chọn.'
                  : 'Hoàn thành nhu cầu bên trái để xem điểm phù hợp, lý do, điểm đánh đổi và so sánh cạnh nhau.'}
              </p>
            </div>
          )}

          {result && !result.recommendations.length && (
            <div className="smartfit-empty smartfit-panel">
              <h3>Chưa có cấu hình đáp ứng đủ nhu cầu</h3>
              <p>Thử tăng ngân sách hoặc giảm RAM/SSD tối thiểu. SmartFit giữ nguyên các yêu cầu bắt buộc của bạn.</p>
              <Link to="/products" className="btn soft sm">
                Khám phá tất cả laptop
              </Link>
            </div>
          )}

          {result?.recommendations.map((item: SmartFitRecommendation, index: number) => {
            const checked = comparedIds.includes(item.variantId);
            return (
              <article className="smartfit-recommendation smartfit-panel" key={item.variantId}>
                <div className="smartfit-product-top">
                  <Link to={recommendationPath(item)} className="smartfit-product-image" aria-hidden="true" tabIndex={-1}>
                    {item.imageUrl ? (
                      <img src={resolveImageUrl(item.imageUrl)} alt={item.name} loading="lazy" />
                    ) : (
                      <Icon name="laptop" />
                    )}
                  </Link>
                  <div className="smartfit-product-copy">
                    <span className="smartfit-rank">
                      LỰA CHỌN {index + 1} <span>SKU ID {item.variantId}</span>
                    </span>
                    <h3>
                      <Link to={recommendationPath(item)}>{item.name}</Link>
                    </h3>
                    <p className="smartfit-config smartfit-processors">
                      <span>CPU {specValue(item.specs.cpu)}</span>
                      <span>GPU {specValue(item.specs.gpu)}</span>
                    </p>
                    <p className="smartfit-config">
                      RAM {specValue(item.specs.ramGb, ' GB')} · SSD {specValue(item.specs.ssdGb, ' GB')}
                    </p>
                    <strong className="smartfit-price">{formatMoney(item.price)}</strong>
                  </div>
                  <div className="smartfit-score">
                    <strong>{item.score}</strong>
                    <span>/100 phù hợp</span>
                  </div>
                </div>

                <div className="smartfit-analysis">
                  <div>
                    <h4>Vì sao phù hợp</h4>
                    <ul>
                      {item.reasons.map((reason, idx) => (
                        <li key={idx}>{reason}</li>
                      ))}
                    </ul>
                  </div>
                  <div>
                    <h4>Điểm đánh đổi</h4>
                    {item.tradeoffs.length ? (
                      <ul>
                        {item.tradeoffs.map((tradeoff, idx) => (
                          <li key={idx}>{tradeoff}</li>
                        ))}
                      </ul>
                    ) : (
                      <p className="smartfit-muted">Chưa có điểm đánh đổi được xác định từ dữ liệu hiện có.</p>
                    )}
                  </div>
                </div>

                <div className="smartfit-card-actions">
                  <label>
                    <input
                      type="checkbox"
                      checked={checked}
                      disabled={!checked && comparedIds.length >= 3}
                      onChange={() => setComparedIds((ids) => toggleComparedVariant(ids, item.variantId))}
                    />
                    <span>
                      So sánh cấu hình <span className="smartfit-sr-only">{item.name}, SKU {item.variantId}</span>
                    </span>
                  </label>
                  <Link to={recommendationPath(item)}>Xem đúng cấu hình →</Link>
                </div>
              </article>
            );
          })}

          {!!result?.recommendations.length && submitted && (
            <div className="smartfit-muted">
              <strong>Điểm phù hợp được tính thế nào?</strong> {submitted.purpose === 'OFFICE' ? 'CPU' : 'CPU / GPU'}{' '}
              {result.weights.purpose}% · Ngân sách {result.weights.budget}% · RAM / SSD {result.weights.memory}% ·{' '}
              Pin / di động {result.weights.mobility}%.{' '}
              {result.disclaimer}
            </div>
          )}
        </section>
      </div>

      {!!result?.recommendations.length && (
        <div className="smartfit-comparison-summary">
          <span role="status">
            Đã chọn {comparedIds.length}/3 cấu hình.{' '}
            {comparedIds.length < 2 ? 'Chọn ít nhất 2 để mở bảng so sánh.' : 'Bảng so sánh hiển thị bên dưới.'}
          </span>
          <div className="summary-actions">
            <button type="button" className="btn primary sm" onClick={discussRecommendations}>
              <Icon name="sparkles" /> Hỏi trợ lý Ladux về {compared.length || result.recommendations.length} cấu hình
            </button>
            {!!comparedIds.length && (
              <button type="button" className="btn sm" onClick={() => setComparedIds([])}>
                Bỏ chọn tất cả
              </button>
            )}
          </div>
        </div>
      )}

      {submitted && (
        <SmartCompare
          items={compared}
          purpose={purposeLabels[submitted.purpose]}
          priority={priorityLabels[submitted.priority]}
        />
      )}
    </div>
  );
};
