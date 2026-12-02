/**
 * Token JWT em memória + sessionStorage (sobrevive a F5, some ao fechar a aba). Nunca localStorage.
 */
const TOKEN_KEY = 'finpulse.token';
const EXPIRES_KEY = 'finpulse.expiresAt';

let memoryToken: string | null = null;

export function saveSession(token: string, expiresInSeconds: number): void {
  memoryToken = token;
  sessionStorage.setItem(TOKEN_KEY, token);
  sessionStorage.setItem(EXPIRES_KEY, String(Date.now() + expiresInSeconds * 1000));
}

export function readToken(): string | null {
  if (memoryToken) return memoryToken;
  const token = sessionStorage.getItem(TOKEN_KEY);
  const expiresAt = sessionStorage.getItem(EXPIRES_KEY);
  // Number() aqui é sobre um timestamp em ms, não um valor monetário.
  if (!token || !expiresAt || Date.now() >= Number(expiresAt)) {
    clearSession();
    return null;
  }
  memoryToken = token;
  return token;
}

export function expiresAt(): number | null {
  const raw = sessionStorage.getItem(EXPIRES_KEY);
  return raw ? Number(raw) : null;
}

export function clearSession(): void {
  memoryToken = null;
  sessionStorage.removeItem(TOKEN_KEY);
  sessionStorage.removeItem(EXPIRES_KEY);
}
