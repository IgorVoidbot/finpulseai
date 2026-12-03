# FinPulse AI

Analisador de fluxo de caixa que calcula o **Saldo Livre Real** (quanto dá para investir hoje sem comprometer faturas, contas e gastos essenciais até o próximo salário) e o transforma em um **plano educacional de microaporte**.

> Conteúdo educacional. Não é recomendação de investimento (ver `PRD.md` §8).

| Documento | Para quê |
| :--- | :--- |
| [`PRD.md`](PRD.md) | O quê e por quê: especificação dos motores, invariantes, arquitetura |
| [`TASKS.md`](TASKS.md) | Checklist de sprints |
| [`PROGRESS.md`](PROGRESS.md) | Onde a última sessão parou (handoff entre agentes) |
| [`AGENTS.md`](AGENTS.md) | Regras para agentes de IA (Claude Code, Codex) |
| [`agents/`](agents/) | Papéis especializados (backend, motores, frontend, IA, QA, revisor) |

## Requisitos

- JDK 25
- Docker (PostgreSQL local e Testcontainers nos testes)
- Node 22+ (frontend, a partir da Sprint 4)

O Maven não precisa estar instalado: use o wrapper `./mvnw`.

Dados de mercado: Banco Central (SGS, sem token) e [Brapi](https://brapi.dev). **Defina `BRAPI_TOKEN` no `.env`** (chave gratuita): sem token, a Brapi só cota PETR4, MGLU3, VALE3 e ITUB4, e os outros ativos ficam fora do plano (o app avisa).

## Rodando

```bash
cp .env.example .env
# edite .env: defina POSTGRES_PASSWORD/DB_PASSWORD e gere JWT_SECRET com: openssl rand -base64 48

docker compose up -d postgres
cd backend
./mvnw spring-boot:run          # API em http://localhost:8080 (lê ../.env)
```

Sem compose (sobe um Postgres descartável via Testcontainers):

```bash
cd backend && ./mvnw spring-boot:test-run
```

### Frontend (React)

```bash
cd frontend
npm install
npm run dev        # http://localhost:5173 (encaminha /api para o backend em :8080)
```

Com o backend em outra porta ou host: `VITE_BACKEND_URL=http://host:porta npm run dev`.

## Privacidade (LGPD)

- `DELETE /api/v1/me` apaga o usuário e todos os dados dele. Os tokens emitidos deixam de valer na hora.
- Os logs nunca registram e-mail, senha, token, nomes de contas, descrições ou valores. O teste `LogPrivacyIT` garante isso.
- **Em qualquer ambiente**, configure o PostgreSQL com `log_error_verbosity=terse` (o `docker-compose.yml` já faz isso). Sem essa opção, um erro de constraint grava no log do banco um `DETAIL` com os valores da linha (e-mail, valores).

## Testes

```bash
cd backend && ./mvnw verify     # unidade (*Test) + integração (*IT, com PostgreSQL real)
cd frontend && npm test && npm run lint && npm run build
```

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

Exemplo rápido:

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
