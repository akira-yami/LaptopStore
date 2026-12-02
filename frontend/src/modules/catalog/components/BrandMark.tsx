import { resolveImageUrl } from '@/utils/image';
import { useState } from 'react';
import type { Brand } from '../types/catalog';

export default function BrandMark({ brand, fallback }: { brand: Brand; fallback?: string }) {
    const logo = resolveImageUrl(brand.logoUrl?.trim());
    const [failedLogo, setFailedLogo] = useState('');

    return (
        <span className="catalog-brand-logo" aria-hidden="true">
            {logo && logo !== failedLogo ? (
                <img src={logo} alt="" width={72} height={34} decoding="async" onError={() => setFailedLogo(logo)} />
            ) : (
                <span>{fallback ?? brand.name.trim().charAt(0).toLocaleUpperCase('vi')}</span>
            )}
        </span>
    );
}
