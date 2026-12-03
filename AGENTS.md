# AGENTS.md — Regras para agentes de código (Claude Code, Codex CLI e outros)

Este projeto é desenvolvido alternando entre CLIs de IA. Este arquivo é lido automaticamente pelo Codex. O Claude Code o lê via `CLAUDE.md`. **É a fonte única das regras de trabalho dos agentes**: se um arquivo de `agents/` contradisser este, vale este.

## Estágio e prioridade

O produto está em **MVP avançado, em transição para confiabilidade operacional e validação** (PRD §0). A prioridade é a integridade financeira (Sprint 7), não funcionalidade nova. Escopo congelado: PRD §0.4. Riscos: `RISKS.md`.

## Papéis

| Papel | Quem | Responsabilidade |
| :--- | :--- | :--- |
| **Fundador** | O humano dono do projeto | Visão, decisões de produto (PRD §0.7), prioridade, **autorização** para iniciar sprints e portões, para push, deploy e uso de dados reais, e aprovação das entregas |
| **Arquiteto** | Agente na sessão principal | Analisa requisitos, decide a arquitetura (ADR), identifica riscos, planeja tarefas e define critérios de aceitação |
| **Implementador** | Agente da área (`agents/*.md`) | Implementa **só** a tarefa autorizada, preserva as invariantes, cria testes e documenta |
| **Revisor independente** | `agents/reviewer.md` ou outro CLI/modelo | Questiona, busca falhas (concorrência, segurança, dinheiro), revisa testes e emite GO ou NO-GO fundamentado |

Não simule uma revisão que não aconteceu. Registre no `PROGRESS.md` quem revisou (ex.: "subagente `reviewer`, mesmo modelo" ou "Codex CLI"). Um revisor do mesmo modelo é independente só de contexto (R-30); nos portões (G1 a G4), prefira outro CLI ou modelo quando houver e, se não houver, declare a limitação.

## Protocolo de execução (toda tarefa)

1. **Investigar o estado atual:** leia `PROGRESS.md`, a tarefa no `TASKS.md`, as seções do `PRD.md` que ela cita e os riscos do `RISKS.md` que ela trata. Se a tarefa toca um motor (`engine/*`), leia também `agents/finance-engine-specialist.md`.
2. **Rodar a suíte** (`cd backend && ./mvnw verify`; `cd frontend && npm test && npm run lint && npm run build` se tocar o frontend). Se já estiver vermelha, **conserte primeiro** e registre no `PROGRESS.md`.
3. Identificar o problema fundamental.
4. Questionar a necessidade da mudança. Se ela não ajuda a responder "quanto posso guardar hoje sem comprometer o futuro" (PRD §0.1), pare e pergunte.
5. Avaliar alternativas.
6. Escolher a **menor solução suficiente**. Dependência ou infraestrutura nova só com necessidade demonstrada (PRD §0.5).
7. Confirmar os critérios de aceitação da tarefa (ou defini-los, se faltarem, antes de codar).
8. Escrever testes que reproduzam o problema, quando aplicável, e vê-los **falhar**.
9. Implementar.
10. Executar os testes relevantes.
11. Fazer a revisão independente quando a tarefa toca motores, dinheiro, segurança, migrations ou IA.
12. Corrigir o que a revisão apontar.
13. Rodar a regressão completa.
14. Atualizar a documentação (`TASKS.md`, `PROGRESS.md`, `RISKS.md` e, se uma decisão mudou, o PRD §11).
15. Registrar as evidências (comandos e resultados reais) e emitir **GO ou NO-GO**.

Uma tarefa por vez. Não avance para a próxima sem o GO da atual. Iniciar uma sprint ou um portão exige autorização do fundador, mesmo com GO técnico.

## Formato obrigatório de evidência

Toda evidência técnica registrada (no `PROGRESS.md`, em relatório de tarefa ou de portão) identifica:

| Campo | Exemplo |
| :--- | :--- |
| SHA do commit avaliado (e se a árvore tinha mudanças não commitadas) | `beebdd0`, árvore limpa |
| Comando exato | `cd backend && ./mvnw verify` |
| Resultado | 362 unidade + 66 integração, 0 falha, 0 erro, 0 ignorado |
| Data e hora | 2026-12-03 11:59 (America/Sao_Paulo) |
| Ambiente relevante | JDK 25.0.5.1, Node 22.22.1, Docker 29.9.2, Linux |
| Localização do relatório | `backend/target/surefire-reports`, `backend/target/failsafe-reports` (não versionados) |
| Limitações | ex.: "sem teste manual"; "Testcontainers local, não CI" |

Números de sessões anteriores são **relatos históricos**: cite-os como "reportado em <data/commit>", nunca como executados na sessão atual.

## Tipos de aprovação

Aprovação documental (**A-DOC**), aprovação da investigação S7-01 (**A-INV**) e os portões **G1 a G4** são coisas diferentes (PRD §13.1). Uma não substitui a outra. Um defeito só é **resolvido tecnicamente** com commit, teste de regressão que falha sem a correção e revisão. Incluí-lo no planejamento é **resolvido documentalmente** e não muda o status dele no `RISKS.md` (PRD §0.6, E-10).

## Critérios de GO e NO-GO (por tarefa)

**GO** somente se todos forem verdadeiros:
- Suíte completa verde, **executada nesta sessão**, com a contagem registrada.
- Cada critério de aceitação atendido, com evidência.
- Defeito corrigido tem teste de regressão que falha sem a correção (conferido).
- Nenhuma violação das invariantes (abaixo) nem dos princípios do PRD §0.5.
- Revisão independente APROVADO ou APROVADO COM RESSALVAS, com as ressalvas tratadas ou registradas no backlog.
- Nenhuma mudança fora do escopo da tarefa.
- Nenhuma expectativa de teste existente alterada sem justificativa explícita registrada e revisada (alterar o teste para ele passar é NO-GO).

**NO-GO** se qualquer um for verdadeiro: teste vermelho ou não executado; resultado financeiro sem rastreabilidade; risco P0 novo sem tratamento; resultado declarado sem evidência; ação externa (push, deploy, dado real) sem autorização; evidência sem os campos obrigatórios.

Exceção da investigação: na S7-01, testes vermelhos **deliberados** (marcados `@Disabled` com o ID do risco e executados à parte) são o produto esperado, não um NO-GO.

Um GO de portão (G1 a G4, PRD §13) também exige o checklist do portão completo e a aprovação do fundador.

## Ao terminar cada tarefa

1. A suíte passa (`./mvnw verify`, e `npm test && npm run lint && npm run build` quando houver frontend).
2. Marque a tarefa em `TASKS.md`.
3. Atualize `PROGRESS.md` (substitua a seção "Estado atual" e acrescente uma linha no histórico) com as evidências e o veredito.
4. Faça o commit: `S{n}-{nn}: descrição curta`. Um commit por tarefa. Nunca faça commit de `.env`. **Push só com autorização.**
5. Se for parar no meio de uma tarefa: deixe o código compilando, marque `[~]` e descreva no `PROGRESS.md` exatamente o que falta.

## Papéis especializados

A pasta `agents/` define papéis com instruções detalhadas. No Claude Code eles ficam disponíveis como subagentes (via `.claude/agents`, um link para `agents/`). No Codex, leia o arquivo do papel antes de agir naquela área.

| Papel | Arquivo | Quando usar |
| :--- | :--- | :--- |
| Backend | `agents/backend-engineer.md` | Endpoints, persistência, segurança, integrações |
| Motores financeiros | `agents/finance-engine-specialist.md` | `engine/cashflow`, `engine/allocation`, `engine/projection`, futuro `engine/confidence`, `shared/money`, `shared/time` |
| Frontend | `agents/frontend-engineer.md` | Tudo em `frontend/` |
| Explicação/IA | `agents/ai-explainer-engineer.md` | `explain/`, prompts, guardrails, PII |
| QA | `agents/qa-engineer.md` | Escrever ou ampliar testes, caçar bordas, reproduzir defeitos |
| Revisor | `agents/reviewer.md` | Revisar qualquer diff antes do commit (invariantes, segurança, LGPD, CVM) |

## Invariantes inegociáveis (resumo do PRD §6.2 e §0.5)

- **Dinheiro:** só `BigDecimal` (Java), `NUMERIC` (SQL) e string decimal (JSON). Nunca `double`/`float`. Arredondamento `HALF_EVEN`, escala 2 na fronteira. Use `com.finpulse.shared.money.Money`.
- **Integridade:** escrita de saldo atômica, com lock ou restrição no banco; nenhuma operação cria, duplica ou apaga valor indevidamente.
- **Falha segura:** na dúvida, menos Saldo Livre, nunca mais; sem dados suficientes, diga isso em vez de exibir um número.
- **Schema:** só via nova migration Flyway. Nunca edite uma migration já existente. `ddl-auto=validate`.
- **Motores** são Java puro (sem Spring, JPA ou I/O) e exigem testes de borda.
- **Isolamento:** toda consulta financeira filtra pelo usuário autenticado.
- **IA** não calcula, não altera saldo, não define taxa, não escolhe ativos e não executa operações.
- **Desconhecido não é zero:** resultado sem dados suficientes sai como indeterminado (`null` + motivo), nunca como `0.00` (PRD §12.2).
- **Logs** sem valores, descrições de transação ou tokens.

## Limites de autonomia

Sem autorização explícita do fundador, um agente **não**: inicia uma sprint ou um portão; faz push ou deploy; usa dados reais de terceiros; instala dependência nova; altera segredos ou configuração de produção; mexe em item do escopo congelado (PRD §0.4); declara conformidade jurídica ou regulatória; transforma uma hipótese (meta de custo, latência ou retenção) em fato; expõe externamente o módulo de investimento (PRD §12.4); emite aprovação em nome de outro revisor (ex.: o Codex).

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
- Decisões de arquitetura relevantes viram ADR em `docs/adr/ADR-NNN-titulo.md` (contexto, alternativas, decisão, consequências) e uma linha no PRD §11.
