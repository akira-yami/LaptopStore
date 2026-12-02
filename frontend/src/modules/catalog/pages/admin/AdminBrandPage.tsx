import { apiErrorMessage, Badge, Icon, Modal, PageHeading, Spinner, useToast } from '@/components/ui';
import { resolveImageUrl } from '@/utils/image';
import React, { useEffect, useId, useRef, useState } from 'react';
import { brandApi } from '../../api/brandApi';
import { Brand, CreateBrandRequest } from '../../types';

const ALLOWED_LOGO_MIME_TYPES = new Set(['image/jpeg', 'image/png', 'image/webp']);
const MAX_LOGO_BYTES = 5 * 1024 * 1024;

const KNOWN_BRAND_LOGOS: Record<string, string> = {
  apple: 'https://cdn.simpleicons.org/apple',
  asus: 'https://cdn.simpleicons.org/asus',
  dell: 'https://cdn.simpleicons.org/dell',
  hp: 'https://cdn.simpleicons.org/hp',
  lenovo: 'https://cdn.simpleicons.org/lenovo',
  acer: 'https://cdn.simpleicons.org/acer',
  msi: 'https://cdn.simpleicons.org/msi',
  lg: 'https://cdn.simpleicons.org/lg',
  gigabyte: 'https://cdn.simpleicons.org/gigabyte',
  samsung: 'https://cdn.simpleicons.org/samsung',
  razer: 'https://cdn.simpleicons.org/razer',
  microsoft: 'https://cdn.simpleicons.org/microsoft',
};

const suggestBrandLogo = (brandName: string): string | null => {
  const key = brandName.trim().toLowerCase();
  return KNOWN_BRAND_LOGOS[key] ?? null;
};

const BrandLogoPreview: React.FC<{ name: string; logoUrl?: string | null; size?: number }> = ({
  name,
  logoUrl,
  size = 36,
}) => {
  const [broken, setBroken] = useState(false);

  useEffect(() => {
    setBroken(false);
  }, [logoUrl]);

  const resolved = logoUrl ? resolveImageUrl(logoUrl) : '';
  const initial = (name.trim()[0] || '?').toUpperCase();

  return (
    <div
      style={{
        width: size + 16,
        height: size,
        borderRadius: 8,
        border: '1px solid var(--line, #e5e7eb)',
        background: '#ffffff',
        display: 'inline-flex',
        alignItems: 'center',
        justifyContent: 'center',
        padding: 5,
        flexShrink: 0,
        overflow: 'hidden',
      }}
    >
      {resolved && !broken ? (
        <img
          src={resolved}
          alt={`Logo ${name}`}
          onError={() => setBroken(true)}
          style={{ maxWidth: '100%', maxHeight: '100%', objectFit: 'contain' }}
        />
      ) : (
        <span style={{ fontWeight: 700, fontSize: 13, color: '#64748b' }}>{initial}</span>
      )}
    </div>
  );
};

export const AdminBrandPage: React.FC = () => {
  const toast = useToast();
  const [brands, setBrands] = useState<Brand[]>([]);
  const [loading, setLoading] = useState<boolean>(true);
  const [error, setError] = useState<string | null>(null);

  const [isModalOpen, setIsModalOpen] = useState<boolean>(false);
  const [editingBrand, setEditingBrand] = useState<Brand | null>(null);
  const [name, setName] = useState<string>('');
  const [description, setDescription] = useState<string>('');
  const [logoUrl, setLogoUrl] = useState<string>('');
  const [uploadingLogo, setUploadingLogo] = useState<boolean>(false);
  const [dragOverLogo, setDragOverLogo] = useState<boolean>(false);
  const logoFileInputId = useId();
  const logoFileInputRef = useRef<HTMLInputElement | null>(null);
  const [submitting, setSubmitting] = useState<boolean>(false);
  const [deleting, setDeleting] = useState<Brand | null>(null);

  const fetchBrands = async () => {
    setLoading(true);
    setError(null);
    try {
      setBrands(await brandApi.getAllBrands());
    } catch (err: unknown) {
      setError(apiErrorMessage(err, 'Không thể tải danh sách thương hiệu.'));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void fetchBrands();
  }, []);

  const openModal = (brand: Brand | null) => {
    setEditingBrand(brand);
    setName(brand?.name ?? '');
    setDescription(brand?.description ?? '');
    setLogoUrl(brand?.logoUrl ?? '');
    setIsModalOpen(true);
  };

  const handleApplySuggestedLogo = () => {
    const suggested = suggestBrandLogo(name);
    if (!suggested) {
      toast('Không có logo gợi ý sẵn cho tên hãng này. Hãy tải ảnh lên hoặc dán URL logo trực tiếp.', { tone: 'error' });
      return;
    }
    setLogoUrl(suggested);
  };

  const handleUploadLogoFile = async (file: File | null | undefined) => {
    if (!file) return;
    if (!ALLOWED_LOGO_MIME_TYPES.has(file.type)) {
      toast('Chỉ hỗ trợ ảnh JPG, PNG hoặc WebP tối đa 5 MB.', { tone: 'error' });
      if (logoFileInputRef.current) logoFileInputRef.current.value = '';
      return;
    }
    if (file.size > MAX_LOGO_BYTES) {
      toast('Ảnh logo không được vượt quá 5 MB.', { tone: 'error' });
      if (logoFileInputRef.current) logoFileInputRef.current.value = '';
      return;
    }
    setUploadingLogo(true);
    try {
      const uploaded = await brandApi.uploadBrandLogo(file);
      setLogoUrl(uploaded.url);
      toast('Đã tải ảnh logo thương hiệu lên.');
    } catch (err: unknown) {
      toast(apiErrorMessage(err, 'Tải ảnh logo thất bại.'), { tone: 'error' });
    } finally {
      setUploadingLogo(false);
      if (logoFileInputRef.current) logoFileInputRef.current.value = '';
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!name.trim()) {
      toast('Tên thương hiệu không được để trống.', { tone: 'error' });
      return;
    }
    const trimmedLogo = logoUrl.trim();
    if (
      trimmedLogo &&
      !trimmedLogo.startsWith('https://') &&
      !trimmedLogo.startsWith('http://') &&
      !trimmedLogo.startsWith('/uploads/') &&
      !trimmedLogo.startsWith('/images/') &&
      !trimmedLogo.startsWith('/api/v1/')
    ) {
      toast('URL logo phải bắt đầu bằng https://, http://, /uploads/ hoặc /images/.', { tone: 'error' });
      return;
    }
    setSubmitting(true);
    try {
      const payload: CreateBrandRequest = {
        name: name.trim(),
        description: description.trim() || undefined,
        ...(trimmedLogo || editingBrand?.logoUrl ? { logoUrl: trimmedLogo } : {}),
      };
      if (editingBrand) {
        await brandApi.updateBrand(editingBrand.id, payload);
        toast('Đã cập nhật thương hiệu.');
      } else {
        await brandApi.createBrand(payload);
        toast('Đã thêm thương hiệu mới.');
      }
      setIsModalOpen(false);
      await fetchBrands();
    } catch (err: unknown) {
      toast(apiErrorMessage(err, 'Lưu thương hiệu thất bại.'), { tone: 'error' });
    } finally {
      setSubmitting(false);
    }
  };

  const confirmDelete = async () => {
    if (!deleting) return;
    try {
      await brandApi.deleteBrand(deleting.id);
      toast(`Đã tạm ẩn thương hiệu “${deleting.name}”.`);
      setDeleting(null);
      await fetchBrands();
    } catch (err: unknown) {
      toast(apiErrorMessage(err, 'Xóa thương hiệu thất bại. Hãng có thể đang có sản phẩm.'), { tone: 'error' });
    }
  };

  const handleReactivate = async (brand: Brand) => {
    try {
      await brandApi.updateBrandStatus(brand.id, true);
      toast(`Đã kích hoạt lại thương hiệu “${brand.name}”.`);
      await fetchBrands();
    } catch (err: unknown) {
      toast(apiErrorMessage(err, 'Kích hoạt lại thương hiệu thất bại.'), { tone: 'error' });
    }
  };

  return (
    <>
      <PageHeading
        eyebrow="Quản trị / Thương hiệu"
        title="Hãng sản xuất"
        sub="Quản lý danh sách, logo và trạng thái kinh doanh của các thương hiệu laptop."
        actions={
          <button type="button" className="btn sm primary" onClick={() => openModal(null)}>
            <Icon name="plus" /> Thêm thương hiệu
          </button>
        }
      />

      {loading ? (
        <Spinner />
      ) : (
        <div className="table-wrap">
          <table className="data-table">
            <thead>
              <tr>
                <th>ID</th>
                <th>Logo</th>
                <th>Tên thương hiệu</th>
                <th>Mô tả</th>
                <th>Trạng thái</th>
                <th style={{ textAlign: 'right' }}>Thao tác</th>
              </tr>
            </thead>
            <tbody>
              {error ? (
                <tr>
                  <td colSpan={6} className="table-empty">
                    {error}
                  </td>
                </tr>
              ) : brands.length === 0 ? (
                <tr>
                  <td colSpan={6} className="table-empty">
                    Chưa có thương hiệu nào.
                  </td>
                </tr>
              ) : (
                brands.map((b) => (
                  <tr key={b.id}>
                    <td className="muted">{b.id}</td>
                    <td>
                      <BrandLogoPreview name={b.name} logoUrl={b.logoUrl} />
                    </td>
                    <td className="primary-cell">{b.name}</td>
                    <td style={{ whiteSpace: 'normal', maxWidth: 360 }}>{b.description || '—'}</td>
                    <td>{b.active ? <Badge tone="green">Đang kinh doanh</Badge> : <Badge>Tạm ẩn</Badge>}</td>
                    <td>
                      <div className="row" style={{ justifyContent: 'flex-end', gap: 8 }}>
                        <button type="button" className="btn sm" onClick={() => openModal(b)}>
                          <Icon name="edit" /> Sửa
                        </button>
                        {b.active ? (
                          <button type="button" className="btn sm danger" onClick={() => setDeleting(b)}>
                            <Icon name="trash" /> Xóa
                          </button>
                        ) : (
                          <button type="button" className="btn sm soft" onClick={() => void handleReactivate(b)}>
                            <Icon name="refresh" /> Kích hoạt lại
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      )}

      <Modal
        open={isModalOpen}
        title={editingBrand ? 'Sửa thương hiệu' : 'Thêm thương hiệu'}
        onClose={() => setIsModalOpen(false)}
        actions={
          <>
            <button
              type="button"
              className="btn"
              onClick={() => setIsModalOpen(false)}
              disabled={submitting || uploadingLogo}
            >
              Hủy
            </button>
            <button
              type="submit"
              form="brand-form"
              className="btn primary"
              disabled={submitting || uploadingLogo}
            >
              {submitting ? 'Đang lưu...' : 'Lưu'}
            </button>
          </>
        }
      >
        <form id="brand-form" className="stack" onSubmit={handleSubmit}>
          <label className="field">
            <span>Tên thương hiệu *</span>
            <input
              required
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="Ví dụ: Apple, ASUS, Dell, Lenovo..."
            />
          </label>
          <div className="field">
            <span>Tải ảnh logo lên</span>
            <label
              htmlFor={logoFileInputId}
              onDragOver={(e) => {
                e.preventDefault();
                setDragOverLogo(true);
              }}
              onDragLeave={() => setDragOverLogo(false)}
              onDrop={(e) => {
                e.preventDefault();
                setDragOverLogo(false);
                if (!uploadingLogo) {
                  void handleUploadLogoFile(e.dataTransfer.files?.[0]);
                }
              }}
              style={{
                border: `1.5px dashed ${dragOverLogo ? 'var(--orange, #f97316)' : 'var(--line-strong, #cbd5e1)'}`,
                background: dragOverLogo ? 'var(--orange-soft, rgba(249,115,22,0.08))' : 'var(--bg-subtle, #f8fafc)',
                borderRadius: 10,
                padding: '12px 14px',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'space-between',
                gap: 12,
                flexWrap: 'wrap',
                cursor: uploadingLogo ? 'wait' : 'pointer',
                transition: 'border-color 0.15s, background 0.15s',
              }}
            >
              <input
                ref={logoFileInputRef}
                id={logoFileInputId}
                type="file"
                accept="image/jpeg,image/png,image/webp"
                disabled={uploadingLogo}
                aria-label="Chọn ảnh logo thương hiệu"
                style={{ display: 'none' }}
                onChange={(e) => void handleUploadLogoFile(e.target.files?.[0])}
              />
              <div className="row" style={{ gap: 10, alignItems: 'center' }}>
                <span
                  style={{
                    width: 32,
                    height: 32,
                    borderRadius: 8,
                    background: '#fff',
                    border: '1px solid var(--line, #e2e8f0)',
                    display: 'inline-flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    color: 'var(--orange, #f97316)',
                  }}
                >
                  <Icon name="upload" />
                </span>
                <div>
                  <div style={{ fontWeight: 600, fontSize: 13.5 }}>
                    {uploadingLogo ? 'Đang tải ảnh logo lên...' : 'Tải ảnh từ máy tính hoặc kéo thả vào đây'}
                  </div>
                  <div className="small muted">Định dạng JPG, PNG, WebP · tối đa 5 MB</div>
                </div>
              </div>
              <span className="btn sm soft" style={{ pointerEvents: 'none' }}>
                <Icon name="plus" /> Chọn ảnh
              </span>
            </label>
          </div>
          <label className="field">
            <span>URL Logo</span>
            <div className="row" style={{ gap: 8 }}>
              <input
                value={logoUrl}
                onChange={(e) => setLogoUrl(e.target.value)}
                placeholder="https://cdn.simpleicons.org/apple"
                style={{ flex: 1 }}
              />
              {suggestBrandLogo(name) && (
                <button type="button" className="btn sm soft" onClick={handleApplySuggestedLogo} disabled={uploadingLogo}>
                  Gợi ý logo
                </button>
              )}
            </div>
          </label>
          <div className="row between" style={{ gap: 12, alignItems: 'center' }}>
            <div className="row" style={{ gap: 12, alignItems: 'center' }}>
              <BrandLogoPreview name={name || 'Hãng'} logoUrl={logoUrl} size={40} />
              <span className="small muted">
                {logoUrl.trim()
                  ? 'Xem trước logo thương hiệu'
                  : 'Chưa có logo — có thể tải ảnh từ máy tính, dán URL hoặc bấm Gợi ý logo.'}
              </span>
            </div>
            {logoUrl.trim() && (
              <button
                type="button"
                className="btn sm soft"
                onClick={() => setLogoUrl('')}
                disabled={uploadingLogo}
              >
                Xóa logo
              </button>
            )}
          </div>
          <label className="field">
            <span>Mô tả</span>
            <textarea
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Mô tả tóm tắt thương hiệu"
              style={{ minHeight: 80 }}
            />
          </label>
        </form>
      </Modal>

      <Modal
        open={!!deleting}
        title={`Xóa thương hiệu “${deleting?.name ?? ''}”?`}
        onClose={() => setDeleting(null)}
        actions={
          <>
            <button type="button" className="btn" onClick={() => setDeleting(null)}>
              Hủy
            </button>
            <button type="button" className="btn primary" onClick={() => void confirmDelete()}>
              Xóa
            </button>
          </>
        }
      >
        <p className="muted">Thao tác sẽ xóa hoặc tạm ẩn thương hiệu khỏi danh mục kinh doanh.</p>
      </Modal>
    </>
  );
};

export default AdminBrandPage;
