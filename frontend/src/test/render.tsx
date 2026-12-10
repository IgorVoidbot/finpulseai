import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render } from '@testing-library/react';
import type { ReactElement } from 'react';
import { MemoryRouter } from 'react-router';
import { AuthProvider } from '../auth/AuthProvider';

/** Renderiza com QueryClient isolado (sem retry), AuthProvider e roteador em memória. */
export function renderWithProviders(ui: ReactElement, { route = '/' }: { route?: string } = {}) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
  return {
    queryClient,
    ...render(
      <QueryClientProvider client={queryClient}>
        <AuthProvider>
          <MemoryRouter initialEntries={[route]}>{ui}</MemoryRouter>
        </AuthProvider>
      </QueryClientProvider>,
    ),
  };
}

type StubResponse = { status?: number; body?: unknown };

/** Stub de fetch que responde por "MÉTODO caminho" (ex.: "GET /api/v1/profile"). A função pode devolver uma Promise
 * (para atrasar a resposta de propósito). */
export function stubApi(routes: Record<string, StubResponse | ((init: RequestInit) => StubResponse | Promise<StubResponse>)>) {
  const fn = vi.fn(async (url: string, init: RequestInit = {}) => {
    const path = url.split('?')[0];
    const key = `${init.method ?? 'GET'} ${path}`;
    const entry = routes[key];
    if (!entry) return new Response(JSON.stringify({ detail: `rota não mockada: ${key}` }), { status: 500 });
    const { status = 200, body } = typeof entry === 'function' ? await entry(init) : entry;
    return new Response(body === undefined ? null : JSON.stringify(body), {
      status, headers: { 'Content-Type': status >= 400 ? 'application/problem+json' : 'application/json' },
    });
  });
  vi.stubGlobal('fetch', fn);
  return fn;
}
