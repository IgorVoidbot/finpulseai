import { useQueryClient } from '@tanstack/react-query';
import { type ReactNode, useCallback, useEffect, useMemo, useState } from 'react';
import { setUnauthorizedHandler } from '../api/client';
import { authApi } from '../api/endpoints';
import { clearSession, expiresAt, readToken, saveSession } from '../api/session';
import { AuthContext, type AuthState } from './AuthContext';

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const [isAuthenticated, setAuthenticated] = useState(() => readToken() !== null);
  const [logoutReason, setLogoutReason] = useState<string | null>(null);

  const logout = useCallback((reason?: string) => {
    clearSession();
    queryClient.clear();
    setLogoutReason(reason ?? null);
    setAuthenticated(false);
  }, [queryClient]);

  // Logout automático em qualquer 401 de rota autenticada.
  useEffect(() => {
    setUnauthorizedHandler(() => logout('Sua sessão expirou. Entre novamente.'));
    return () => setUnauthorizedHandler(null);
  }, [logout]);

  // Logout ao atingir a expiração do token, mesmo sem nenhuma requisição.
  useEffect(() => {
    if (!isAuthenticated) return;
    const at = expiresAt();
    if (at === null) return;
    const id = window.setTimeout(() => logout('Sua sessão expirou. Entre novamente.'), Math.max(0, at - Date.now()));
    return () => window.clearTimeout(id);
  }, [isAuthenticated, logout]);

  const value = useMemo<AuthState>(() => ({
    isAuthenticated,
    logoutReason,
    login: async (email, password) => {
      const t = await authApi.login(email, password);
      saveSession(t.accessToken, t.expiresIn);
      setLogoutReason(null);
      setAuthenticated(true);
    },
    register: async (email, password) => {
      const t = await authApi.register(email, password);
      saveSession(t.accessToken, t.expiresIn);
      setLogoutReason(null);
      setAuthenticated(true);
    },
    logout,
  }), [isAuthenticated, logoutReason, logout]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
