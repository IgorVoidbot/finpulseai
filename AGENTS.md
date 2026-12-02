# AGENTS.md — Regras para agentes de código (Claude Code, Codex CLI e outros)

Este projeto é desenvolvido alternando entre CLIs de IA. Este arquivo é lido automaticamente pelo Codex. O Claude Code o lê via `CLAUDE.md`.

## Antes de escrever código (sempre)

1. Leia `PROGRESS.md`, que diz onde a última sessão parou.
2. Leia a tarefa em `TASKS.md` e as seções do `PRD.md` que ela cita.
3. Se a tarefa toca um motor (`engine/*`), leia também `agents/finance-engine-specialist.md`.
4. Rode a suíte (`cd backend && ./mvnw verify`). Se ela já estiver vermelha, **conserte primeiro** e registre isso no `PROGRESS.md`.

## Ao terminar cada tarefa

1. A suíte passa (`./mvnw verify`, e `npm test && npm run build` quando houver frontend).
2. Marque a tarefa em `TASKS.md`.
3. Atualize `PROGRESS.md` (template no próprio arquivo, substituindo a seção "Estado atual" e acrescentando uma linha no histórico).
4. Faça o commit: `S{n}-{nn}: descrição curta`. Um commit por tarefa. Nunca faça commit de `.env`.
5. Se for parar no meio de uma tarefa: deixe o código compilando, marque `[~]` e descreva no `PROGRESS.md` exatamente o que falta.

## Papéis especializados

A pasta `agents/` define papéis com instruções detalhadas. No Claude Code eles ficam disponíveis como subagentes (via `.claude/agents`, um link para `agents/`). No Codex, leia o arquivo do papel antes de agir naquela área.

| Papel | Arquivo | Quando usar |
| :--- | :--- | :--- |
| Backend | `agents/backend-engineer.md` | Endpoints, persistência, segurança, integrações |
| Motores financeiros | `agents/finance-engine-specialist.md` | `engine/cashflow`, `engine/allocation`, `engine/projection`, `shared/money`, `shared/time` |
| Frontend | `agents/frontend-engineer.md` | Tudo em `frontend/` |
| Explicação/IA | `agents/ai-explainer-engineer.md` | `explain/`, prompts, guardrails, PII |
| QA | `agents/qa-engineer.md` | Escrever ou ampliar testes, caçar bordas |
| Revisor | `agents/reviewer.md` | Revisar qualquer diff antes do commit (invariantes, segurança, LGPD, CVM) |

## Invariantes inegociáveis (resumo do PRD §6.2)

- **Dinheiro:** só `BigDecimal` (Java), `NUMERIC` (SQL) e string decimal (JSON). Nunca `double`/`float`. Arredondamento `HALF_EVEN`, escala 2 na fronteira. Use `com.finpulse.shared.money.Money`.
- **Schema:** só via nova migration Flyway. Nunca edite uma migration já existente. `ddl-auto=validate`.
- **Motores** são Java puro (sem Spring, JPA ou I/O) e exigem testes de borda.
- **Isolamento:** toda consulta financeira filtra pelo usuário autenticado.
- **IA** não calcula nem escolhe ativos.
- **Logs** sem valores, descrições de transação ou tokens.

## Comandos

```bash
docker compose up -d postgres          # banco local
cd backend && ./mvnw verify            # testes (unidade + integração com Testcontainers)
cd backend && ./mvnw spring-boot:run   # sobe a API em :8080 (precisa do .env ou das variáveis)
cd backend && ./mvnw spring-boot:test-run  # sobe a API com Postgres via Testcontainers (sem compose)
cd frontend && npm run dev            # frontend em :5173 com proxy /api → :8080
cd frontend && npm test && npm run lint && npm run build   # checagens do frontend (todas obrigatórias)
```

## Convenções de código

- Java 25: `record` para DTOs e snapshots; sem Lombok; `var` só quando o tipo for óbvio.
- *Package-by-feature* (ver PRD §9.2). Controllers finos, regras em serviços, cálculo nos motores.
- Entidades JPA não saem do serviço: o controller recebe e devolve records de DTO.
- Erros: lance exceções de domínio (`NotFoundException`, `BusinessRuleException`). O `GlobalExceptionHandler` converte para `ProblemDetail`.
- Nomes de código em inglês. Mensagens ao usuário e documentação em português.
- Testes: `*Test` (unidade, sem Spring) e `*IT` (integração, Testcontainers). Os dois rodam em `./mvnw verify`.
