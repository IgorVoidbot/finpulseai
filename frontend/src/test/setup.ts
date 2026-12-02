import '@testing-library/jest-dom/vitest';
import { cleanup } from '@testing-library/react';
import { afterEach } from 'vitest';
import { clearSession } from '../api/session';

afterEach(() => {
  cleanup();
  clearSession(); // limpa também o token em memória
  sessionStorage.clear();
});

// jsdom não implementa ResizeObserver (usado pelo ResponsiveContainer do Recharts).
class ResizeObserverStub {
  observe() {}
  unobserve() {}
  disconnect() {}
}
globalThis.ResizeObserver ??= ResizeObserverStub as unknown as typeof ResizeObserver;
