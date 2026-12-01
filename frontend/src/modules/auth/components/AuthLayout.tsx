import React from 'react';
import { Link } from 'react-router-dom';
import { Icon } from '@/components/ui';

interface AuthLayoutProps {
  title: string;
  subtitle: string;
  error?: string | null;
  children: React.ReactNode;
  footer: React.ReactNode;
  variant?: 'login' | 'register';
}

/** Bố cục đăng nhập/đăng ký theo design (.auth-layout): câu chuyện thương hiệu + biểu mẫu. */
export const AuthLayout: React.FC<AuthLayoutProps> = ({
  title,
  subtitle,
  error,
  children,
  footer,
  variant = 'login',
}) => (
  <div className="ls-container section auth-section">
    <div className="auth-layout">
      {variant === 'register' ? (
        <div className="auth-register-story">
          <div className="auth-register-story__top">
            <span className="auth-register-story__brand">LaptopStore<span>.</span></span>
            <span className="auth-register-story__label">DÀNH CHO BẠN</span>
          </div>
          <div className="auth-register-story__content">
            <span className="auth-register-story__accent" aria-hidden="true" />
            <h2>Chiếc laptop phù hợp.<br />Khởi đầu của bạn.</h2>
            <p>Từ công việc đến những ý tưởng mới, tìm người bạn đồng hành tại LaptopStore.</p>
          </div>
          <div className="auth-register-story__footer">
            <span>KHÁM PHÁ THEO CÁCH CỦA BẠN</span>
            <Icon name="arrow-left" />
          </div>
        </div>
      ) : (
        <div className="auth-login-story">
          <div className="auth-login-story__glow" aria-hidden="true" />
          <div className="auth-login-story__top">
            <span className="auth-register-story__brand">LaptopStore<span>.</span></span>
            <span className="auth-register-story__label">CÔNG NGHỆ CHO ĐIỀU BẠN MUỐN</span>
          </div>
          <div className="auth-login-story__content">
            <span className="auth-register-story__accent" aria-hidden="true" />
            <h2>Một chiếc laptop.<br />Ngàn điều có thể.</h2>
            <p>Học điều mới. Tạo điều hay. Bắt đầu hành trình cùng LaptopStore.</p>
          </div>
          <div className="auth-login-story__pillars">
            <div className="auth-login-story__pillar">
              <Icon name="shield" />
              <span>Chính hãng 100%</span>
            </div>
            <div className="auth-login-story__pillar">
              <Icon name="sparkles" />
              <span>Tư vấn AI SmartFit</span>
            </div>
            <div className="auth-login-story__pillar">
              <Icon name="truck" />
              <span>Bảo hành tận tâm</span>
            </div>
          </div>
        </div>
      )}

      <div className="auth-form auth-form-card">
        <div className="auth-form__head">
          <h1>{title}</h1>
          <p>{subtitle}</p>
        </div>
        {error && (
          <div className="notice red" role="alert" style={{ marginBottom: 18 }}>
            <Icon name="alert" />
            <div>{error}</div>
          </div>
        )}
        {children}
        <div className="auth-form__footer">
          <p className="small muted">{footer}</p>
          <Link to="/" className="text-btn small auth-back-link">
            <Icon name="arrow-left" /> Quay về cửa hàng
          </Link>
        </div>
      </div>
    </div>
  </div>
);
