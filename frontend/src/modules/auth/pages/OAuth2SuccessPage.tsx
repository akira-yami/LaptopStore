import { useAuth } from '@/app/providers/AuthProvider';
import { getLoginDestination } from '@/app/router/workspacePaths';
import { Spinner, useToast } from '@/components/ui';
import React, { useEffect, useRef } from 'react';
import { useNavigate } from 'react-router-dom';
import { authApi } from '../api/authApi';

export const OAuth2SuccessPage: React.FC = () => {
  const navigate = useNavigate();
  const toast = useToast();
  const { user, isAuthenticated, isLoading } = useAuth();
  const handledRef = useRef(false);

  useEffect(() => {
    if (isLoading || handledRef.current) return;
    handledRef.current = true;

    if (!isAuthenticated || !user) {
      authApi.clearOAuth2ReturnTo();
      navigate('/login?oauth2Error=true&reason=session_not_established', { replace: true });
      return;
    }

    const returnTo = authApi.consumeOAuth2ReturnTo();
    toast('Đăng nhập bằng Google thành công!');
    navigate(returnTo ?? getLoginDestination(user.roles), { replace: true });
  }, [isLoading, isAuthenticated, user, navigate, toast]);

  return (
    <div className="ls-container section" style={{ display: 'flex', justifyContent: 'center', alignItems: 'center', minHeight: '60vh' }}>
      <Spinner label="Đang hoàn tất đăng nhập Google..." />
    </div>
  );
};
