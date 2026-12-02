# Agentes do FinPulse AI

Cada arquivo `.md` desta pasta define um papel especializado, com frontmatter no formato de subagente do Claude Code (`name`, `description`, `tools`) seguido das instruções.

| Agente | Responsabilidade |
| :--- | :--- |
| `backend-engineer` | API, persistência, segurança, integrações |
| `finance-engine-specialist` | Motores financeiros determinísticos (núcleo do produto) |
| `frontend-engineer` | React/TypeScript mobile-first |
| `ai-explainer-engineer` | Templates, LLM opcional, guardrails, PII |
| `qa-engineer` | Testes e caça a casos de borda |
| `reviewer` | Revisão somente leitura contra as invariantes do PRD |

## Como usar

- **Claude Code:** `.claude/agents` é um link simbólico para esta pasta, então os agentes aparecem automaticamente (`/agents` lista todos). Peça, por exemplo: "use o finance-engine-specialist para a S2-04".
- **Codex CLI ou outro:** o `AGENTS.md` da raiz aponta para cá. Antes de trabalhar numa área, leia o arquivo do papel correspondente e siga-o como instrução.

## Fluxo típico de uma tarefa

1. Implementar com o agente da área.
2. `qa-engineer` amplia os testes de borda.
3. `reviewer` revisa o diff. Bloqueadores voltam para o passo 1.
4. Commit `S{n}-{nn}: ...` + atualização de `TASKS.md` e `PROGRESS.md`.
