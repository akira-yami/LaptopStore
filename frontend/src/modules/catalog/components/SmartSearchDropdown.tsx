import { formatMoney, Icon } from '@/components/ui';
import { resolveImageUrl } from '@/utils/image';
import React from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { discoveryApi } from '../api/discoveryApi';
import {
  discoveryPath,
  nextSuggestionIndex,
  SuggestionRequests,
  suggestionsHeading,
  type SuggestionState,
} from './smartSearch';
import './SmartSearchDropdown.css';

interface SmartSearchDropdownProps {
  keyword: string;
  onKeywordChange: (value: string) => void;
  className?: string;
}

export const SmartSearchDropdown: React.FC<SmartSearchDropdownProps> = ({
  keyword,
  onKeywordChange,
  className = '',
}) => {
  const navigate = useNavigate();
  const location = useLocation();
  const id = React.useId();
  const rootRef = React.useRef<HTMLDivElement>(null);
  const [open, setOpen] = React.useState(false);
  const [active, setActive] = React.useState(-1);
  const [retry, setRetry] = React.useState(0);
  const [state, setState] = React.useState<SuggestionState>({ query: '', status: 'loading', data: null });
  const requests = React.useMemo(
    () => new SuggestionRequests((q, signal) => discoveryApi.suggest(q, signal)),
    [],
  );

  const close = React.useCallback(() => {
    setOpen(false);
    setActive(-1);
  }, []);

  React.useEffect(() => {
    close();
  }, [location.pathname, location.search, close]);

  React.useEffect(() => {
    const onPointerDown = (event: PointerEvent) => {
      if (!rootRef.current?.contains(event.target as Node)) close();
    };
    document.addEventListener('pointerdown', onPointerDown);
    return () => document.removeEventListener('pointerdown', onPointerDown);
  }, [close]);

  React.useEffect(() => {
    setActive(-1);
    if (!open) return;
    requests.search(keyword, (next) => {
      setState(next);
      setActive(-1);
    });
    return () => requests.cancel();
  }, [keyword, open, retry, requests]);

  const data = state.query === keyword.trim() && state.status === 'ready' ? state.data : null;
  const products = data?.products.slice(0, 5) ?? [];
  const queries = data?.suggestedQueries.slice(0, 4) ?? [];
  const count = products.length + queries.length + 1;

  const submitSearch = (q = keyword) => {
    const clean = q.trim();
    onKeywordChange(clean);
    close();
    navigate(clean ? `/products?keyword=${encodeURIComponent(clean)}` : '/products');
  };

  const selectOption = (index: number) => {
    if (index < products.length) {
      const product = products[index];
      close();
      navigate(`/products/${product.productId}${product.variantId ? `?variantId=${product.variantId}` : ''}`);
    } else if (index < products.length + queries.length) {
      const q = queries[index - products.length];
      const smartPath = !keyword.trim() ? discoveryPath(q) : null;
      if (smartPath) {
        close();
        navigate(smartPath);
      } else {
        submitSearch(q);
      }
    } else {
      close();
      navigate('/smartfit');
    }
  };

  return (
    <div
      ref={rootRef}
      className={`smart-search ${className}`}
      role="search"
      onBlur={(e) => {
        if (!e.currentTarget.contains(e.relatedTarget as Node | null)) close();
      }}
    >
      <div className="smart-search__bar">
        <Icon name="search" />
        <input
          type="search"
          role="combobox"
          aria-label="Tìm kiếm laptop thông minh"
          placeholder="Tìm chiếc laptop của bạn..."
          value={keyword}
          maxLength={120}
          autoComplete="off"
          aria-autocomplete="list"
          aria-expanded={open}
          aria-controls={`${id}-list`}
          aria-activedescendant={open && active >= 0 ? `${id}-option-${active}` : undefined}
          onFocus={() => setOpen(true)}
          onChange={(e) => {
            onKeywordChange(e.target.value);
            setOpen(true);
            setActive(-1);
          }}
          onKeyDown={(e) => {
            if (e.nativeEvent.isComposing) return;
            if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
              e.preventDefault();
              setOpen(true);
              setActive(nextSuggestionIndex(active, count, e.key === 'ArrowDown' ? 1 : -1));
            } else if (e.key === 'Escape') {
              e.preventDefault();
              close();
            } else if (e.key === 'Enter') {
              e.preventDefault();
              if (open && active >= 0 && active < count) selectOption(active);
              else submitSearch();
            }
          }}
        />
        <button type="button" className="smart-search__submit" onClick={() => submitSearch()} aria-label="Tìm kiếm">
          <Icon name="search" />
        </button>
      </div>

      {open && (
        <div className="smart-search__dropdown">
          <div className="smart-search__heading">{data ? suggestionsHeading(data.mode) : 'Tìm laptop của bạn'}</div>
          <div role="status" aria-live="polite" className="smart-search__status">
            {state.status === 'loading' && <span>Đang tìm gợi ý...</span>}
            {state.status === 'error' && (
              <span>
                Chưa tải được gợi ý.{' '}
                <button type="button" onClick={() => setRetry((v) => v + 1)}>
                  Thử lại
                </button>
              </span>
            )}
            {data && products.length === 0 && (
              <span>Chưa tìm thấy laptop phù hợp. Hãy thử từ khóa khác hoặc SmartFit.</span>
            )}
          </div>

          <div id={`${id}-list`} role="listbox" aria-label="Gợi ý laptop" aria-busy={state.status === 'loading'}>
            {products.map((product, index) => (
              <div
                key={`${product.productId}-${product.variantId ?? 'default'}`}
                id={`${id}-option-${index}`}
                role="option"
                aria-selected={active === index}
                className="smart-search__product"
                onMouseEnter={() => setActive(index)}
                onMouseDown={(e) => e.preventDefault()}
                onClick={() => selectOption(index)}
              >
                <div className="smart-search__image">
                  {product.imageUrl ? (
                    <img src={resolveImageUrl(product.imageUrl)} alt="" loading="lazy" />
                  ) : (
                    <Icon name="laptop" />
                  )}
                </div>
                <div className="smart-search__product-copy">
                  <span>{product.name}</span>
                  <div>
                    <strong>{product.price != null ? formatMoney(product.price) : 'Liên hệ'}</strong>
                    {!product.available && <small>Tạm hết hàng</small>}
                  </div>
                </div>
              </div>
            ))}

            {queries.length > 0 && (
              <div className="smart-search__queries" role="group" aria-label={keyword.trim() ? 'Từ khóa liên quan' : 'Khám phá nhanh'}>
                <p>{keyword.trim() ? 'Từ khóa liên quan' : 'Khám phá nhanh'}</p>
                {queries.map((q, index) => {
                  const optionIndex = products.length + index;
                  return (
                    <div
                      key={q}
                      id={`${id}-option-${optionIndex}`}
                      role="option"
                      aria-selected={active === optionIndex}
                      onMouseEnter={() => setActive(optionIndex)}
                      onMouseDown={(e) => e.preventDefault()}
                      onClick={() => selectOption(optionIndex)}
                    >
                      {q}
                    </div>
                  );
                })}
              </div>
            )}

            <div
              id={`${id}-option-${count - 1}`}
              role="option"
              aria-selected={active === count - 1}
              className="smart-search__advisor"
              onMouseEnter={() => setActive(count - 1)}
              onMouseDown={(e) => e.preventDefault()}
              onClick={() => selectOption(count - 1)}
            >
              <Icon name="sparkles" />
              <span>
                <strong>SmartFit Advisor &amp; So sánh</strong>
                <small>Chọn laptop theo nhu cầu, ngân sách và so sánh trực tiếp</small>
              </span>
            </div>
          </div>
          <p className="smart-search__hint">↑ ↓ để chọn · Enter để mở · Esc để đóng</p>
        </div>
      )}
    </div>
  );
};
