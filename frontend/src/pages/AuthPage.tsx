import { type FormEvent, useState } from 'react';
import { Link, Navigate } from 'react-router';
import { ApiError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { Alert } from '../components/ui/Alert';
import { Button } from '../components/ui/Button';
import { TextField } from '../components/ui/TextField';

export function AuthPage({ mode }: { mode: 'login' | 'register' }) {
  const { isAuthenticated, login, register, logoutReason } = useAuth();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [loading, setLoading] = useState(false);

  if (isAuthenticated) return <Navigate to="/" replace />;

  const isLogin = mode === 'login';

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    setFieldErrors({});
    setLoading(true);
    try {
      await (isLogin ? login(email, password) : register(email, password));
    } catch (err) {
      if (err instanceof ApiError) {
        setError(err.message);
        setFieldErrors(err.fieldErrors);
      } else {
        setError('Não foi possível concluir. Tente novamente.');
      }
    } finally {
      setLoading(false);
    }
  }

  return (
    <main className="mx-auto flex min-h-dvh max-w-sm flex-col justify-center px-5 py-10">
      <p className="text-sm font-semibold tracking-wide text-brand-700">FinPulse</p>
      <h1 className="mt-1 text-2xl font-bold text-slate-900">
        {isLogin ? 'Entrar' : 'Criar sua conta'}
      </h1>
      <p className="mt-1 text-sm text-slate-600">
        Descubra quanto você pode investir hoje sem apertar o mês.
      </p>

      <form onSubmit={onSubmit} className="mt-6 space-y-4" noValidate>
        {logoutReason && isLogin && <Alert tone="info">{logoutReason}</Alert>}
        {error && <Alert tone="danger">{error}</Alert>}
        <TextField label="E-mail" type="email" autoComplete="email" inputMode="email" required value={email}
          onChange={(e) => setEmail(e.target.value)} error={fieldErrors.email} />
        <TextField label="Senha" type="password" required minLength={8} value={password}
          autoComplete={isLogin ? 'current-password' : 'new-password'}
          hint={isLogin ? undefined : 'Mínimo de 8 caracteres.'}
          onChange={(e) => setPassword(e.target.value)} error={fieldErrors.password} />
        <Button type="submit" block loading={loading}>{isLogin ? 'Entrar' : 'Criar conta'}</Button>
      </form>

      <p className="mt-6 text-center text-sm text-slate-600">
        {isLogin ? 'Ainda não tem conta? ' : 'Já tem conta? '}
        <Link className="font-semibold text-brand-700 underline-offset-2 hover:underline"
          to={isLogin ? '/cadastro' : '/entrar'}>
          {isLogin ? 'Cadastre-se' : 'Entrar'}
        </Link>
      </p>
    </main>
  );
}
