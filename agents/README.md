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

O protocolo completo (15 passos) e os critérios de GO/NO-GO estão no `AGENTS.md` da raiz, que prevalece sobre esta pasta. Resumo:

1. `qa-engineer` reproduz o problema com um teste que falha (quando aplicável).
2. Implementar com o agente da área.
3. `qa-engineer` amplia os testes de borda.
4. `reviewer` revisa o diff. Bloqueadores voltam para o passo 2.
5. Commit `S{n}-{nn}: ...` + atualização de `TASKS.md`, `PROGRESS.md` e `RISKS.md`, com o veredito GO/NO-GO.
