import { createContext, useContext } from 'react';

export interface AuthState {
  isAuthenticated: boolean;
  /** Mensagem exibida no login após logout automático (ex.: sessão expirada). */
  logoutReason: string | null;
  login: (email: string, password: string) => Promise<void>;
  register: (email: string, password: string) => Promise<void>;
  logout: (reason?: string) => void;
}

export const AuthContext = createContext<AuthState | null>(null);

export function useAuth(): AuthState {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth fora do AuthProvider');
  return ctx;
}
