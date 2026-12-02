import { EmptyState, formatMoney, Icon, ProductImage, Spinner } from '@/components/ui';
import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { catalogApi } from '../api/catalogApi';
import type { ProductResponse, ProductSummaryResponse, VariantSnapshot } from '../types/catalog';
import { getDiscountPercent, getEffectivePrice, isSellableVariant } from '../utils/variants';
import './ProductCompare.css';

const LIMIT = 3;
type CompareItem = Pick<ProductSummaryResponse, 'id' | 'name' | 'thumbnailImage'>;

function primaryImage(product: ProductResponse) {
    return product.images?.find((image) => image.isPrimary)?.imageUrl ?? product.images?.[0]?.imageUrl ?? null;
}

function ComparePicker({ origin, variant, selected, onAdd }: {
    origin: ProductResponse;
    variant: VariantSnapshot | null;
    selected: CompareItem[];
    onAdd: (item: CompareItem) => void;
}) {
    const [input, setInput] = useState('');
    const [keyword, setKeyword] = useState('');
    const [results, setResults] = useState<ProductSummaryResponse[]>([]);
    const [sameCategory, setSameCategory] = useState(false);
    const [status, setStatus] = useState<'loading' | 'ready' | 'error'>('loading');
    const [retry, setRetry] = useState(0);
    const comparisonPrice = variant ? getEffectivePrice(variant) : null;

    useEffect(() => {
        let cancelled = false;
        setStatus('loading');

        async function load() {
            const criteria = { keyword: keyword || undefined, page: 0, size: 24 };
            const categoryName = !keyword ? origin.categoryName || undefined : undefined;
            const available = (list: ProductSummaryResponse[]) => list.filter((item) =>
                item.id !== origin.id && item.active !== false && (!item.status || item.status === 'ACTIVE'));
            const response = await catalogApi.searchProducts({ ...criteria, categoryName });
            let items = available(response.content);
            const similar = Boolean(categoryName && items.length);
            if (categoryName && !similar) items = available((await catalogApi.searchProducts(criteria)).content);
            if (cancelled) return;

            if (!keyword && comparisonPrice != null) {
                const distance = (item: ProductSummaryResponse) => {
                    const price = item.availableConfiguration?.price ?? item.startingPrice;
                    return price == null ? Number.MAX_VALUE : Math.abs(price - comparisonPrice);
                };
                items.sort((left, right) => distance(left) - distance(right));
            }
            setResults(keyword ? items : items.slice(0, 8));
            setSameCategory(similar);
            setStatus('ready');
        }

        void load().catch(() => { if (!cancelled) setStatus('error'); });
        return () => { cancelled = true; };
    }, [origin.id, origin.categoryName, keyword, comparisonPrice, retry]);

    return (
        <>
            <form className="compare-search-bar" role="search" onSubmit={(event) => {
                event.preventDefault();
                const next = input.trim();
                if (next === keyword && status === 'error') setRetry((count) => count + 1);
                setKeyword(next);
            }}>
                <div className="compare-search-field">
                    <input type="search" value={input} onChange={(event) => setInput(event.target.value)}
                        placeholder="Nhập tên laptop muốn so sánh" aria-label="Tìm laptop để so sánh" />
                    {keyword && <button className="icon-btn" type="button" aria-label="Xóa tìm kiếm" onClick={() => { setInput(''); setKeyword(''); }}><Icon name="close" /></button>}
                    <button type="submit" className="compare-search-submit" aria-label="Tìm sản phẩm"><Icon name="search" /></button>
                </div>
            </form>
            <div className="compare-scroll">
                {status === 'loading' ? <Spinner label="Đang tìm sản phẩm" /> : status === 'error' ? (
                    <div className="compare-feedback">
                        <p>Chưa tải được danh sách laptop.</p>
                        <button type="button" className="btn" onClick={() => setRetry((count) => count + 1)}>Thử lại</button>
                    </div>
                ) : (
                    <>
                        <h3 className="compare-list-title">{keyword ? 'Kết quả tìm kiếm' : sameCategory ? 'Gợi ý cùng nhu cầu' : 'Laptop gợi ý'}</h3>
                        {results.length === 0 ? <EmptyState icon="search" title="Không tìm thấy laptop" copy="Thử nhập tên hãng hoặc tên mẫu máy khác." /> : (
                            <ul className="compare-results">
                                {results.map((item) => {
                                    const added = selected.some(({ id }) => id === item.id);
                                    const price = item.availableConfiguration?.price ?? item.startingPrice;
                                    const original = item.availableConfiguration ? item.availableConfiguration.originalPrice : item.originalPrice;
                                    const discount = getDiscountPercent(original, price);
                                    return (
                                        <li className="compare-result" key={item.id}>
                                            <ProductImage src={item.thumbnailImage} alt="" hint={item.name} />
                                            <div className="compare-result-copy">
                                                <h4>{item.name}</h4>
                                                <div className="compare-result-price">
                                                    <strong>{price == null ? 'Đang cập nhật giá' : formatMoney(price)}</strong>
                                                    {discount && <><del>{formatMoney(original)}</del><span>-{discount}%</span></>}
                                                </div>
                                                <button type="button" className="text-btn compare-add" disabled={added || selected.length >= LIMIT}
                                                    aria-label={added ? `Đã chọn ${item.name}` : `Thêm ${item.name} vào so sánh`} onClick={() => onAdd(item)}>
                                                    <Icon name={added ? 'check' : 'plus'} /> {added ? 'Đã chọn' : 'Thêm vào so sánh'}
                                                </button>
                                            </div>
                                        </li>
                                    );
                                })}
                            </ul>
                        )}
                    </>
                )}
            </div>
        </>
    );
}

const SPEC_ROWS: [string, keyof NonNullable<ProductResponse['specification']>][] = [
    ['CPU', 'cpu'], ['GPU', 'gpu'], ['Màn hình', 'screenSize'], ['Độ phân giải', 'screenResolution'],
    ['Tần số quét', 'refreshRate'], ['Pin', 'battery'], ['Trọng lượng', 'weight'], ['Hệ điều hành', 'os'],
];

function CompareTable({ selected, origin, variant, onProductOpen }: {
    selected: CompareItem[];
    origin: ProductResponse;
    variant: VariantSnapshot | null;
    onProductOpen: () => void;
}) {
    const [products, setProducts] = useState<ProductResponse[] | null>(null);
    const [chosen, setChosen] = useState<Record<number, number>>({});
    const [error, setError] = useState(false);
    const [retry, setRetry] = useState(0);

    useEffect(() => {
        let cancelled = false;
        setError(false);
        Promise.all(selected.map(({ id }) => id === origin.id ? origin : catalogApi.getProductById(id)))
            .then((details) => { if (!cancelled) setProducts(details); })
            .catch(() => { if (!cancelled) setError(true); });
        return () => { cancelled = true; };
    }, [selected, origin, retry]);

    if (error) return <div className="compare-feedback"><p>Chưa tải được thông số so sánh.</p><button className="btn" type="button" onClick={() => setRetry((count) => count + 1)}>Thử lại</button></div>;
    if (!products) return <div className="compare-feedback"><Spinner label="Đang tải thông số so sánh" /></div>;

    const columns = products.map((product) => {
        const variants = (product.variants ?? []).filter((option) => option.active !== false);
        const desired = chosen[product.id] ?? (product.id === origin.id ? variant?.id : undefined);
        const current = variants.find(({ id }) => id === desired) ?? [...variants].sort((left, right) =>
            Number(isSellableVariant(right)) - Number(isSellableVariant(left))
            || getEffectivePrice(left) - getEffectivePrice(right)
            || left.id - right.id)[0];
        return { product, variants, current };
    });
    const rows: [string, (column: typeof columns[number]) => string | undefined][] = [
        ['Thương hiệu', ({ product }) => product.brandName],
        ['RAM', ({ current }) => current?.ram],
        ['Ổ cứng', ({ current }) => current?.storage],
        ...SPEC_ROWS.map(([label, key]): [string, (column: typeof columns[number]) => string | undefined] => [label, ({ product }) => product.specification?.[key]]),
    ];

    return (
        <div className="compare-table-scroll" role="region" aria-label="Cuộn ngang để xem các laptop" tabIndex={0}>
            <table className="compare-table">
                <caption className="sr-only">So sánh giá và cấu hình laptop đã chọn</caption>
                <thead>
                    <tr>
                        <th scope="col">Thông tin</th>
                        {columns.map(({ product, current, variants }) => (
                            <th scope="col" key={product.id}>
                                <ProductImage src={primaryImage(product)} alt="" hint={product.name} />
                                <Link to={`/products/${product.id}${current ? `?variantId=${current.id}` : ''}`} onClick={onProductOpen}>{product.name}</Link>
                                <strong className="compare-table-price">{current ? formatMoney(getEffectivePrice(current)) : 'Đang cập nhật giá'}</strong>
                                {variants.length > 1 && <select aria-label={`Chọn cấu hình ${product.name}`} value={current?.id}
                                    onChange={(event) => setChosen((previous) => ({ ...previous, [product.id]: Number(event.target.value) }))}>
                                    {variants.map((option) => <option key={option.id} value={option.id}>{[option.ram, option.storage, option.color].filter(Boolean).join(' / ')}</option>)}
                                </select>}
                            </th>
                        ))}
                    </tr>
                </thead>
                <tbody>
                    {rows.map(([label, value]) => (
                        <tr key={label}>
                            <th scope="row">{label}</th>
                            {columns.map((column) => <td key={column.product.id}>{value(column) || '—'}</td>)}
                        </tr>
                    ))}
                </tbody>
            </table>
        </div>
    );
}

function CompareDialog({ product, variant, selected, onChange, onClose }: {
    product: ProductResponse;
    variant: VariantSnapshot | null;
    selected: CompareItem[];
    onChange: (items: CompareItem[]) => void;
    onClose: () => void;
}) {
    const dialogRef = useRef<HTMLDialogElement>(null);
    const headingRef = useRef<HTMLHeadingElement>(null);
    const [comparing, setComparing] = useState(false);

    useEffect(() => {
        const dialog = dialogRef.current;
        if (!dialog) return;
        const previousOverflow = document.body.style.overflow;
        dialog.showModal();
        document.body.style.overflow = 'hidden';
        return () => {
            dialog.close();
            document.body.style.overflow = previousOverflow;
        };
    }, []);

    useEffect(() => { headingRef.current?.focus(); }, [comparing]);

    function dismiss() {
        dialogRef.current?.close();
        onClose();
    }

    return (
        <dialog ref={dialogRef} className={`compare-drawer${comparing ? ' is-comparing' : ''}`} aria-labelledby="compare-drawer-title"
            onCancel={(event) => { event.preventDefault(); dismiss(); }}
            onClick={(event) => { if (event.target === event.currentTarget) dismiss(); }}>
            <div className="compare-drawer-shell">
                <header className="compare-drawer-head">
                    <h2 tabIndex={-1} ref={headingRef} id="compare-drawer-title">{comparing ? 'So sánh laptop' : 'Chọn laptop để so sánh'}</h2>
                    <button type="button" className="icon-btn" onClick={dismiss} aria-label="Đóng so sánh"><Icon name="close" /></button>
                </header>
                {comparing ? <CompareTable selected={selected} origin={product} variant={variant} onProductOpen={dismiss} /> : (
                    <ComparePicker origin={product} variant={variant} selected={selected} onAdd={(item) => {
                        if (selected.length < LIMIT && !selected.some(({ id }) => id === item.id)) onChange([...selected, item]);
                    }} />
                )}
                <footer className="compare-tray">
                    {!comparing && <ul className="compare-slots" aria-label="Laptop đã chọn">
                        {Array.from({ length: LIMIT }, (_, index) => {
                            const item = selected[index];
                            return item ? (
                                <li key={item.id} className="compare-slot">
                                    <ProductImage src={item.thumbnailImage} alt="" hint={item.name} />
                                    <span title={item.name}>{item.name}</span>
                                    <button className="icon-btn" aria-label={`Bỏ ${item.name}`} type="button" onClick={() => onChange(selected.filter(({ id }) => id !== item.id))}><Icon name="close" /></button>
                                </li>
                            ) : <li key={`empty-${index}`} className="compare-slot is-empty">Vị trí {index + 1}</li>;
                        })}
                    </ul>}
                    <div className="compare-tray-actions">
                        {comparing ? <button type="button" className="btn" onClick={() => setComparing(false)}><Icon name="arrow-left" /> Đổi laptop</button> : (
                            <>
                                <button type="button" className="btn" disabled={!selected.length} onClick={() => onChange([])}>Xóa tất cả</button>
                                <button type="button" className="btn primary" disabled={selected.length < 2} onClick={() => setComparing(true)}>So sánh ngay</button>
                            </>
                        )}
                        <span aria-live="polite">{selected.length}/{LIMIT} đã chọn</span>
                    </div>
                </footer>
            </div>
        </dialog>
    );
}

export default function ProductCompare({ product, variant }: { product: ProductResponse; variant: VariantSnapshot | null }) {
    const triggerRef = useRef<HTMLButtonElement>(null);
    const [open, setOpen] = useState(false);
    const [selected, setSelected] = useState<CompareItem[]>(() => [{ id: product.id, name: product.name, thumbnailImage: primaryImage(product) }]);

    return (
        <>
            <button ref={triggerRef} type="button" className="text-btn" aria-haspopup="dialog" onClick={() => setOpen(true)}><Icon name="compare" /> So sánh</button>
            {open && <CompareDialog product={product} variant={variant} selected={selected} onChange={setSelected} onClose={() => {
                setOpen(false);
                triggerRef.current?.focus();
            }} />}
        </>
    );
}
