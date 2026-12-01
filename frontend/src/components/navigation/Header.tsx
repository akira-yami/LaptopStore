import { useAuth } from '@/app/providers/AuthProvider';
import { useCart } from '@/app/providers/CartProvider';
import { ADMIN_HOME, STAFF_HOME } from '@/app/router/workspacePaths';
import { Brand, Icon, useToast } from '@/components/ui';
import { ThemeToggle } from '@/components/ui/ThemeToggle';
import { ROLES } from '@/constants/roles';
import { useHeaderScrolled } from '@/layouts/useHeaderScrolled';
import { SmartSearchDropdown } from '@/modules/catalog/components/SmartSearchDropdown';
import { resolveAvatarUrl } from '@/utils/image';
import React, { useEffect, useRef, useState } from 'react';
import { Link, NavLink, useLocation, useNavigate, useSearchParams } from 'react-router-dom';

const initials = (name?: string, username?: string) => {
    const source = name?.trim() || username || 'LS';
    const parts = source.split(/\s+/).filter(Boolean);
    return (parts.length > 1 ? parts[parts.length - 2][0] + parts[parts.length - 1][0] : source.slice(0, 2)).toUpperCase();
};

export const Header: React.FC = () => {
    const scrolled = useHeaderScrolled();
    const { user, isAuthenticated, logout } = useAuth();
    const { count } = useCart();
    const toast = useToast();
    const navigate = useNavigate();
    const location = useLocation();
    const [searchParams] = useSearchParams();

    const [keyword, setKeyword] = useState(searchParams.get('keyword') ?? '');
    const [menuOpen, setMenuOpen] = useState(false);
    const [mobileOpen, setMobileOpen] = useState(false);
    const menuRef = useRef<HTMLDivElement>(null);

    const isStaff = !!user?.roles.some((r) => r === ROLES.STAFF || r === ROLES.ADMIN);
    const isAdmin = !!user?.roles.includes(ROLES.ADMIN);

    // Đồng bộ ô tìm kiếm với URL và đóng menu khi chuyển trang.
    useEffect(() => {
        setKeyword(searchParams.get('keyword') ?? '');
    }, [searchParams]);
    useEffect(() => {
        setMenuOpen(false);
        setMobileOpen(false);
    }, [location.pathname, location.search]);

    useEffect(() => {
        if (!menuOpen) return;
        const onClick = (e: MouseEvent) => {
            if (menuRef.current && !menuRef.current.contains(e.target as Node)) setMenuOpen(false);
        };
        const onKey = (e: KeyboardEvent) => e.key === 'Escape' && setMenuOpen(false);
        document.addEventListener('mousedown', onClick);
        document.addEventListener('keydown', onKey);
        return () => {
            document.removeEventListener('mousedown', onClick);
            document.removeEventListener('keydown', onKey);
        };
    }, [menuOpen]);

    const handleLogout = async () => {
        setMenuOpen(false);
        try {
            await logout();
        } finally {
            toast('Bạn đã đăng xuất. Hẹn gặp lại!');
            navigate('/');
        }
    };

    const searchForm = (className: string) => (
        <SmartSearchDropdown
            keyword={keyword}
            onKeywordChange={setKeyword}
            className={className}
        />
    );

    const navLinks = (
        <>
            <NavLink to="/products" className={({ isActive }) => (isActive ? 'active' : '')}>Laptop</NavLink>
            <NavLink to="/smartfit" className={({ isActive }) => (isActive ? 'active' : '')}>So sánh &amp; SmartFit</NavLink>
            <NavLink to="/ai-assistant" className={({ isActive }) => (isActive ? 'active' : '')}>Tư vấn với Ladux</NavLink>
            <NavLink to="/orders" className={({ isActive }) => (isActive ? 'active' : '')}>Đơn hàng</NavLink>
        </>
    );

    return (
        <header className="shop-header" data-scrolled={scrolled}>
            <div className="ls-container header-main">
                <Brand />
                <nav className="shop-nav" aria-label="Cửa hàng">{navLinks}</nav>
                {searchForm('shop-search')}

                <div className="header-actions">
                    <ThemeToggle className="desktop-theme-toggle" />
                    <button
                        type="button"
                        className="icon-btn mobile-only"
                        aria-label={mobileOpen ? 'Đóng menu' : 'Mở menu'}
                        aria-expanded={mobileOpen}
                        aria-controls="shop-mobile-nav"
                        onClick={() => setMobileOpen((v) => !v)}
                    >
                        <Icon name={mobileOpen ? 'close' : 'menu'} />
                    </button>

                    {isAuthenticated ? (
                        <div className="account-menu" ref={menuRef}>
                            <button
                                type="button"
                                className="icon-btn"
                                aria-haspopup="menu"
                                aria-expanded={menuOpen}
                                aria-label="Tài khoản"
                                onClick={() => setMenuOpen((v) => !v)}
                            >
                                <span className="avatar" style={{ width: 30, height: 30, borderRadius: 9, fontSize: 11, overflow: 'hidden' }}>
                                    {user?.avatarUrl ? (
                                        <img
                                            src={resolveAvatarUrl(user.avatarUrl)}
                                            alt={user.fullName || user.username}
                                            style={{ width: '100%', height: '100%', objectFit: 'cover' }}
                                        />
                                    ) : (
                                        initials(user?.fullName, user?.username)
                                    )}
                                </span>
                            </button>
                            {menuOpen && (
                                <div className="menu-pop" role="menu">
                                    <div className="menu-head">
                                        <strong style={{ display: 'block', fontSize: 13 }}>{user?.fullName || 'Khách hàng'}</strong>
                                        <small className="muted">{user?.username}</small>
                                    </div>
                                    <Link to="/profile" role="menuitem"><Icon name="user" />Hồ sơ của tôi</Link>
                                    <Link to="/orders" role="menuitem"><Icon name="orders" />Đơn hàng</Link>
                                    <Link to="/me/addresses" role="menuitem"><Icon name="home" />Sổ địa chỉ</Link>
                                    <Link to="/me/store-credit" role="menuitem"><Icon name="wallet" />StoreCredit</Link>
                                    <Link to="/me/loyalty" role="menuitem"><Icon name="tag" />Loyalty &amp; Coupon</Link>
                                    {isStaff && (
                                        <Link to={isAdmin ? ADMIN_HOME : STAFF_HOME} role="menuitem">
                                            <Icon name="grid" />{isAdmin ? 'Không gian quản trị' : 'Không gian nhân viên'}
                                        </Link>
                                    )}
                                    <button type="button" role="menuitem" onClick={() => void handleLogout()}>
                                        <Icon name="logout" />Đăng xuất
                                    </button>
                                </div>
                            )}
                        </div>
                    ) : (
                        <Link to="/login" state={{ from: location }} className="icon-btn" aria-label="Đăng nhập">
                            <Icon name="user" />
                        </Link>
                    )}

                    <Link to="/cart" className="icon-btn cart-link" aria-label={`Giỏ hàng${count ? `, ${count} sản phẩm` : ''}`}>
                        <Icon name="cart" />
                        {count > 0 && <span className="cart-count">{count > 99 ? '99+' : count}</span>}
                    </Link>
                </div>
            </div>

            <div className="ls-container mobile-search">
                {searchForm('')}
                <ThemeToggle />
            </div>
            <nav id="shop-mobile-nav" className={`mobile-nav ${mobileOpen ? 'open' : ''}`} aria-label="Cửa hàng">
                <div className="ls-container">
                    {navLinks}
                    {!isAuthenticated && <Link to="/login">Đăng nhập / Đăng ký</Link>}
                </div>
            </nav>
        </header>
    );
};
