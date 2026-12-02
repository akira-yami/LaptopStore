import { useAuth } from '@/app/providers/AuthProvider';
import { apiErrorMessage, Badge, BadgeTone, formatDateTime, formatMoney, Icon, Modal, PageHeading, Spinner, useToast } from '@/components/ui';
import { ROLES } from '@/constants/roles';
import { catalogApi } from '@/modules/catalog/api/catalogApi';
import { formatMoneyDots, parseMoneyDigits } from '@/utils/currencyInput';
import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { purchaseOrderApi } from '../../api/purchaseOrderApi';
import { supplierApi } from '../../api/supplierApi';
import { PurchaseOrder, Supplier } from '../../types';

const STATUS: Record<string, { label: string; tone: BadgeTone }> = {
    DRAFT: { label: 'Nháp', tone: 'neutral' },
    PARTIALLY_RECEIVED: { label: 'Nhận một phần', tone: 'orange' },
    RECEIVED: { label: 'Đã nhận đủ', tone: 'green' },
    CLOSED: { label: 'Đã đóng', tone: 'neutral' },
    CANCELLED: { label: 'Đã hủy', tone: 'red' },
};

interface VariantOption { id: number; label: string }
interface Line { key: number; variantId: string; quantity: string; unitCost: string }
interface ReceiptForm {
    po: PurchaseOrder;
    qty: Record<number, string>;
    errors: Record<number, string | undefined>;
    key: string;
}

const newLine = (): Line => ({ key: Date.now() + Math.random(), variantId: '', quantity: '1', unitCost: '' });
const idempotencyKey = () => `po-receive-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;

const loadActiveSuppliers = async () =>
    (await supplierApi.getAllSuppliers()).filter((supplier) => supplier.status !== 'INACTIVE');

const loadVariants = async () =>
    (await catalogApi.getAllProducts()).flatMap((product) => (product.variants ?? []).map((variant) => ({
        id: variant.id,
        label: `${product.name} · ${variant.ram}/${variant.storage} · ${variant.sku}`,
    })));

function useOptions<T>(fetchOptions: () => Promise<T[]>) {
    const [options, setOptions] = useState<T[]>([]);
    const [state, setState] = useState<'loading' | 'ready' | 'error'>('loading');
    const load = useCallback(async () => {
        setState('loading');
        try {
            setOptions(await fetchOptions());
            setState('ready');
        } catch {
            setState('error');
        }
    }, [fetchOptions]);
    useEffect(() => { void load(); }, [load]);
    return { options, state, retry: load, available: state === 'ready' && options.length > 0 };
}

function OptionsStatus({ state, available, label, emptyMessage, retry }: {
    state: 'loading' | 'ready' | 'error';
    available: boolean;
    label: string;
    emptyMessage: string;
    retry: () => Promise<void>;
}) {
    if (state === 'loading') return <small role="status">Đang tải {label}…</small>;
    if (state === 'error') return (
        <div className="row wrap" style={{ gap: 8 }}>
            <small className="form-error" role="alert">Không tải được {label}.</small>
            <button type="button" className="btn sm" aria-label={`Thử lại tải ${label}`} onClick={() => void retry()}>Thử lại</button>
        </div>
    );
    return available ? null : <small>{emptyMessage}</small>;
}

const PurchaseOrderListPage: React.FC = () => {
    const { user } = useAuth();
    const toast = useToast();
    const isAdmin = !!user?.roles.includes(ROLES.ADMIN);
    const [searchParams, setSearchParams] = useSearchParams();
    const [orders, setOrders] = useState<PurchaseOrder[]>([]);
    const supplierOptions = useOptions<Supplier>(loadActiveSuppliers);
    const variantOptions = useOptions<VariantOption>(loadVariants);
    const { options: suppliers } = supplierOptions;
    const { options: variants } = variantOptions;
    const canCreate = supplierOptions.available && variantOptions.available;
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState<string | null>(null);

    const [creating, setCreating] = useState(false);
    const [supplierId, setSupplierId] = useState('');
    const [note, setNote] = useState('');
    const [lines, setLines] = useState<Line[]>([newLine()]);
    const [saving, setSaving] = useState(false);

    const [receiving, setReceiving] = useState<ReceiptForm | null>(null);
    const [cancelling, setCancelling] = useState<PurchaseOrder | null>(null);
    const [closing, setClosing] = useState<PurchaseOrder | null>(null);

    const variantLabel = useMemo(() => Object.fromEntries(variants.map((v) => [v.id, v.label])), [variants]);

    const load = useCallback(async () => {
        try {
            setLoading(true);
            setError(null);
            setOrders(await purchaseOrderApi.getAllPurchaseOrders());
        } catch {
            setError('Không tải được danh sách phiếu nhập.');
        } finally {
            setLoading(false);
        }
    }, []);

    useEffect(() => {
        void load();
    }, [load]);

    useEffect(() => {
        if (searchParams.get('new') === '1') {
            setCreating(true);
            const next = new URLSearchParams(searchParams);
            next.delete('new');
            setSearchParams(next, { replace: true });
        }
    }, [searchParams, setSearchParams]);

    const openCreate = () => {
        setSupplierId('');
        setNote('');
        setLines([newLine()]);
        setCreating(true);
    };

    const updateLine = (key: number, patch: Partial<Line>) => setLines((ls) => ls.map((l) => (l.key === key ? { ...l, ...patch } : l)));

    const submitCreate = async (e: React.FormEvent) => {
        e.preventDefault();
        if (!canCreate || saving) return;
        const items = lines.map((l) => ({
            variantId: Number(l.variantId),
            quantity: Number(l.quantity),
            unitCost: /^\d+(?:\.\d{3})*$/.test(l.unitCost) ? parseMoneyDigits(l.unitCost) : Number.NaN,
        }));
        if (!supplierId) return toast('Chọn nhà cung cấp.', { tone: 'error' });
        if (items.some((i) => !i.variantId || !Number.isInteger(i.quantity) || i.quantity < 1 || !Number.isSafeInteger(i.unitCost))) {
            return toast('Kiểm tra lại SKU, số lượng (≥ 1) và đơn giá nhập.', { tone: 'error' });
        }
        if (new Set(items.map((i) => i.variantId)).size !== items.length) {
            return toast('Mỗi SKU chỉ xuất hiện một dòng.', { tone: 'error' });
        }
        try {
            setSaving(true);
            await purchaseOrderApi.createPurchaseOrder({ supplierId: Number(supplierId), note: note.trim() || undefined, items });
            toast('Đã tạo phiếu nhập nháp.');
            setCreating(false);
            await load();
        } catch (err) {
            toast(apiErrorMessage(err, 'Không tạo được phiếu nhập.'), { tone: 'error' });
        } finally {
            setSaving(false);
        }
    };

    const openReceive = (po: PurchaseOrder) => {
        const qty: Record<number, string> = {};
        po.items.forEach((i) => { qty[i.variantId] = String(Math.max(0, i.quantity - (i.receivedQuantity ?? 0))); });
        setReceiving({ po, qty, errors: {}, key: idempotencyKey() });
    };

    const submitReceive = async () => {
        if (!receiving || saving) return;
        const errors: ReceiptForm['errors'] = {};
        const receiptLines: { variantId: number; quantity: number }[] = [];
        for (const item of receiving.po.items) {
            const input = (receiving.qty[item.variantId] ?? '').trim();
            const quantity = Number(input);
            const remaining = item.quantity - (item.receivedQuantity ?? 0);
            if ((input !== '' && !/^\d+$/.test(input)) || quantity > remaining) {
                errors[item.variantId] = `Nhập số nguyên từ 0 đến ${remaining}.`;
            } else if (quantity > 0) {
                receiptLines.push({ variantId: item.variantId, quantity });
            }
        }
        if (Object.keys(errors).length > 0) {
            setReceiving({ ...receiving, errors });
            return;
        }
        if (receiptLines.length === 0) return toast('Nhập số thực nhận cho ít nhất một sản phẩm.', { tone: 'error' });
        try {
            setSaving(true);
            await purchaseOrderApi.receivePurchaseOrder(receiving.po.id, {
                lines: receiptLines,
                idempotencyKey: receiving.key,
            });
            toast('Đã nhận hàng và cộng tồn kho.');
            setReceiving(null);
            await load();
        } catch (err) {
            toast(apiErrorMessage(err, 'Không ghi nhận được phiếu nhập.'), { tone: 'error' });
        } finally {
            setSaving(false);
        }
    };

    const submitCancel = async () => {
        if (!cancelling) return;
        try {
            await purchaseOrderApi.cancelPurchaseOrder(cancelling.id);
            toast(`Đã hủy phiếu PN-${cancelling.id}.`);
            setCancelling(null);
            await load();
        } catch (err) {
            toast(apiErrorMessage(err, 'Không hủy được phiếu nhập.'), { tone: 'error' });
        }
    };

    const submitClose = async () => {
        if (!closing) return;
        try {
            await purchaseOrderApi.closePurchaseOrder(closing.id);
            toast(`Đã đóng phiếu PN-${closing.id}.`);
            setClosing(null);
            await load();
        } catch (err) {
            toast(apiErrorMessage(err, 'Không đóng được phiếu nhập.'), { tone: 'error' });
        }
    };

    const total = (po: PurchaseOrder) => po.items.reduce((s, i) => s + i.quantity * Number(i.unitCost), 0);

    return (
        <>
            <PageHeading
                eyebrow="Vận hành / Nhập hàng"
                title="Phiếu nhập hàng"
                sub={isAdmin
                    ? 'Lập phiếu, nhận hàng, hủy hoặc đóng phiếu nhập; tồn kho được cộng tự động.'
                    : 'Lập phiếu nhập và xác nhận nhận hàng vào kho (hủy/đóng phiếu do Admin hậu kiểm).'}
                actions={<button type="button" className="btn sm primary" onClick={openCreate}><Icon name="plus" /> Lập phiếu nhập</button>}
            />

            {loading ? <Spinner /> : (
                <div className="table-wrap">
                    <table className="data-table">
                        <thead><tr><th>Mã phiếu</th><th>Nhà cung cấp</th><th>Mặt hàng</th><th>Giá trị</th><th>Trạng thái</th><th style={{ textAlign: 'right' }}>Thao tác</th></tr></thead>
                        <tbody>
                            {error ? <tr><td colSpan={6} className="table-empty">{error}</td></tr>
                                : orders.length === 0 ? <tr><td colSpan={6} className="table-empty">Chưa có phiếu nhập. Bấm “Lập phiếu nhập” để bắt đầu.</td></tr>
                                : orders.map((po) => {
                                    const s = STATUS[po.status] ?? { label: po.status, tone: 'neutral' as BadgeTone };
                                    const open = po.status === 'DRAFT' || po.status === 'PARTIALLY_RECEIVED';
                                    return (
                                        <tr key={po.id}>
                                            <td><div className="primary-cell">PN-{po.id}</div><div className="subcell">{formatDateTime(po.createdAt)}</div></td>
                                            <td>{po.supplier?.name ?? '—'}</td>
                                            <td>
                                                <div>{po.items.length} SKU · {po.items.reduce((n, i) => n + i.quantity, 0)} máy</div>
                                                <div className="subcell">Đã nhận {po.items.reduce((n, i) => n + (i.receivedQuantity ?? 0), 0)}</div>
                                            </td>
                                            <td className="primary-cell">{formatMoney(total(po))}</td>
                                            <td><Badge tone={s.tone}>{s.label}</Badge></td>
                                            <td>
                                                <div className="row" style={{ justifyContent: 'flex-end', gap: 8 }}>
                                                    {open && <button type="button" className="btn sm soft" onClick={() => openReceive(po)}>Nhận hàng</button>}
                                                    {isAdmin && po.status === 'PARTIALLY_RECEIVED' && <button type="button" className="btn sm" onClick={() => setClosing(po)}>Đóng phiếu</button>}
                                                    {isAdmin && po.status === 'DRAFT' && <button type="button" className="btn sm danger" onClick={() => setCancelling(po)}>Hủy</button>}
                                                    {!open && <span className="small muted">—</span>}
                                                </div>
                                            </td>
                                        </tr>
                                    );
                                })}
                        </tbody>
                    </table>
                </div>
            )}

            <Modal
                open={creating}
                title="Lập phiếu nhập"
                wide
                onClose={() => setCreating(false)}
                actions={<>
                    <button type="button" className="btn" onClick={() => setCreating(false)}>Hủy</button>
                    <button type="submit" form="po-form" className="btn primary" disabled={saving || !canCreate}>{saving ? 'Đang lưu...' : 'Tạo phiếu nháp'}</button>
                </>}
            >
                <form id="po-form" className="stack" onSubmit={submitCreate}>
                    <label className="field"><span>Nhà cung cấp *</span>
                        <select required disabled={!supplierOptions.available} value={supplierId} onChange={(e) => {
                            setSupplierId(e.target.value);
                            setLines((current) => current.map((line) => ({ ...line, unitCost: '' })));
                        }}>
                            <option value="">— Chọn nhà cung cấp —</option>
                            {suppliers.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
                        </select>
                    </label>
                    <OptionsStatus {...supplierOptions} label="nhà cung cấp" emptyMessage="Chưa có nhà cung cấp đang hoạt động." />
                    <OptionsStatus {...variantOptions} label="danh sách SKU" emptyMessage="Chưa có SKU để lập phiếu nhập." />
                    {lines.map((l, idx) => (
                        <div key={l.key} className="field-row" style={{ gridTemplateColumns: '2.2fr .7fr 1.15fr auto', alignItems: 'end', gap: 10 }}>
                            <label className="field"><span>{idx === 0 ? 'Sản phẩm / SKU *' : ' '}</span>
                                <select required disabled={!variantOptions.available} value={l.variantId} onChange={(e) => updateLine(l.key, { variantId: e.target.value, unitCost: '' })}>
                                    <option value="">— Chọn SKU —</option>
                                    {variants.map((v) => <option key={v.id} value={v.id}>{v.label}</option>)}
                                </select>
                            </label>
                            <label className="field"><span>{idx === 0 ? 'Số lượng' : ' '}</span>
                                <input type="number" min={1} step={1} required value={l.quantity} onChange={(e) => updateLine(l.key, { quantity: e.target.value })} />
                            </label>
                            <label className="field"><span>{idx === 0 ? 'Đơn giá nhập (₫)' : ' '}</span>
                                <div className="input-unit-wrap">
                                    <input
                                        type="text"
                                        inputMode="numeric"
                                        required
                                        value={l.unitCost}
                                        onChange={(e) => {
                                            const raw = e.target.value;
                                            const unitCost = /^(?=.*\d)[\d.]+$/.test(raw) ? formatMoneyDots(raw) || '0' : raw;
                                            updateLine(l.key, { unitCost });
                                        }}
                                        placeholder="VD: 20.000.000"
                                    />
                                    <span className="input-unit-tag">₫</span>
                                </div>
                            </label>
                            <button type="button" className="icon-btn" aria-label="Xóa dòng" disabled={lines.length < 2} onClick={() => setLines((ls) => ls.filter((x) => x.key !== l.key))}>
                                <Icon name="trash" />
                            </button>
                        </div>
                    ))}
                    <div className="row between wrap" style={{ gap: 10 }}>
                        <button type="button" className="text-btn small" onClick={() => setLines((ls) => [...ls, newLine()])}><Icon name="plus" /> Thêm dòng</button>
                        <div className="small">
                            Tổng dự kiến:{' '}
                            <strong>
                                {formatMoney(
                                    lines.reduce(
                                        (sum, l) => sum + (Number(l.quantity) || 0) * parseMoneyDigits(l.unitCost),
                                        0
                                    )
                                )}
                            </strong>
                        </div>
                    </div>
                    <label className="field"><span>Ghi chú</span><textarea value={note} onChange={(e) => setNote(e.target.value)} style={{ minHeight: 60 }} /></label>
                </form>
            </Modal>

            <Modal
                open={!!receiving}
                title={`Nhận hàng · PN-${receiving?.po.id ?? ''}`}
                wide
                onClose={() => setReceiving(null)}
                actions={<>
                    <button
                        type="button"
                        className="btn soft"
                        onClick={() =>
                            setReceiving((r) => {
                                if (!r) return r;
                                const filled: Record<number, string> = {};
                                r.po.items.forEach((i) => {
                                    filled[i.variantId] = String(Math.max(0, i.quantity - (i.receivedQuantity ?? 0)));
                                });
                                return { ...r, qty: filled, errors: {} };
                            })
                        }
                    >
                        Điền đủ còn thiếu
                    </button>
                    <button type="button" className="btn" onClick={() => setReceiving(null)}>Hủy</button>
                    <button type="button" className="btn primary" disabled={saving} onClick={() => void submitReceive()}>{saving ? 'Đang lưu...' : 'Xác nhận nhận hàng'}</button>
                </>}
            >
                {receiving && (
                    <div className="table-wrap">
                        <table className="data-table">
                            <thead><tr><th>SKU</th><th>Đặt</th><th>Đã nhận</th><th>Nhận lần này</th></tr></thead>
                            <tbody>
                                {receiving.po.items.map((i) => (
                                    <tr key={i.variantId}>
                                        <td style={{ whiteSpace: 'normal' }}>{variantLabel[i.variantId] ?? `Biến thể #${i.variantId}`}</td>
                                        <td>{i.quantity}</td>
                                        <td>{i.receivedQuantity ?? 0}</td>
                                        <td>
                                            <input
                                                className="input"
                                                style={{ width: 90 }}
                                                type="text"
                                                inputMode="numeric"
                                                value={receiving.qty[i.variantId] ?? '0'}
                                                onChange={(e) => {
                                                    const quantity = e.target.value;
                                                    setReceiving((r) => r && {
                                                        ...r,
                                                        qty: { ...r.qty, [i.variantId]: quantity },
                                                        errors: { ...r.errors, [i.variantId]: undefined },
                                                    });
                                                }}
                                                aria-label={`Số lượng nhận · ${variantLabel[i.variantId] ?? `Biến thể #${i.variantId}`}`}
                                                aria-invalid={!!receiving.errors[i.variantId]}
                                                aria-describedby={receiving.errors[i.variantId] ? `receipt-error-${i.variantId}` : undefined}
                                            />
                                            {receiving.errors[i.variantId] && (
                                                <div id={`receipt-error-${i.variantId}`} className="form-error" role="alert">
                                                    {receiving.errors[i.variantId]}
                                                </div>
                                            )}
                                        </td>
                                    </tr>
                                ))}
                            </tbody>
                        </table>
                    </div>
                )}
            </Modal>

            <Modal
                open={!!cancelling}
                title={`Hủy phiếu PN-${cancelling?.id ?? ''}?`}
                onClose={() => setCancelling(null)}
                actions={<>
                    <button type="button" className="btn" onClick={() => setCancelling(null)}>Không</button>
                    <button type="button" className="btn primary" onClick={() => void submitCancel()}>Hủy phiếu</button>
                </>}
            >
                <p className="muted">Phiếu đã hủy không thể nhận hàng.</p>
            </Modal>

            <Modal
                open={!!closing}
                title={`Đóng phiếu PN-${closing?.id ?? ''}?`}
                onClose={() => setClosing(null)}
                actions={<>
                    <button type="button" className="btn" onClick={() => setClosing(null)}>Không</button>
                    <button type="button" className="btn primary" onClick={() => void submitClose()}>Đóng phiếu</button>
                </>}
            >
                <p className="muted">Phiếu nhập một phần sau khi đóng sẽ không nhận thêm hàng.</p>
            </Modal>
        </>
    );
};

export default PurchaseOrderListPage;
