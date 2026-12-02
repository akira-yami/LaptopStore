import React, { useId, useRef, useState } from 'react';
import { Badge, Icon, ProductImage } from '@/components/ui';
import { ProductImageDto } from '../types/catalog';

interface ProductImageGalleryEditorProps {
  images: ProductImageDto[];
  urlValue: string;
  onUrlChange: (value: string) => void;
  onAddUrl: () => void;
  onUploadFiles: (files: File[]) => Promise<void>;
  onRemove: (index: number) => void;
  onSetPrimary: (index: number) => void;
  uploading?: boolean;
  urlPlaceholder?: string;
  emptyText?: string;
  compact?: boolean;
}

/** Trình chỉnh sửa bộ ảnh sản phẩm: kéo-thả / tải nhiều tệp ảnh từ máy tính hoặc dán URL, chọn ảnh chính. */
export const ProductImageGalleryEditor: React.FC<ProductImageGalleryEditorProps> = ({
  images,
  urlValue,
  onUrlChange,
  onAddUrl,
  onUploadFiles,
  onRemove,
  onSetPrimary,
  uploading = false,
  urlPlaceholder = 'Hoặc dán URL / đường dẫn ảnh (/uploads/..., https://...)',
  emptyText = 'Chưa có ảnh nào. Hãy tải ảnh từ thiết bị hoặc thêm bằng URL.',
  compact = false,
}) => {
  const inputId = useId();
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const [dragOver, setDragOver] = useState(false);

  const handleFiles = async (fileList: FileList | null) => {
    if (!fileList || fileList.length === 0) return;
    await onUploadFiles(Array.from(fileList));
    if (fileInputRef.current) {
      fileInputRef.current.value = '';
    }
  };

  return (
    <div className="stack" style={{ gap: 10 }}>
      <label
        htmlFor={inputId}
        onDragOver={(e) => {
          e.preventDefault();
          setDragOver(true);
        }}
        onDragLeave={() => setDragOver(false)}
        onDrop={(e) => {
          e.preventDefault();
          setDragOver(false);
          if (!uploading) {
            void handleFiles(e.dataTransfer.files);
          }
        }}
        style={{
          border: `1.5px dashed ${dragOver ? 'var(--orange, #f97316)' : 'var(--line-strong, #cbd5e1)'}`,
          background: dragOver ? 'var(--orange-soft, rgba(249,115,22,0.08))' : 'var(--bg-subtle, #f8fafc)',
          borderRadius: 10,
          padding: compact ? '12px 14px' : '16px 18px',
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          gap: 12,
          flexWrap: 'wrap',
          cursor: uploading ? 'wait' : 'pointer',
          transition: 'border-color 0.15s, background 0.15s',
        }}
      >
        <input
          ref={fileInputRef}
          id={inputId}
          type="file"
          accept="image/jpeg,image/png,image/webp"
          multiple
          disabled={uploading}
          aria-label="Chọn tệp ảnh từ thiết bị"
          style={{ display: 'none' }}
          onChange={(e) => void handleFiles(e.target.files)}
        />
        <div className="row" style={{ gap: 10, alignItems: 'center' }}>
          <span
            style={{
              width: 34,
              height: 34,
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
              {uploading ? 'Đang tải ảnh lên...' : 'Tải ảnh từ máy tính hoặc kéo thả vào đây'}
            </div>
            <div className="small muted">Hỗ trợ nhiều ảnh cùng lúc (JPG, PNG, WebP · tối đa 5 MB/ảnh)</div>
          </div>
        </div>
        <span className="btn sm soft" style={{ pointerEvents: 'none' }}>
          <Icon name="plus" /> Chọn ảnh
        </span>
      </label>

      <div className="row" style={{ gap: 8 }}>
        <input
          type="text"
          value={urlValue}
          onChange={(e) => onUrlChange(e.target.value)}
          placeholder={urlPlaceholder}
          style={{ flex: 1 }}
          onKeyDown={(e) => {
            if (e.key === 'Enter') {
              e.preventDefault();
              onAddUrl();
            }
          }}
        />
        <button type="button" className="btn sm soft" onClick={onAddUrl} disabled={uploading}>
          <Icon name="plus" /> Thêm ảnh từ URL
        </button>
      </div>

      {images.length === 0 ? (
        <p className="table-empty" style={{ margin: 0 }}>
          {emptyText}
        </p>
      ) : (
        <div
          style={{
            display: 'grid',
            gridTemplateColumns: `repeat(auto-fill, minmax(${compact ? 150 : 175}px, 1fr))`,
            gap: compact ? 10 : 14,
          }}
        >
          {images.map((img, idx) => (
            <div
              key={img.id ? `id-${img.id}` : `url-${img.imageUrl}-${idx}`}
              style={{
                border: img.isPrimary
                  ? '2px solid var(--ls-accent, #3b82f6)'
                  : '1px solid var(--line, #e5e7eb)',
                borderRadius: 8,
                padding: 8,
                display: 'flex',
                flexDirection: 'column',
                gap: 6,
                background: 'var(--ls-card, #fff)',
              }}
            >
              <div
                style={{
                  height: compact ? 84 : 112,
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                  overflow: 'hidden',
                  borderRadius: 6,
                  background: 'var(--bg-subtle, #f8fafc)',
                }}
              >
                <ProductImage
                  src={img.imageUrl}
                  alt={`Ảnh sản phẩm ${idx + 1}`}
                  style={{ maxHeight: '100%', maxWidth: '100%', objectFit: 'contain' }}
                />
              </div>
              <div
                className="small muted"
                style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}
                title={img.imageUrl}
              >
                {img.imageUrl}
              </div>
              <div className="row between" style={{ gap: 4, marginTop: 'auto' }}>
                {img.isPrimary ? (
                  <Badge tone="green">Ảnh chính</Badge>
                ) : (
                  <button
                    type="button"
                    className="btn sm soft"
                    onClick={() => onSetPrimary(idx)}
                  >
                    Đặt làm chính
                  </button>
                )}
                <button
                  type="button"
                  className="btn sm danger"
                  onClick={() => onRemove(idx)}
                  title="Xóa ảnh"
                >
                  <Icon name="trash" />
                </button>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
};
