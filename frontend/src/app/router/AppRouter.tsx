import { EmptyState, ToastProvider } from '@/components/ui';
import { ROLES } from '@/constants/roles';
import React, { useEffect } from 'react';
import { BrowserRouter, Navigate, Outlet, Route, Routes, useLocation } from 'react-router-dom';
import { AdminLayout } from '../../layouts/AdminLayout';
import { PublicLayout } from '../../layouts/PublicLayout';
import { StaffLayout } from '../../layouts/StaffLayout';
import { useAuth } from '../providers/AuthProvider';
import { CartProvider } from '../providers/CartProvider';
import { ProtectedRoute } from './ProtectedRoute';
import { RoleBasedRoute } from './RoleBasedRoute';
import { ADMIN_HOME, STAFF_HOME, toAdminWorkspacePath } from './workspacePaths';

// Catalog
import AdminBrandPage from '@/modules/catalog/pages/admin/AdminBrandPage';
import AdminCategoryPage from '@/modules/catalog/pages/admin/AdminCategoryPage';
import AdminProductPage from '@/modules/catalog/pages/admin/AdminProductPage';
import { HomeUser } from '@/modules/catalog/pages/user/HomeUser';
import ProductDetailPage from '@/modules/catalog/pages/user/ProductDetailPage';
import ProductListPage from '@/modules/catalog/pages/user/ProductListPage';

// Auth & User
import { LoginPage } from '@/modules/auth/pages/LoginPage';
import { OAuth2SuccessPage } from '@/modules/auth/pages/OAuth2SuccessPage';
import { RegisterPage } from '@/modules/auth/pages/RegisterPage';
import { AdminUserListPage } from '@/modules/user/pages/admin/AdminUserListPage';
import { LoyaltyPage } from '@/modules/user/pages/LoyaltyPage';
import { ProfilePage } from '@/modules/user/pages/ProfilePage';

// Payment
import { VnPayReturnPage } from '@/modules/payment/pages/user/VnPayReturnPage';

// AI
import { AIChatPage } from '@/modules/ai/pages/AIChatPage';
import { SmartFitPage } from '@/modules/ai/pages/SmartFitPage';

// Cart & Order
import { CartPage } from '@/modules/cart/pages/CartPage';
import { StaffOrderListPage } from '@/modules/order/pages/admin/StaffOrderListPage';
import { AdminRefundRequestsPage } from '@/modules/payment/pages/admin/AdminRefundRequestsPage';
import { StoreCreditPage } from '@/modules/payment/pages/user/StoreCreditPage';
import { CheckoutPage } from '@/modules/order/pages/checkout/CheckoutPage';
import { OrderDetailPage } from '@/modules/order/pages/user/OrderDetailPage';
import { OrderHistoryPage } from '@/modules/order/pages/user/OrderHistoryPage';

// Staff / Admin
import { OpsDashboardPage } from '@/modules/dashboard/pages/OpsDashboardPage';
import { InventoryPage } from '@/modules/inventory/pages/admin/InventoryPage';
import StockMovementHistoryPage from '@/modules/inventory/pages/admin/StockMovementHistoryPage';
import PurchaseOrderListPage from '@/modules/procurement/pages/staff/PurchaseOrderListPage';
import SupplierListPage from '@/modules/procurement/pages/staff/SupplierListPage';
import { PromotionRoutes } from '@/modules/promotion/routes/PromotionRoutes';
import { ProductReviewsPage, StaffReviewPage, WriteReviewPage } from '@/modules/review/routes/ReviewRoutes';

const ErrorPage: React.FC<{ kind: 'forbidden' | 'notFound' }> = ({ kind }) => (
  <div className="ls-container section">
    {kind === 'forbidden' ? (
      <EmptyState icon="lock" title="Không gian này cần quyền truy cập." copy="Tài khoản của bạn chưa có quyền vào khu vực này. Hãy quay lại cửa hàng hoặc đăng nhập bằng tài khoản khác." action={{ label: 'Về trang chủ', to: '/' }} />
    ) : (
      <EmptyState icon="search" title="Có vẻ bạn đang đi lạc." copy="Đường dẫn không còn tồn tại. Cùng quay lại khám phá những chiếc laptop phù hợp nhé." action={{ label: 'Về trang chủ', to: '/' }} />
    )}
  </div>
);

/** Cuộn lên đầu khi đổi trang (giữ nguyên khi chỉ đổi query như lọc/phân trang). */
const ScrollToTop: React.FC = () => {
  const { pathname } = useLocation();
  useEffect(() => {
    window.scrollTo(0, 0);
  }, [pathname]);
  return null;
};

/*
 * =========================================================================
 * [TẠI SAO THAY ĐỔI & BẢN CHẤT NGHIỆP VỤ - operationPages trong AppRouter]:
 * - Tại sao thay đổi: Đưa AdminProductPage và AdminBrandPage vào danh sách `operationPages`
 *   và đăng ký route `/admin/brands`.
 * - Giữ theo cách cũ: Staff không có đường dẫn `/staff/brands` hay `/staff/products` trong ca làm việc,
 *   chỉ Admin mới có route. Khi Staff bấm vào menu sản phẩm/thương hiệu sẽ bị điều hướng ra trang 404 hoặc STAFF_HOME.
 * - Xử lý theo cách mới được lợi gì:
 *   Cả Admin (tại `/admin/brands`, `/admin/products`) lẫn Staff (tại `/staff/brands`, `/staff/products`)
 *   đều có thể mở đúng màn hình quản trị phù hợp với phân quyền mới.
 * =========================================================================
 */
const operationPages = [
  { path: 'products', Page: AdminProductPage },
  { path: 'brands', Page: AdminBrandPage },
  { path: 'categories', Page: AdminCategoryPage },
  { path: 'inventory', Page: InventoryPage },
  { path: 'inventory/movements', Page: StockMovementHistoryPage },
  { path: 'procurement', Page: PurchaseOrderListPage },
  { path: 'suppliers', Page: SupplierListPage },
  { path: 'reviews', Page: StaffReviewPage },
];




const StaffWorkspaceEntry: React.FC = () => {
  const { user } = useAuth();
  const { pathname, search, hash } = useLocation();

  if (user?.roles.includes(ROLES.ADMIN)) {
    return <Navigate to={{ pathname: toAdminWorkspacePath(pathname), search, hash }} replace />;
  }
  return <Outlet />;
};

export const AppRouter: React.FC = () => (
  <BrowserRouter>
    <ToastProvider>
      <CartProvider>
        <ScrollToTop />
        <Routes>
          {/* Khu mua hàng: Header + Footer */}
          <Route element={<PublicLayout />}>
            <Route path="/" element={<HomeUser />} />
            <Route path="/products" element={<ProductListPage />} />
            <Route path="/products/:productId" element={<ProductDetailPage />} />
            <Route path="/products/:productId/reviews" element={<ProductReviewsPage />} />
            <Route path="/promotions" element={<Navigate to="/products?sortPriceDirection=asc&offer=1" replace />} />
            <Route path="/login" element={<LoginPage />} />
            <Route path="/auth/oauth2/success" element={<OAuth2SuccessPage />} />
            <Route path="/register" element={<RegisterPage />} />
            <Route path="/ai-assistant" element={<AIChatPage />} />
            <Route path="/smartfit" element={<SmartFitPage />} />
            <Route path="/payment/vnpay-return" element={<VnPayReturnPage />} />
            <Route path="/vnpay/return" element={<VnPayReturnPage />} />
            <Route path="/403" element={<ErrorPage kind="forbidden" />} />

            <Route element={<ProtectedRoute />}>
              <Route path="/profile" element={<ProfilePage />} />
              <Route path="/me/addresses" element={<ProfilePage />} />
              <Route path="/me/loyalty" element={<LoyaltyPage />} />
              <Route path="/me/store-credit" element={<StoreCreditPage />} />
              <Route path="/cart" element={<CartPage />} />
              <Route path="/checkout" element={<CheckoutPage />} />
              <Route path="/orders" element={<OrderHistoryPage />} />
              <Route path="/orders/:orderId" element={<OrderDetailPage />} />
              <Route path="/me/order-items/:orderItemId/review" element={<WriteReviewPage />} />
            </Route>

            <Route path="*" element={<ErrorPage kind="notFound" />} />
          </Route>

          {/* Cho phép Admin mở bookmark Staff cũ rồi chuyển đến trang Admin tương ứng. */}
          <Route element={<RoleBasedRoute allowedRoles={[ROLES.STAFF, ROLES.ADMIN]} />}>
            <Route path="/staff" element={<StaffWorkspaceEntry />}>
              <Route element={<StaffLayout />}>
                <Route index element={<Navigate to={STAFF_HOME} replace />} />
                <Route path="dashboard" element={<OpsDashboardPage workspace="staff" />} />
                <Route path="orders" element={<StaffOrderListPage />} />
                <Route path="orders/:orderId" element={<StaffOrderListPage />} />
                {operationPages.map(({ path, Page }) => <Route key={path} path={path} element={<Page />} />)}
                <Route path="*" element={<Navigate to={STAFF_HOME} replace />} />
              </Route>
            </Route>
          </Route>

          {/* Admin only */}
          <Route element={<RoleBasedRoute allowedRoles={[ROLES.ADMIN]} />}>
            <Route path="/admin" element={<AdminLayout />}>
              <Route index element={<Navigate to={ADMIN_HOME} replace />} />
              <Route path="dashboard" element={<OpsDashboardPage workspace="admin" />} />
              <Route path="orders" element={<StaffOrderListPage canReviewReturns />} />
              <Route path="orders/:orderId" element={<StaffOrderListPage canReviewReturns />} />
              <Route path="promotions/*" element={<PromotionRoutes />} />
              <Route path="users" element={<AdminUserListPage />} />
              <Route path="refund-requests" element={<AdminRefundRequestsPage />} />
              {operationPages.map(({ path, Page }) => <Route key={path} path={path} element={<Page />} />)}
              <Route path="*" element={<Navigate to={ADMIN_HOME} replace />} />
            </Route>
          </Route>
        </Routes>
      </CartProvider>
    </ToastProvider>
  </BrowserRouter>
);
