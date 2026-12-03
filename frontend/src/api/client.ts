import { clearSession, readToken } from './session';

/** Erro de API normalizado a partir de um ProblemDetail (RFC 9457 / 7807), com mensagem em português. */
export class ApiError extends Error {
  readonly status: number;
  readonly title: string;
  readonly fieldErrors: Record<string, string>;
  readonly extras: Record<string, unknown>;

  constructor(status: number, title: string, message: string, fieldErrors: Record<string, string> = {},
    extras: Record<string, unknown> = {}) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.title = title;
    this.fieldErrors = fieldErrors;
    this.extras = extras;
  }
}

const FALLBACK_MESSAGES: Record<number, string> = {
  0: 'Não foi possível conectar ao servidor. Verifique sua internet e tente de novo.',
  400: 'Alguns dados estão inválidos. Revise os campos destacados.',
  401: 'Sua sessão expirou. Entre novamente.',
  403: 'Você não tem permissão para esta ação.',
  404: 'Não encontramos o que você procurou.',
  409: 'Esta informação conflita com dados já existentes.',
  413: 'O arquivo é grande demais.',
  422: 'Não foi possível concluir: verifique as informações.',
  503: 'Serviço temporariamente indisponível. Tente novamente em alguns minutos.',
};

function fallback(status: number): string {
  return FALLBACK_MESSAGES[status] ?? (status >= 500
    ? 'Erro inesperado no servidor. Tente novamente em instantes.'
    : 'Não foi possível concluir a operação.');
}

let unauthorizedHandler: (() => void) | null = null;

/** Registrado pelo AuthProvider: chamado em qualquer 401 de rota autenticada (logout automático). */
export function setUnauthorizedHandler(handler: (() => void) | null): void {
  unauthorizedHandler = handler;
}

export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  body?: unknown;
  form?: FormData;
  /** false para login/cadastro: 401 ali é "senha errada", não "sessão expirada". */
  auth?: boolean;
  signal?: AbortSignal;
}

/** Rota relativa por padrão (Vite em dev e Nginx em produção encaminham /api ao backend). */
export const API_BASE: string = import.meta.env.VITE_API_BASE_URL || '/api/v1';

export async function api<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = 'GET', body, form, auth = true, signal } = options;
  const headers: Record<string, string> = { Accept: 'application/json, application/problem+json' };
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (auth) {
    const token = readToken();
    if (token) headers.Authorization = `Bearer ${token}`;
  }

  let response: Response;
  try {
    response = await fetch(`${API_BASE}${path}`, {
      method,
      headers,
      body: form ?? (body !== undefined ? JSON.stringify(body) : undefined),
      signal,
    });
  } catch (e) {
    if (e instanceof DOMException && e.name === 'AbortError') throw e;
    throw new ApiError(0, 'Sem conexão', fallback(0));
  }

  if (response.status === 401 && auth) {
    clearSession();
    unauthorizedHandler?.();
    throw new ApiError(401, 'Sessão expirada', fallback(401));
  }
  if (response.status === 204) {
    return undefined as T;
  }
  const text = await response.text();
  const data: unknown = text ? safeJson(text) : null;
  if (!response.ok) {
    throw toApiError(response.status, data);
  }
  return data as T;
}

function safeJson(text: string): unknown {
  try {
    return JSON.parse(text);
  } catch {
    return null;
  }
}

export function toApiError(status: number, data: unknown): ApiError {
  if (data && typeof data === 'object') {
    const { title, detail, errors, ...rest } = data as {
      title?: unknown; detail?: unknown; errors?: unknown; [k: string]: unknown;
    };
    const fieldErrors: Record<string, string> = {};
    if (errors && typeof errors === 'object') {
      for (const [field, msg] of Object.entries(errors as Record<string, unknown>)) {
        if (typeof msg === 'string') fieldErrors[field] = msg;
      }
    }
    const message = typeof detail === 'string' && detail.trim() ? detail : fallback(status);
    return new ApiError(status, typeof title === 'string' ? title : 'Erro', message, fieldErrors, rest);
  }
  return new ApiError(status, 'Erro', fallback(status));
}
