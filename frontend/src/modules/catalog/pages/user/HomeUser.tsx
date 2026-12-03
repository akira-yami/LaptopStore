import laduxHero from '@/assets/images/ladux-hero.webp';
import laduxHeroSmall from '@/assets/images/ladux-hero-small.webp';
import { EmptyState, Icon, IconName } from '@/components/ui';
import FeaturedCoupons from '@/modules/promotion/components/FeaturedCoupons';
import { assistantAvatarUrl, resolveImageUrl } from '@/utils/image';
import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { catalogApi } from '../../api/catalogApi';
import HomeBrands from '../../components/HomeBrands';
import ProductCard, { ProductCardSkeleton } from '../../components/ProductCard';
import { Category, ProductSummaryResponse } from '../../types/catalog';
import './HomeCollections.css';

const TRUST: [IconName, string][] = [
    ['shield', 'Chính hãng 100%'],
    ['truck', 'Giao hàng toàn quốc'],
    ['wallet', 'Thanh toán linh hoạt'],
    ['headset', 'Tư vấn tận tâm'],
];

const categoryLink = (name: string) => `/products?categoryName=${encodeURIComponent(name)}`;

export const HomeUser: React.FC = () => {
    const [categories, setCategories] = useState<Category[]>([]);
    const [activeCategory, setActiveCategory] = useState<string>('');
    const [products, setProducts] = useState<ProductSummaryResponse[]>([]);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState(false);

    useEffect(() => {
        catalogApi.getCategories()
            .then((list) => setCategories(list.filter((c) => c.active !== false)))
            .catch(() => setCategories([]));
    }, []);

    useEffect(() => {
        let cancelled = false;
        setLoading(true);
        setError(false);
        catalogApi.searchProducts({ page: 0, size: 8, categoryName: activeCategory || undefined })
            .then((page) => {
                if (cancelled) return;
                setProducts(page.content);
            })
            .catch(() => !cancelled && setError(true))
            .finally(() => !cancelled && setLoading(false));
        return () => { cancelled = true; };
    }, [activeCategory]);

    const chips = [{ name: '', label: 'Tất cả' }, ...categories.slice(0, 5).map((c) => ({ name: c.name, label: c.name }))];

    return (
        <div className="ls-container home-page">
            <section className="hero" aria-labelledby="home-hero-title">
                <div className="hero-copy">
                    <p className="hero-intro">
                        <img className="assistant-avatar" src={assistantAvatarUrl} alt="" width={32} height={32} />
                        Trợ lý AI của LaptopStore
                    </p>
                    <h1 id="home-hero-title">Chọn laptop <span>cùng Ladux.</span></h1>
                    <p className="hero-summary">Nhận gợi ý laptop theo nhu cầu và ngân&nbsp;sách của bạn.</p>
                    <div className="row hero-actions">
                        <Link to="/ai-assistant" className="btn primary">Hỏi Ladux <Icon name="arrow-right" /></Link>
                        <Link to="/products" className="btn hero-secondary">Khám phá laptop</Link>
                    </div>
                </div>
                <div className="hero-art">
                    <img
                        src={laduxHero}
                        srcSet={`${laduxHeroSmall} 800w, ${laduxHero} 1536w`}
                        sizes="(max-width: 700px) calc(100vw - 32px), (max-width: 820px) 55vw, min(60vw, 860px)"
                        alt="Robot Ladux màu cam vẫy tay bên cạnh chiếc laptop đang mở."
                        width={1536}
                        height={1024}
                        fetchPriority="high"
                    />
                </div>
            </section>

            <ul className="trust-row">
                {TRUST.map(([icon, title]) => (
                    <li className="trust-item" key={title}>
                        <Icon name={icon} />
                        {title}
                    </li>
                ))}
            </ul>

            <FeaturedCoupons />
            <HomeBrands />

            <section className="section home-catalog" aria-labelledby="home-catalog-title">
                <div className="section-head">
                    <h2 id="home-catalog-title">Laptop theo nhu cầu</h2>
                    <Link to={activeCategory ? categoryLink(activeCategory) : '/products'} className="text-btn">
                        Xem tất cả <Icon name="arrow-right" />
                    </Link>
                </div>
                <div className="chips" role="group" aria-label="Lọc theo nhu cầu">
                    {chips.map((c) => (
                        <button
                            key={c.label}
                            type="button"
                            aria-pressed={activeCategory === c.name}
                            className={`chip ${activeCategory === c.name ? 'active' : ''}`}
                            onClick={() => setActiveCategory(c.name)}
                        >
                            {c.label}
                        </button>
                    ))}
                </div>

                {loading ? (
                    <div className="products-grid">
                        {Array.from({ length: 4 }, (_, i) => <ProductCardSkeleton key={i} />)}
                    </div>
                ) : error ? (
                    <EmptyState icon="alert" title="Chưa tải được sản phẩm" copy="Không kết nối được máy chủ. Hãy kiểm tra backend đang chạy rồi tải lại trang." />
                ) : products.length === 0 ? (
                    <EmptyState icon="search" title="Chưa có sản phẩm trong nhóm này" copy="Thử chọn nhu cầu khác hoặc xem toàn bộ laptop." action={{ label: 'Xem tất cả laptop', to: '/products' }} />
                ) : (
                    <div className="products-grid">
                        {products.map((p) => <ProductCard key={p.id} product={p} />)}
                    </div>
                )}
            </section>

            <section className="home-collections" aria-labelledby="collection-title">
                <div className="collection-heading">
                    <h2 id="collection-title">Laptop theo cách bạn&nbsp;dùng</h2>
                    <Link to="/products" className="collection-all">
                        Xem tất cả laptop <Icon name="arrow-right" />
                    </Link>
                </div>
                <div className="collection-grid">
                    <Link to={categoryLink('Gaming')} className="collection-card collection-card--gaming" aria-label="Xem laptop gaming">
                        <div className="collection-copy">
                            <h3>Laptop gaming</h3>
                            <p>Đồ họa mạnh, khung hình mượt cho tựa game bạn thích.</p>
                        </div>
                        <img className="collection-device" src={resolveImageUrl('/images/collection-gaming.webp')} alt="" width={800} height={600} loading="lazy" decoding="async" />
                        <span className="collection-action">Xem laptop gaming <Icon name="arrow-right" /></span>
                    </Link>
                    <Link to={categoryLink('Mỏng nhẹ')} className="collection-card collection-card--thin" aria-label="Xem máy mỏng nhẹ">
                        <div className="collection-copy">
                            <h3>Laptop<br />mỏng nhẹ</h3>
                            <p>Gọn nhẹ để mang theo khi đi học, đi làm.</p>
                            <span className="collection-action">Xem máy <Icon name="arrow-right" /></span>
                        </div>
                        <img className="collection-device" src={resolveImageUrl('/images/collection-thin.webp')} alt="" width={800} height={600} loading="lazy" decoding="async" />
                    </Link>

                    <article className="collection-card collection-card--ladux">
                        <div className="collection-ladux-title">
                            <img className="assistant-avatar" src={assistantAvatarUrl} alt="" width={48} height={48} loading="lazy" />
                            <h3>Hỏi Ladux chọn máy</h3>
                        </div>
                        <p>Nhận gợi ý theo nhu cầu và ngân sách.</p>
                        <div className="collection-ladux-actions">
                            <span className="collection-prompt">
                                <Icon name="sparkles" /> “Laptop đi học dưới 20 triệu”
                            </span>
                            <Link to="/ai-assistant" className="collection-action">
                                Hỏi Ladux <Icon name="arrow-right" />
                            </Link>
                        </div>
                    </article>
                </div>
            </section>
        </div>
    );
};

export default HomeUser;
