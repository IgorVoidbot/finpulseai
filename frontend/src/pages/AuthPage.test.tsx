import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router';
import { renderWithProviders, stubApi } from '../test/render';
import { AuthPage } from './AuthPage';

afterEach(() => vi.unstubAllGlobals());

function setup(route = '/entrar') {
  return renderWithProviders(
    <Routes>
      <Route path="/entrar" element={<AuthPage mode="login" />} />
      <Route path="/cadastro" element={<AuthPage mode="register" />} />
      <Route path="/" element={<p>Painel</p>} />
    </Routes>,
    { route },
  );
}

describe('AuthPage', () => {
  it('faz login e vai para o painel', async () => {
    stubApi({ 'POST /api/v1/auth/login': { body: { accessToken: 't', tokenType: 'Bearer', expiresIn: 3600 } } });
    setup();
    await userEvent.type(screen.getByLabelText('E-mail'), 'eu@exemplo.com');
    await userEvent.type(screen.getByLabelText('Senha'), 'senha-forte-1');
    await userEvent.click(screen.getByRole('button', { name: 'Entrar' }));
    expect(await screen.findByText('Painel')).toBeInTheDocument();
    expect(sessionStorage.getItem('finpulse.token')).toBe('t');
  });

  it('mostra a mensagem do ProblemDetail em caso de senha errada', async () => {
    stubApi({ 'POST /api/v1/auth/login': { status: 401, body: { title: 'Não autorizado', detail: 'E-mail ou senha inválidos.' } } });
    setup();
    await userEvent.type(screen.getByLabelText('E-mail'), 'eu@exemplo.com');
    await userEvent.type(screen.getByLabelText('Senha'), 'errada-123');
    await userEvent.click(screen.getByRole('button', { name: 'Entrar' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('E-mail ou senha inválidos.');
  });

  it('exibe erros por campo no cadastro', async () => {
    stubApi({ 'POST /api/v1/auth/register': { status: 400, body: { detail: 'Verifique os campos informados.',
      errors: { password: 'a senha deve ter entre 8 e 72 caracteres' } } } });
    setup('/cadastro');
    await userEvent.type(screen.getByLabelText('E-mail'), 'eu@exemplo.com');
    await userEvent.type(screen.getByLabelText('Senha'), '123');
    await userEvent.click(screen.getByRole('button', { name: 'Criar conta' }));
    expect(await screen.findByText('a senha deve ter entre 8 e 72 caracteres')).toBeInTheDocument();
    expect(screen.getByLabelText('Senha')).toHaveAttribute('aria-invalid', 'true');
  });
});
