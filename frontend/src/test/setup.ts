import '@testing-library/jest-dom/vitest';
import { cleanup } from '@testing-library/react';
import { afterEach } from 'vitest';
import { clearSession } from '../api/session';

afterEach(() => {
  cleanup();
  clearSession(); // limpa também o token em memória
  sessionStorage.clear();
});
