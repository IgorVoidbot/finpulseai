# Status de Desenvolvimento — FinPulse AI

> Protocolo: ao terminar uma tarefa ou antes de encerrar a sessão, **substitua** a seção "Estado atual" e **acrescente** uma linha no "Histórico". Detalhes em `AGENTS.md`.

## Estado atual

- **Fase:** MVP
- **Sprint atual:** Sprint 1 concluída → próxima: Sprint 2
- **Última tarefa concluída:** S1-07 (lançamento manual, listagem e testes ponta a ponta)
- **Próxima tarefa imediata:** S2-01 `BankingCalendar` (feriados bancários + próximo dia de pagamento). Use o agente `finance-engine-specialist`.
- **Status dos testes:** todos passando, `cd backend && ./mvnw verify` → 84 de unidade + 25 de integração (2026-12-02)
- **Repositório:** `origin` = https://github.com/IgorVoidbot/finpulseai (branch `main`). A Sprint 1 está no commit inicial. Daqui em diante, um commit por tarefa (`S{n}-{nn}: ...`).

### Arquivos criados na última sessão
- Raiz: `PRD.md` (v2), `TASKS.md`, `PROGRESS.md`, `AGENTS.md`, `CLAUDE.md`, `README.md`, `docker-compose.yml`, `.env.example`, `.gitignore`, `agents/*.md`, `.claude/agents` (link → `agents/`)
- `backend/` (Spring Boot 4.2 / Java 25 gerado pelo Initializr + código da Sprint 1):
  - `shared/` `Money`, `TextNormalizer`, exceções + `GlobalExceptionHandler` (ProblemDetail)
  - `config/` `SecurityConfig` (JWT HS256), `JwtProperties`, `JacksonConfig` (BigDecimal → string), `WebConfig` (`@CurrentUserId`)
  - `user/` cadastro/login/perfil · `account/` contas · `transaction/` transações · `categorization/` regras · `ingestion/` CSV/OFX
  - `db/migration/V1__init_schema.sql`
  - testes em `src/test/java/**` (`*Test` e `*IT`) + `fixtures/extrato-latin1.csv`

### Notas técnicas / decisões
- **Jackson 3** (Boot 4): pacote `tools.jackson.*`. BigDecimal é serializado como string via `JacksonModule` em `JacksonConfig`. A entrada aceita string ou número.
- **Datas da API** em ISO (`2026-03-02`). Valores com mais de 2 casas são rejeitados com 400 (`@Digits`).
- **Dedup**: `OFX:<FITID>` ou `HASH:sha256(data|valor|descrição normalizada|ordinal-no-arquivo)`. Limitação conhecida: a mesma transação vinda de CSV e de OFX não é reconhecida como duplicada.
- **Sinal**: `amount` negativo = saída. Em conta `CREDIT_CARD`, o CSV inverte o sinal por padrão (`positiveIsExpense`). O OFX segue o sinal do arquivo.
- **OFX `LEDGERBAL`** atualiza o saldo de contas CHECKING/RESERVE só se `DTASOF` ≥ data da última atualização do saldo.
- **Categorização**: regras padrão em `resources/categorization/default-rules.txt` (palavra inteira, vence a mais longa). As regras do usuário vencem as padrão. A categoria `MANUAL` nunca é sobrescrita. Aprender uma regra a reaplica às transações existentes, exceto as `MANUAL`.
- **Recurso de outro usuário → 404** (não 403), coberto por testes em `AccountIT`, `TransactionIT` e `ImportIT`.
- **`spring.config.import: optional:file:../.env[.properties]`** permite `./mvnw spring-boot:run` ler o `.env` da raiz.
- O Testcontainers usa `postgres:17-alpine`. Os testes de integração rodam via failsafe (`./mvnw verify`).
- **Para a S2:** `recurring_bills` já existe no schema (V1), com `payment_method` (ACCOUNT/CREDIT_CARD) e `match_keyword` para a reconciliação. `TransactionCategory.isEssentialByDefault()` marca GROCERIES, MEALS, TRANSPORT e HEALTH.

## Histórico

| Data | Agente | Tarefas | Resultado |
| :--- | :--- | :--- | :--- |
| 2026-12-02 | Claude Code (Opus 5.5) | PRD v2, agentes, S1-01 a S1-07 | `./mvnw verify` verde (109 testes) |
