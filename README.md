# FinPulse AI

Inteligência de fluxo de caixa pessoal. A pergunta que orienta o produto é: **quanto dinheiro posso guardar hoje sem comprometer minhas necessidades financeiras futuras?** Hoje ele responde só um pedaço dela: **o horizonte até o próximo salário estimado.**

O núcleo é o **Saldo Livre Real**: quanto do saldo da conta corrente pode sair sem comprometer as faturas, as contas fixas e os gastos essenciais **conhecidos pelo sistema até o próximo salário estimado** (o dia do perfil, antecipado pelo calendário bancário nacional). É calculado por um motor determinístico. Ele **não** considera necessidades depois desse horizonte nem compromissos que o sistema desconhece. A partir dessa sobra, o app monta um **plano educacional** (reserva de emergência primeiro, diversificação depois) explicado em linguagem simples.

> **Estágio (2026-12-03):** MVP avançado, em transição para confiabilidade operacional e validação de produto. **Não está pronto para dados financeiros reais nem para exposição externa:** há defeitos de integridade conhecidos (P0 no `RISKS.md`) que podem deixar o Saldo Livre otimista ou perder ajustes de saldo, e a correção deles é a Sprint 7. Sem usuários externos e sem validação de mercado. Os motivos pelos quais as pessoas não investem, o público-alvo, as faixas de sobra e qualquer potencial comercial são **hipóteses** (`PRD.md` §1).

### O que existe e o que está planejado

| Implementado, com testes automatizados (Sprints 1 a 6). Não equivale a integridade nem conformidade comprovadas | Planejado (Sprints 7 a 11, `TASKS.md`), ainda **não** existe |
| :--- | :--- |
| Saldo Livre Real com calendário bancário, faturas, contas fixas, essenciais e margem | Referência temporal e origem do saldo, registro de ajustes, identidade e moeda do OFX, idempotência, conciliação entre fontes (Sprint 7) |
| Alocador Risco-Primeiro (R0–R5) e simulador de microaportes. Existem no código, mas **não estão autorizados para exposição externa** sem parecer jurídico (`PRD.md` §12.4) | Financial Confidence Engine: HIGH / LIMITED / INSUFFICIENT com motivos, e Saldo Livre "indeterminado" em vez de um número quando faltam dados (Sprint 7) |
| Importação CSV/OFX com dedup, categorização por regras com aprendizado, lançamento manual | CI, varredura de dependências, CSP, limite de tentativas, reautenticação, backups com restauração testada, monitoramento (Sprint 8) |
| Indicadores BCB e cotações Brapi com cache e fallback | Protótipo de validação do Quick Scan; implementação só se o protótipo mostrar valor. Modo demonstração (Sprint 9) |
| Explicação por templates; LLM opcional atrás de guardrail (desligado por padrão) | Beta privado (~20 pessoas) e decisão estratégica por evidência (Sprints 10 e 11) |
| JWT, isolamento por usuário, `DELETE /me` (LGPD), logs configurados para não registrar dados pessoais (verificados pelo `LogPrivacyIT` nos fluxos que ele cobre), Docker Compose | Sem compromisso de data: Open Finance, app nativo, integração com corretora e outros itens congelados (PRD §0.4) |

> **Aviso educacional (CVM):** conteúdo educacional. Não é recomendação de investimento. Avalie com um profissional certificado. O plano é apresentado por **classe de ativo**; os tickers aparecem só como exemplos ilustrativos da classe. O app não executa ordens, não custodia recursos e não promete rentabilidade (Resoluções CVM 19 e 20; `PRD.md` §8). O aviso não substitui avaliação jurídica: o enquadramento regulatório ainda não foi avaliado por especialista (`PRD.md` §8.1), e nada aqui declara conformidade.

| Documento | Para quê |
| :--- | :--- |
| [`PRD.md`](PRD.md) | O quê e por quê: missão, estratégia e escopo (§0), especificação dos motores, invariantes, requisitos de confiabilidade, portões de fase, registro de decisões |
| [`TASKS.md`](TASKS.md) | Checklist de sprints, critérios de aceitação e backlog priorizado |
| [`PROGRESS.md`](PROGRESS.md) | Onde a última sessão parou (handoff entre agentes) e evidências |
| [`RISKS.md`](RISKS.md) | Registro de riscos técnicos, operacionais, comerciais e regulatórios (P0 a P3) |
| [`AGENTS.md`](AGENTS.md) | Regras, protocolo de execução e critérios de GO/NO-GO para agentes de IA (Claude Code, Codex) |
| [`agents/`](agents/) | Papéis especializados (backend, motores, frontend, IA, QA, revisor) |

## Arquitetura

**Princípio central:** todo número exibido vem de um motor determinístico, testado e auditável. A IA (opcional) só reescreve a explicação de números já calculados, e um guardrail descarta qualquer resposta com número, ticker ou promessa que não estejam no plano.

| # | Módulo | Pacote | O que faz |
| :--- | :--- | :--- | :--- |
| 1 | Motor de Saldo Livre Real | `engine/cashflow` | `max(0, S − (F + C + V + B))`: saldo da conta corrente menos faturas que vencem até o salário, contas fixas pendentes, gastos essenciais projetados (média diária × dias até o salário, com calendário bancário) e margem de segurança |
| 2 | Alocador Risco-Primeiro | `engine/allocation` | Regras R0–R5: valor mínimo, reserva antes de tudo, diversificação por classe, teto setorial na carteira, cotas inteiras ("cabe no bolso") e no máximo 3 ativos. Escolhe por setor e prioridade, **nunca pelo preço** |
| 3 | Simulador Honesto | `engine/projection` | 1, 3 e 5 anos: renda fixa líquida de IR (tabela regressiva por aporte), poupança, dinheiro parado e renda variável em 3 cenários (incluindo queda real), nominal e real |
| 4 | Ponte Determinística → Linguagem | `explain` | Explicação por templates; reescrita opcional por LLM (DeepSeek ou outra API OpenAI-compatible) atrás de `OutputGuardrail`, com fallback silencioso para o template |

Os motores são Java puro (sem Spring, JPA ou I/O) e trabalham só com `BigDecimal`. Na API, dinheiro trafega como string decimal.

```text
navegador ──► frontend (Nginx :8080) ──┬─► SPA React (arquivos estáticos)
                                       └─► /api/ ──► backend (Spring Boot :8080, rede interna) ──► PostgreSQL 17
                                                         └─► BCB SGS (Selic/CDI/IPCA) · Brapi (cotações) · LLM opcional
```

| Camada | Tecnologia |
| :--- | :--- |
| Backend | Java 25, Spring Boot 4.2 (Web MVC, Security com JWT HS256, Data JPA, Flyway), Caffeine, Spring AI (opcional) |
| Banco | PostgreSQL 17 |
| Frontend | React 19, TypeScript strict, Vite, Tailwind CSS 4, TanStack Query, Recharts |
| Testes | JUnit 5, AssertJ, Testcontainers, WireMock, Vitest + Testing Library |

## Subindo com Docker (recomendado)

Requisito: Docker com Compose v2.

```bash
cp .env.example .env
# Edite o .env. Obrigatórios:
#   POSTGRES_PASSWORD   → openssl rand -base64 24
#   JWT_SECRET          → openssl rand -base64 48
# Recomendado: BRAPI_TOKEN (chave gratuita em https://brapi.dev)

docker compose up --build -d
docker compose ps            # aguarde postgres, backend e frontend "healthy"
```

O app fica em **http://localhost:8080** (ou na `FRONTEND_PORT`).

> **Em produção, TLS é obrigatório:** login, senha e token trafegam nas requisições. Ponha um proxy com HTTPS (Caddy, Traefik) na frente e mantenha `FRONTEND_BIND=127.0.0.1` (o padrão) para que a porta do app não fique aberta em HTTP puro. O Docker publica portas por fora do ufw. Para acessar de outro aparelho na rede local, use `FRONTEND_BIND=0.0.0.0` de propósito, sabendo que em HTTP puro a senha trafega sem criptografia.
>
> **Atualizando de uma versão anterior a 08/12/2026:** o `.env` copiado do `.env.example` antigo traz `FRONTEND_BIND=0.0.0.0`, que vale mais que o novo padrão. Troque por `127.0.0.1` ou apague a linha e confira com `docker compose ps` (a coluna PORTS deve mostrar `127.0.0.1:...`).

| Serviço | Imagem | Exposição | Memória máx. |
| :--- | :--- | :--- | :--- |
| `frontend` | Nginx sem root (multi-stage: Node 22 → `nginx-unprivileged`) | `FRONTEND_BIND:FRONTEND_PORT` (padrão `127.0.0.1:8080`) | 128 MB |
| `backend` | JRE 25 Alpine sem root (multi-stage: JDK + Maven Wrapper → JRE) | só na rede interna | 1 GB (heap 70%) |
| `postgres` | `postgres:17-alpine` com volume `pgdata` | só `127.0.0.1:POSTGRES_PORT` | 512 MB |

O total (~1,7 GB) cabe numa VPS de 2 a 4 GB. A ordem de subida segue os healthchecks: o backend espera o Postgres responder, e o frontend espera o `/actuator/health` do backend dar `UP`.

- **Mesma origem:** o Nginx serve a SPA (com fallback para `index.html`) e encaminha `/api/` ao backend com timeout de 30 s e headers `X-Forwarded-*`. Assim não há CORS em produção.
  - A exceção é `/api/v1/plan/today`, com timeout de 120 s, porque ele cota os ativos na Brapi um a um.
- **Atrás de um proxy com TLS** (Caddy, Traefik) na mesma máquina, aponte-o para a `FRONTEND_PORT`. Com o proxy em outro host, use em `FRONTEND_BIND` o IP da interface privada, não `0.0.0.0`. O `X-Forwarded-Proto` dele é preservado.
- **Logs do Nginx** registram só o prefixo do IP (último octeto zerado), o método, o caminho (sem query string), o status e o tempo. Nunca registram tokens.
- **Rotação de logs:** todos os serviços guardam no máximo 3 arquivos de 10 MB.

```bash
docker compose logs -f backend      # logs (sem dados pessoais)
docker compose down                 # para (os dados ficam no volume pgdata)
docker compose down -v              # para e APAGA o banco
```

As imagens não rodam os testes (eles precisam de Docker para o Testcontainers): rode a suíte antes do build.

## Desenvolvimento local

Requisitos: JDK 25, Node 22+ e Docker. O Maven não precisa estar instalado: use o wrapper `./mvnw`.

```bash
docker compose up -d postgres       # só o banco, em 127.0.0.1:POSTGRES_PORT
cd backend && ./mvnw spring-boot:run   # API em :8080 (lê ../.env; DB_URL precisa usar a POSTGRES_PORT)
cd frontend && npm install && npm run dev   # http://localhost:5173, com proxy /api → :8080
```

- No `.env`, a `DB_PASSWORD` precisa ser igual à `POSTGRES_PASSWORD`, e a porta da `DB_URL` igual à `POSTGRES_PORT`.
- A `POSTGRES_PASSWORD` só vale quando o volume é criado. Trocá-la depois não muda a senha do banco: use `ALTER USER` ou recrie o volume com `docker compose down -v`, o que apaga os dados.
- Com o backend em outra porta ou host: `VITE_BACKEND_URL=http://host:porta npm run dev`.
- Sem compose, `cd backend && ./mvnw spring-boot:test-run` sobe a API com um Postgres descartável (Testcontainers). Esse modo **não** usa o perfil `test`: se o `.env` ligar a IA, ela é chamada de verdade.

## Variáveis de ambiente

Todas estão documentadas em [`.env.example`](.env.example).

| Variável | Padrão | Para quê |
| :--- | :--- | :--- |
| `POSTGRES_DB` / `POSTGRES_USER` / `POSTGRES_PASSWORD` | `finpulse` / `finpulse` / — | Banco. A senha é obrigatória |
| `POSTGRES_PORT` | `5432` | Porta do banco no host (só em 127.0.0.1) |
| `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` | — | Só para o backend fora do Docker (no compose são derivadas dos `POSTGRES_*`) |
| `JWT_SECRET` | — | **Obrigatória**, ≥ 32 bytes: `openssl rand -base64 48`. Sem ela o backend não sobe (o log diz o motivo) |
| `JWT_TTL_MINUTES` | `60` | Validade do token |
| `IMPORT_MAX_FILE_SIZE` | `5MB` | Tamanho máximo do extrato importado |
| `BRAPI_TOKEN` | vazio | Token da Brapi. Sem ele só PETR4, MGLU3, VALE3 e ITUB4 têm cotação |
| `BRAPI_BATCH_SIZE` | `1` | Tickers por requisição. **Use 1 no plano gratuito**; planos pagos aceitam lotes |
| `APP_AI_EXPLAINER_ENABLED` | `false` | Liga a reescrita da explicação por LLM (só vale com `AI_API_KEY`) |
| `AI_BASE_URL` / `AI_MODEL` | `https://api.deepseek.com` / `deepseek-chat` | API OpenAI-compatible e modelo |
| `AI_API_KEY` | vazio | Chave do LLM. Vazia = IA desligada |
| `AI_DAILY_QUOTA` | `10` | Chamadas ao LLM por usuário por dia (cache não conta) |
| `FRONTEND_PORT` | `8080` | Porta publicada do app |
| `FRONTEND_BIND` | `127.0.0.1` | Interface da porta publicada. Só a própria máquina por padrão; `0.0.0.0` expõe na rede: só de propósito, numa rede confiável (em HTTP puro, a senha trafega sem criptografia) ou atrás de TLS |
| `VITE_API_BASE_URL` | `/api/v1` | Base da API embutida no build do frontend (deixe relativa) |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | Origens liberadas por CORS (só para frontend em outra origem) |

## Privacidade (LGPD)

- `DELETE /api/v1/me` apaga o usuário e todos os dados dele numa transação. Os tokens emitidos deixam de valer na hora.
- Descrições de transação nunca saem do servidor. A IA opcional recebe só o plano anônimo, sem nome, e-mail, descrições ou IDs.
- Arquivos importados são processados em memória e descartados.
- Os logs (backend e Nginx) são configurados para não registrar e-mail, senha, token, nomes de contas, descrições, valores ou query strings. O teste `LogPrivacyIT` verifica isso nos fluxos que ele cobre (não é uma prova para todos os caminhos).
- O Nginx guarda só o prefixo do IP, e os logs do Docker giram (até 30 MB por serviço).
- **Em qualquer ambiente**, configure o PostgreSQL com `log_error_verbosity=terse` (o `docker-compose.yml` já faz isso). Sem essa opção, um erro de constraint grava no log do banco um `DETAIL` com os valores da linha (e-mail, valores). Num Postgres gerenciado, ajuste o parâmetro no painel do provedor.

## Testes

```bash
cd backend && ./mvnw verify                                 # unidade (*Test) + integração (*IT, PostgreSQL real via Testcontainers)
cd frontend && npm test && npm run lint && npm run build    # Vitest, ESLint e build de produção
```

A suíte roda 100% offline: BCB, Brapi e LLM são simulados (mocks e WireMock), e o perfil `test` mantém a IA desligada mesmo que o `.env` a ligue.

## API

Todas as rotas, exceto cadastro, login e health, exigem `Authorization: Bearer <token>`. Valores monetários trafegam como **string decimal** (`"1234.56"`). Erros seguem a RFC 9457 (`application/problem+json`).

| Método | Rota | Descrição |
| :--- | :--- | :--- |
| POST | `/api/v1/auth/register` | `{email, password}` → `{accessToken, tokenType, expiresIn}` |
| POST | `/api/v1/auth/login` | idem |
| GET/PUT | `/api/v1/profile` | Perfil financeiro (salário, dia do pagamento, estimativas, parâmetros) |
| GET/POST | `/api/v1/accounts` · PUT `/api/v1/accounts/{id}` | Contas: `CHECKING`, `RESERVE`, `CREDIT_CARD` (exige `closingDay`/`dueDay`), `INVESTMENT` |
| POST | `/api/v1/imports` | Multipart: `file`, `accountId`, `format` (opcional), `positiveIsExpense` (opcional) |
| GET | `/api/v1/transactions` | Filtros `accountId`, `category`, `from`, `to`; paginação `page`, `size` |
| POST | `/api/v1/transactions` | Lançamento manual: `{accountId, occurredOn, amount, direction: EXPENSE/INCOME, description, category?}` |
| PATCH | `/api/v1/transactions/{id}/category` | `{category, learnRule, keyword?}` para corrigir a categoria e aprender a regra |
| GET/POST | `/api/v1/bills` · PUT/DELETE `/api/v1/bills/{id}` | Contas fixas: `{name, amount, dueDay, paymentMethod: ACCOUNT/CREDIT_CARD, matchKeyword?, active?}` |
| GET | `/api/v1/cashflow/safe-balance` | **Saldo Livre Real** com o detalhamento: saldo, faturas, contas fixas, gastos essenciais projetados, margem e avisos |
| GET | `/api/v1/plan/today?monthlyContribution=` | Plano do dia: Saldo Livre, plano de aporte (regras R0–R5), simulação de 1, 3 e 5 anos, indicadores de mercado e aviso educacional |
| GET | `/api/v1/plan/simulation?monthlyContribution=` | Só a simulação (leve, para o slider): indicadores em cache + simulador, sem consultar cotações |
| POST | `/api/v1/contributions` | "Já investi": `{contributionDate?, fromAccountId?, items:[{ticker, amount}` (renda fixa) ou `{ticker, quantity, unitPrice}` (renda variável)`]}`. Debita a conta corrente e atualiza a reserva e a carteira |
| DELETE | `/api/v1/me` | **Exclusão total (LGPD)** → 204. Apaga o usuário e todos os dados dele em uma transação; os tokens emitidos passam a responder 401 na hora |

Exemplo rápido (stack do compose em :8080):

```bash
TOKEN=$(curl -s localhost:8080/api/v1/auth/register -H 'Content-Type: application/json' \
  -d '{"email":"eu@exemplo.com","password":"minha-senha-123"}' | jq -r .accessToken)

ACC=$(curl -s localhost:8080/api/v1/accounts -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{"name":"Corrente","type":"CHECKING","balance":"1500.00"}' | jq -r .id)

curl -s localhost:8080/api/v1/imports -H "Authorization: Bearer $TOKEN" \
  -F file=@extrato.csv -F accountId=$ACC
```

### Formato de CSV aceito

O cabeçalho precisa ter colunas de **data**, **descrição** e **valor** (aliases aceitos: `Data`, `Histórico`, `Descrição`, `Valor (R$)`, `date`, `title`, `amount`...). A coluna `D/C` é opcional. O delimitador (`;`, `,`, TAB) e o encoding (UTF-8 ou Latin-1) são detectados automaticamente. Linhas de "SALDO" são ignoradas.
