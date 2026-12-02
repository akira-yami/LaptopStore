import { EmptyState, Icon, PageHeading, Pager } from '@/components/ui';
import React, { useEffect, useMemo, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { catalogApi } from '../../api/catalogApi';
import BrandMark from '../../components/BrandMark';
import ProductCard, { ProductCardSkeleton } from '../../components/ProductCard';
import { Brand, Category, ProductSearchCriteria, ProductSummaryResponse } from '../../types/catalog';

const PAGE_SIZE = 12;
const RAM_OPTIONS = ['8GB', '16GB', '24GB', '32GB', '36GB', '48GB', '64GB'];
const STORAGE_OPTIONS = ['256GB', '512GB', '1TB', '2TB'];
const PRICE_OPTIONS: { value: string; label: string; min?: number; max?: number }[] = [
  { value: '', label: 'Tất cả mức giá' },
  { value: 'u15', label: 'Dưới 15 triệu', max: 15_000_000 },
  { value: '15-25', label: '15 – 25 triệu', min: 15_000_000, max: 25_000_000 },
  { value: '25-35', label: '25 – 35 triệu', min: 25_000_000, max: 35_000_000 },
  { value: 'o35', label: 'Trên 35 triệu', min: 35_000_000 },
];
const SORT_OPTIONS = [
  { value: '', label: 'Mới nhất' },
  { value: 'asc', label: 'Giá: thấp đến cao' },
  { value: 'desc', label: 'Giá: cao đến thấp' },
];
const FILTER_KEYS = ['brandName', 'categoryName', 'ram', 'storage', 'price', 'keyword', 'inStockOnly', 'discountedOnly'] as const;

const parseCsv = (raw: string | null): string[] =>
  (raw ?? '')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);

const ProductListPage: React.FC = () => {
  const [searchParams, setSearchParams] = useSearchParams();
  const [products, setProducts] = useState<ProductSummaryResponse[]>([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(false);
  const [brands, setBrands] = useState<Brand[]>([]);
  const [categories, setCategories] = useState<Category[]>([]);
  const [filtersOpen, setFiltersOpen] = useState(false);

  const keyword = searchParams.get('keyword') ?? '';
  const selectedBrands = useMemo(() => parseCsv(searchParams.get('brandName')), [searchParams]);
  const selectedCategories = useMemo(() => parseCsv(searchParams.get('categoryName')), [searchParams]);
  const selectedRams = useMemo(() => parseCsv(searchParams.get('ram')), [searchParams]);
  const selectedStorages = useMemo(() => parseCsv(searchParams.get('storage')), [searchParams]);
  const price = searchParams.get('price') ?? '';
  const inStockOnly = searchParams.get('inStockOnly') === '1';
  const discountedOnly = searchParams.get('discountedOnly') === '1';
  const sort = searchParams.get('sortPriceDirection') ?? '';
  const page = Math.max(0, Number(searchParams.get('page') ?? 0) || 0);
  const isOffer = searchParams.get('offer') === '1';

  const [searchInput, setSearchInput] = useState(keyword);
  useEffect(() => setSearchInput(keyword), [keyword]);

  useEffect(() => {
    catalogApi.getBrands().then((list) => setBrands(list.filter((b) => b.active !== false))).catch(() => setBrands([]));
    catalogApi.getCategories().then((list) => setCategories(list.filter((c) => c.active !== false))).catch(() => setCategories([]));
  }, []);

  const criteria = useMemo<ProductSearchCriteria>(() => {
    const range = PRICE_OPTIONS.find((p) => p.value === price);
    return {
      keyword: keyword || undefined,
      brandName: selectedBrands.length > 0 ? selectedBrands.join(',') : undefined,
      categoryName: selectedCategories.length > 0 ? selectedCategories.join(',') : undefined,
      ram: selectedRams.length > 0 ? selectedRams.join(',') : undefined,
      storage: selectedStorages.length > 0 ? selectedStorages.join(',') : undefined,
      minPrice: range?.min,
      maxPrice: range?.max,
      inStockOnly: inStockOnly || undefined,
      discountedOnly: discountedOnly || undefined,
      sortPriceDirection: sort || undefined,
      page,
      size: PAGE_SIZE,
    };
  }, [keyword, selectedBrands, selectedCategories, selectedRams, selectedStorages, price, inStockOnly, discountedOnly, sort, page]);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(false);
    catalogApi.searchProducts(criteria)
      .then((res) => {
        if (cancelled) return;
        setProducts(res.content);
        setTotalElements(res.totalElements);
        setTotalPages(res.totalPages);
      })
      .catch(() => !cancelled && setError(true))
      .finally(() => !cancelled && setLoading(false));
    return () => { cancelled = true; };
  }, [criteria]);

  /** Cập nhật một tham số URL; đổi bộ lọc thì quay về trang đầu. */
  const updateParam = (key: string, value: string) => {
    const next = new URLSearchParams(searchParams);
    if (value) next.set(key, value); else next.delete(key);
    if (key !== 'page') next.delete('page');
    setSearchParams(next);
  };

  /** Bật/tắt một giá trị trong danh sách đa chọn (lưu dạng CSV trên URL). */
  const toggleMultiParam = (key: string, value: string) => {
    const current = parseCsv(searchParams.get(key));
    const exists = current.includes(value);
    const updated = exists ? current.filter((item) => item !== value) : [...current, value];
    updateParam(key, updated.join(','));
  };

  const clearFilters = () => {
    const next = new URLSearchParams(searchParams);
    FILTER_KEYS.forEach((k) => next.delete(k));
    next.delete('page');
    setSearchParams(next);
  };

  const changePage = (p: number) => {
    updateParam('page', p > 0 ? String(p) : '');
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  const activeFilters: { id: string; key: string; value?: string; label: string }[] = [
    ...(keyword ? [{ id: `kw-${keyword}`, key: 'keyword', label: `“${keyword}”` }] : []),
    ...selectedBrands.map((b) => ({ id: `brand-${b}`, key: 'brandName', value: b, label: b })),
    ...selectedCategories.map((c) => ({ id: `cat-${c}`, key: 'categoryName', value: c, label: c })),
    ...selectedRams.map((r) => ({ id: `ram-${r}`, key: 'ram', value: r, label: `RAM ${r}` })),
    ...selectedStorages.map((s) => ({ id: `ssd-${s}`, key: 'storage', value: s, label: `SSD ${s}` })),
    ...(price ? [{ id: `price-${price}`, key: 'price', label: PRICE_OPTIONS.find((p) => p.value === price)?.label ?? price }] : []),
    ...(discountedOnly ? [{ id: 'discounted', key: 'discountedOnly', label: 'Đang giảm giá' }] : []),
    ...(inStockOnly ? [{ id: 'instock', key: 'inStockOnly', label: 'Còn hàng' }] : []),
  ];

  const removeActiveFilter = (f: { key: string; value?: string }) => {
    if (f.value !== undefined) {
      toggleMultiParam(f.key, f.value);
    } else {
      updateParam(f.key, '');
    }
  };

  const headingTitle = selectedCategories.length === 1
    ? `Laptop ${selectedCategories[0].toLowerCase()}`
    : selectedCategories.length > 1
      ? `Laptop ${selectedCategories.join(' · ')}`
      : 'Tìm chiếc laptop dành cho bạn.';

  return (
    <div className="ls-container section">
      <div className="breadcrumb">
        <Link to="/">Trang chủ</Link><span>/</span>
        {selectedCategories.length === 1
          ? <><Link to="/products">Laptop</Link><span>/</span><span>{selectedCategories[0]}</span></>
          : <span>Tất cả laptop</span>}
      </div>
      <PageHeading
        eyebrow={isOffer ? 'Ưu đãi' : 'Khám phá công nghệ'}
        title={headingTitle}
        sub="Chọn nhiều tiêu chí cùng lúc để tìm chính xác cấu hình phù hợp."
      />

      {isOffer && (
        <div className="notice" style={{ marginBottom: 24 }}>
          <Icon name="tag" />
          <div>
            <strong>Giá tốt nhất được xếp trước</strong>
            <p>Có mã giảm giá? Nhập ở bước thanh toán để hệ thống kiểm tra điều kiện và trừ trực tiếp vào đơn.</p>
          </div>
        </div>
      )}

      <div className="catalog-layout">
        <aside className={`filters ${filtersOpen ? 'open' : ''}`} aria-label="Bộ lọc">
          <div className="filters-head">
            <div className="filters-title-wrap">
              <h3>Bộ lọc tìm kiếm</h3>
              {activeFilters.length > 0 && (
                <span className="filter-count-badge" aria-label={`${activeFilters.length} bộ lọc đang chọn`}>
                  {activeFilters.length}
                </span>
              )}
            </div>
            <button
              type="button"
              className="text-btn small filters-clear-btn"
              onClick={clearFilters}
              disabled={activeFilters.length === 0}
            >
              Xóa tất cả
            </button>
          </div>

          <div className="filter-group filter-toggles">
            <label className={`filter-toggle-card ${discountedOnly ? 'active' : ''}`}>
              <input
                type="checkbox"
                checked={discountedOnly}
                onChange={() => updateParam('discountedOnly', discountedOnly ? '' : '1')}
              />
              <span>Đang giảm giá</span>
            </label>
            <label className={`filter-toggle-card ${inStockOnly ? 'active' : ''}`}>
              <input
                type="checkbox"
                checked={inStockOnly}
                onChange={() => updateParam('inStockOnly', inStockOnly ? '' : '1')}
              />
              <span>Còn hàng</span>
            </label>
          </div>

          <div className="filter-group">
            <div className="filter-group-head">
              <h4>Thương hiệu</h4>
              {selectedBrands.length > 0 && <span className="filter-subcount">{selectedBrands.length}</span>}
            </div>
            {brands.length === 0 ? (
              <p className="small muted">Đang cập nhật</p>
            ) : (
              <div className="filter-check-grid">
                {brands.map((b) => {
                  const checked = selectedBrands.includes(b.name);
                  return (
                    <label key={b.id} className={`filter-check-card filter-brand-card ${checked ? 'active' : ''}`}>
                      <input
                        type="checkbox"
                        aria-label={b.name}
                        checked={checked}
                        onChange={() => toggleMultiParam('brandName', b.name)}
                      />
                      <BrandMark brand={b} />
                      <span>{b.name}</span>
                    </label>
                  );
                })}
              </div>
            )}
          </div>

          <div className="filter-group">
            <div className="filter-group-head">
              <h4>Nhu cầu sử dụng</h4>
              {selectedCategories.length > 0 && <span className="filter-subcount">{selectedCategories.length}</span>}
            </div>
            {categories.length === 0 ? (
              <p className="small muted">Đang cập nhật</p>
            ) : (
              <div className="filter-check-grid">
                {categories.map((c) => {
                  const checked = selectedCategories.includes(c.name);
                  return (
                    <label key={c.id} className={`filter-check-card ${checked ? 'active' : ''}`}>
                      <input
                        type="checkbox"
                        checked={checked}
                        onChange={() => toggleMultiParam('categoryName', c.name)}
                      />
                      <span>{c.name}</span>
                    </label>
                  );
                })}
              </div>
            )}
          </div>

          <div className="filter-group">
            <div className="filter-group-head">
              <h4>RAM</h4>
              {selectedRams.length > 0 && <span className="filter-subcount">{selectedRams.length}</span>}
            </div>
            <div className="filter-pill-grid">
              {RAM_OPTIONS.map((v) => {
                const active = selectedRams.includes(v);
                return (
                  <button
                    key={v}
                    type="button"
                    aria-pressed={active}
                    className={`filter-pill ${active ? 'active' : ''}`}
                    onClick={() => toggleMultiParam('ram', v)}
                  >
                    {v}
                  </button>
                );
              })}
            </div>
          </div>

          <div className="filter-group">
            <div className="filter-group-head">
              <h4>Ổ cứng SSD</h4>
              {selectedStorages.length > 0 && <span className="filter-subcount">{selectedStorages.length}</span>}
            </div>
            <div className="filter-pill-grid">
              {STORAGE_OPTIONS.map((v) => {
                const active = selectedStorages.includes(v);
                return (
                  <button
                    key={v}
                    type="button"
                    aria-pressed={active}
                    className={`filter-pill ${active ? 'active' : ''}`}
                    onClick={() => toggleMultiParam('storage', v)}
                  >
                    {v}
                  </button>
                );
              })}
            </div>
          </div>

          <div className="filter-group">
            <h4>Khoảng giá</h4>
            <div className="filter-price-list" role="group" aria-label="Khoảng giá">
              {PRICE_OPTIONS.map((p) => {
                const active = price === p.value;
                return (
                  <button
                    key={p.value || 'all'}
                    type="button"
                    aria-pressed={active}
                    className={`filter-pill filter-pill-block ${active ? 'active' : ''}`}
                    onClick={() => updateParam('price', active && p.value ? '' : p.value)}
                  >
                    {p.label}
                  </button>
                );
              })}
            </div>
          </div>
        </aside>

        <div>
          <div className="toolbar">
            <span className="results-count"><strong style={{ color: 'var(--ink)' }}>{loading ? '…' : totalElements}</strong> laptop phù hợp</span>
            <button type="button" className="btn sm mobile-only" onClick={() => setFiltersOpen((v) => !v)} aria-expanded={filtersOpen}>
              <Icon name="filter" /> Bộ lọc{activeFilters.length > 0 ? ` (${activeFilters.length})` : ''}
            </button>
            <select className="select" value={sort} onChange={(e) => updateParam('sortPriceDirection', e.target.value)} aria-label="Sắp xếp sản phẩm">
              {SORT_OPTIONS.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
            </select>
            <form
              className="search"
              role="search"
              onSubmit={(e) => { e.preventDefault(); updateParam('keyword', searchInput.trim()); }}
            >
              <Icon name="search" />
              <input value={searchInput} onChange={(e) => setSearchInput(e.target.value)} placeholder="Tìm tên laptop hoặc SKU..." aria-label="Tìm trong danh sách laptop" />
              <button type="submit" className="text-btn" aria-label="Tìm kiếm"><Icon name="arrow-right" /></button>
            </form>
          </div>

          {activeFilters.length > 0 && (
            <div className="chips" style={{ marginTop: 0 }}>
              {activeFilters.map((f) => (
                <button
                  key={f.id}
                  type="button"
                  className="chip active"
                  onClick={() => removeActiveFilter(f)}
                  aria-label={`Bỏ lọc ${f.label}`}
                >
                  {f.label} ×
                </button>
              ))}
              <button type="button" className="text-btn small" onClick={clearFilters}>Xóa bộ lọc</button>
            </div>
          )}

          {loading ? (
            <div className="products-grid catalog-products">
              {Array.from({ length: 6 }, (_, i) => <ProductCardSkeleton key={i} />)}
            </div>
          ) : error ? (
            <EmptyState icon="alert" title="Không tải được danh sách" copy="Máy chủ chưa phản hồi. Kiểm tra backend rồi thử lại." />
          ) : products.length === 0 ? (
            <EmptyState icon="search" title="Chưa tìm thấy chiếc máy phù hợp" copy="Thử đổi từ khóa hoặc bớt một vài bộ lọc. Chiếc laptop của bạn đang chờ được khám phá.">
              <button type="button" className="btn primary" onClick={clearFilters}>Xem tất cả laptop</button>
            </EmptyState>
          ) : (
            <>
              <div className="products-grid catalog-products">
                {products.map((p) => <ProductCard key={p.id} product={p} />)}
              </div>
              <Pager page={page} totalPages={totalPages} onChange={changePage} />
            </>
          )}
        </div>
      </div>
    </div>
  );
};

export default ProductListPage;
