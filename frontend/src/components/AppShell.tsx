import { Home, ListOrdered, LogOut } from 'lucide-react';
import { NavLink, Outlet } from 'react-router';
import { useAuth } from '../auth/AuthContext';

const nav = [
  { to: '/', label: 'Início', Icon: Home, end: true },
  { to: '/transacoes', label: 'Transações', Icon: ListOrdered, end: false },
];

/** Layout mobile-first: barra inferior no celular, cabeçalho com navegação no desktop. */
export function AppShell() {
  const { logout } = useAuth();
  return (
    <div className="min-h-dvh pb-20 sm:pb-0">
      <header className="sticky top-0 z-10 border-b border-slate-200 bg-white/90 backdrop-blur">
        <div className="mx-auto flex h-14 max-w-5xl items-center justify-between px-4">
          <span className="font-bold text-brand-700">FinPulse</span>
          <nav aria-label="Principal" className="hidden gap-1 sm:flex">
            {nav.map(({ to, label, end }) => (
              <NavLink key={to} to={to} end={end} className={({ isActive }) =>
                `rounded-lg px-3 py-2 text-sm font-medium ${isActive ? 'bg-brand-50 text-brand-700' : 'text-slate-600 hover:bg-slate-100'}`}>
                {label}
              </NavLink>
            ))}
          </nav>
          <button type="button" onClick={() => logout()} className="inline-flex min-h-11 items-center gap-1 rounded-lg px-2 text-sm text-slate-600 hover:bg-slate-100">
            <LogOut className="size-4" aria-hidden /> Sair
          </button>
        </div>
      </header>
      <main className="mx-auto max-w-5xl px-4 py-5">
        <Outlet />
      </main>
      <nav aria-label="Principal" className="fixed inset-x-0 bottom-0 z-10 border-t border-slate-200 bg-white pb-[env(safe-area-inset-bottom)] sm:hidden">
        <ul className="grid grid-cols-2">
          {nav.map(({ to, label, Icon, end }) => (
            <li key={to}>
              <NavLink to={to} end={end} className={({ isActive }) =>
                `flex min-h-14 flex-col items-center justify-center gap-0.5 text-xs font-medium ${isActive ? 'text-brand-700' : 'text-slate-500'}`}>
                <Icon className="size-5" aria-hidden /> {label}
              </NavLink>
            </li>
          ))}
        </ul>
      </nav>
    </div>
  );
}
