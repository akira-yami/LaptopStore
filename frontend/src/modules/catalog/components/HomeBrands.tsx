import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { catalogApi } from '../api/catalogApi';
import type { Brand } from '../types/catalog';
import BrandMark from './BrandMark';

export default function HomeBrands() {
    const [brands, setBrands] = useState<Brand[] | null>(null);

    useEffect(() => {
        let cancelled = false;
        catalogApi.getBrands()
            .then((list) => {
                if (!cancelled) {
                    setBrands(list
                        .filter((brand) => brand.active !== false)
                        .sort((left, right) => left.name.localeCompare(right.name, 'vi')));
                }
            })
            .catch(() => {
                if (!cancelled) setBrands([]);
            });
        return () => { cancelled = true; };
    }, []);

    if (brands?.length === 0) return null;

    return (
        <section className="home-brands" aria-labelledby="home-brands-title" aria-busy={brands === null}>
            <h2 id="home-brands-title">Thương hiệu laptop</h2>
            <ul className="home-brand-grid">
                {brands === null ? Array.from({ length: 7 }, (_, index) => (
                    <li key={index} aria-hidden="true"><div className="home-brand-tile home-brand-skeleton" /></li>
                )) : brands.map((brand) => (
                    <li key={brand.id}>
                        <Link
                            className="home-brand-tile"
                            to={`/products?brandName=${encodeURIComponent(brand.name)}`}
                            aria-label={`Xem laptop ${brand.name}`}
                            title={brand.name}
                        >
                            <BrandMark brand={brand} fallback={brand.name} />
                        </Link>
                    </li>
                ))}
            </ul>
        </section>
    );
}
