import { CalendarCheck, Home, ListOrdered, LogOut, Settings } from 'lucide-react';
import { NavLink, Outlet } from 'react-router';
import { useAuth } from '../auth/AuthContext';
import { Brand } from './ui/Brand';

const NAV_ITEMS = [
  { to: '/', label: 'Início', Icon: Home, end: true },
  { to: '/transacoes', label: 'Transações', Icon: ListOrdered, end: false },
  { to: '/contas-fixas', label: 'Contas fixas', Icon: CalendarCheck, end: false },
  { to: '/configuracoes', label: 'Configurações', Icon: Settings, end: false },
] as const;

/** Layout: barra superior de vidro no desktop e barra de abas inferior no celular. */
export function AppShell() {
  const { logout } = useAuth();
  return (
    <div className="min-h-dvh pb-24 sm:pb-0">
      <header className="sticky top-0 z-20 border-b border-white/[0.08] bg-ink-950/80 backdrop-blur-xl">
        <div className="mx-auto flex h-16 max-w-6xl items-center justify-between gap-4 px-4">
          <NavLink to="/" aria-label="FinPulse, início" className="rounded-xl"><Brand /></NavLink>
          <nav aria-label="Principal" className="hidden items-center gap-1 rounded-2xl border border-white/[0.06]
            bg-white/[0.02] p-1 md:flex">
            {NAV_ITEMS.map(({ to, label, Icon, end }) => (
              <NavLink key={to} to={to} end={end} className={({ isActive }) =>
                `inline-flex items-center gap-2 rounded-xl px-3.5 py-2 text-sm font-medium transition-all duration-200 ${isActive
                  ? 'bg-emerald-400/10 text-emerald-200 shadow-[0_0_20px_-4px_rgba(16,185,129,0.55)] ring-1 ring-emerald-400/30'
                  : 'text-slate-400 hover:bg-white/[0.05] hover:text-slate-100'}`}>
                <Icon className="size-4" aria-hidden /> {label}
              </NavLink>
            ))}
          </nav>
          <button type="button" onClick={() => logout()}
            className="inline-flex min-h-11 items-center gap-2 rounded-xl px-3 text-sm font-medium text-slate-400
              transition-colors hover:bg-white/[0.05] hover:text-slate-100">
            <LogOut className="size-4" aria-hidden /> Sair
          </button>
        </div>
      </header>

      <main className="mx-auto max-w-6xl px-4 py-6 sm:py-8">
        <Outlet />
      </main>

      <nav aria-label="Principal" className="fixed inset-x-0 bottom-0 z-20 border-t border-white/[0.08] bg-ink-950/90
        pb-[env(safe-area-inset-bottom)] backdrop-blur-xl md:hidden">
        <ul className="grid grid-cols-4">
          {NAV_ITEMS.map(({ to, label, Icon, end }) => (
            <li key={to}>
              <NavLink to={to} end={end} className={({ isActive }) =>
                `flex min-h-16 flex-col items-center justify-center gap-1 text-[11px] font-medium transition-colors ${isActive
                  ? 'text-emerald-300' : 'text-slate-400 hover:text-slate-200'}`}>
                {({ isActive }) => (
                  <>
                    <span className={`inline-flex h-7 w-12 items-center justify-center rounded-full transition-all ${isActive
                      ? 'bg-emerald-400/15 shadow-[0_0_16px_-2px_rgba(16,185,129,0.6)]' : ''}`}>
                      <Icon className="size-5" aria-hidden />
                    </span>
                    {label}
                  </>
                )}
              </NavLink>
            </li>
          ))}
        </ul>
      </nav>
    </div>
  );
}
