import { ApiError, api, setUnauthorizedHandler, toApiError } from './client';
import { readToken, saveSession } from './session';

function mockFetch(status: number, body: unknown, contentType = 'application/problem+json') {
  const fn = vi.fn().mockResolvedValue(new Response(body === null ? null : JSON.stringify(body), {
    status, headers: { 'Content-Type': contentType },
  }));
  vi.stubGlobal('fetch', fn);
  return fn;
}

/** Aguarda a rejeição e devolve o ApiError (tipado). */
async function failure(p: Promise<unknown>): Promise<ApiError> {
  return p.then(() => { throw new Error('esperava falha'); }, (e: ApiError) => e);
}

afterEach(() => {
  vi.unstubAllGlobals();
  setUnauthorizedHandler(null);
});

describe('api client', () => {
  it('envia o token e devolve o JSON', async () => {
    saveSession('tok-123', 3600);
    const fetchFn = mockFetch(200, { ok: true }, 'application/json');
    await expect(api('/profile')).resolves.toEqual({ ok: true });
    const [url, init] = fetchFn.mock.calls[0] as [string, RequestInit];
    expect(url).toBe('/api/v1/profile');
    expect((init.headers as Record<string, string>).Authorization).toBe('Bearer tok-123');
  });

  it('converte ProblemDetail em ApiError com mensagem e erros de campo em português', async () => {
    mockFetch(400, { title: 'Dados inválidos', detail: 'Verifique os campos informados.', status: 400,
      errors: { email: 'e-mail inválido' } });
    const err = await failure(api('/auth/register', { method: 'POST', body: {}, auth: false }));
    expect(err).toBeInstanceOf(ApiError);
    expect(err.message).toBe('Verifique os campos informados.');
    expect(err.fieldErrors).toEqual({ email: 'e-mail inválido' });
  });

  it('401 em rota autenticada limpa a sessão e chama o logout automático', async () => {
    saveSession('expirado', 3600);
    const onUnauthorized = vi.fn();
    setUnauthorizedHandler(onUnauthorized);
    mockFetch(401, null);
    const err = await failure(api('/profile'));
    expect(err.status).toBe(401);
    expect(err.message).toBe('Sua sessão expirou. Entre novamente.');
    expect(onUnauthorized).toHaveBeenCalledOnce();
    expect(readToken()).toBeNull();
  });

  it('401 no login NÃO é logout: mostra a mensagem do backend', async () => {
    const onUnauthorized = vi.fn();
    setUnauthorizedHandler(onUnauthorized);
    mockFetch(401, { title: 'Não autorizado', detail: 'E-mail ou senha inválidos.' });
    const err = await failure(api('/auth/login', { method: 'POST', body: {}, auth: false }));
    expect(err.message).toBe('E-mail ou senha inválidos.');
    expect(onUnauthorized).not.toHaveBeenCalled();
  });

  it('falha de rede vira mensagem amigável', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')));
    const err = await failure(api('/profile'));
    expect(err.status).toBe(0);
    expect(err.message).toContain('Não foi possível conectar');
  });

  it('usa mensagem padrão quando o corpo não é ProblemDetail', () => {
    expect(toApiError(503, null).message).toContain('temporariamente indisponível');
    expect(toApiError(500, 'html').message).toContain('Erro inesperado');
    expect(toApiError(422, { detail: 'Arquivo inválido (linha 3)', line: 3 }).extras.line).toBe(3);
  });
});
