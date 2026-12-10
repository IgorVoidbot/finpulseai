# TASKS — FinPulse AI

> **Tarefa em investigação: S7-01** (matriz de cenários + ADR-001, sem mudança em `src/main`). Autorizada em 06/12/2026. **A-INV com GO técnico** (revisor do mesmo modelo, com ressalvas registradas na matriz), aguardando aprovação do fundador e da ADR-001. Depois: S7-02 ∥ S7-12.

Checklist executável. Regras:
- Marque `[x]` **somente** quando a tarefa atende à *Definição de Pronto* abaixo.
- Uma tarefa em andamento recebe `[~]` e o nome do agente/CLI. Ex.: `[~] (claude)`.
- Uma tarefa por vez. Não comece a próxima sem o GO da anterior e sem autorização do fundador quando a tarefa abrir uma sprint ou um portão.
- Tarefas novas descobertas durante o trabalho entram em **Backlog**, no fim deste arquivo, com prioridade (P0 a P3, escala do `RISKS.md`), e não no meio de uma sprint.
- `Dep.` = tarefas que precisam estar `[x]` antes. `Risco` = ID no `RISKS.md`. `CA` = critérios de aceitação.

**Definição de Pronto (DoD):**
1. Código compila e `cd backend && ./mvnw verify` (e/ou `cd frontend && npm test && npm run lint && npm run build`) passa, **executado na sessão** e com o resultado registrado no `PROGRESS.md`.
2. Testes cobrem o caminho feliz e as bordas exigidas pelo PRD §6.2. Defeito corrigido tem teste de regressão que **falha sem a correção** (conferido).
3. Nenhuma violação das invariantes do PRD §6.2 e dos princípios do PRD §0.5.
4. Revisão independente quando a tarefa toca motores, dinheiro, segurança, migrations ou IA (`AGENTS.md`), com o veredito registrado.
5. Critérios de aceitação da tarefa atendidos, um a um, com evidência no `PROGRESS.md`.
6. `PROGRESS.md` atualizado; `RISKS.md` atualizado se a tarefa trata um risco.
7. Commit feito no formato `S{n}-{nn}: descrição curta`.

## Prioridade atual (reset de 2026-12-03)

0. **A-DOC**: revisão independente concluída, ressalva documental tratada. Suíte de referência do backend verde em 06/12/2026.
1. **Sprint 7, Financial Integrity (P0)** → A-INV (S7-01) → G1 (PRD §13)
2. **Sprint 8, Production Readiness** → G2 (obrigatório para qualquer exposição externa)
3. **Sprint 9, Frictionless Experience** → G3 (protótipo antes de implementar)
4. **Sprint 10, Private Beta** e **Sprint 11, Strategic Evaluation** → G4
5. Módulo de investimento: S7-08 fora do G1, mas no caminho crítico do beta; S7-06 e S7-09 fora do caminho crítico. Backlog P2/P3 também fora

> Revisão do plano na RESET-002: a versão anterior das Sprints 7 a 11 está no commit `beebdd0`. Os IDs S7-01 a S7-11 foram mantidos (com o escopo revisado), e S7-12 e S7-13 são novos.

---

## Sprint 1 — Fundação, Schema e Ingestão

- [x] **S1-01** Estrutura do monorepo: `.gitignore`, `AGENTS.md`, `CLAUDE.md`, `README.md`, `docker-compose.yml` (PostgreSQL 17), `.env.example`.
- [x] **S1-02** Projeto Spring Boot 4.2 / Java 25 (Maven Wrapper), configuração por variáveis de ambiente, Actuator health, base Testcontainers, `Money` e `GlobalExceptionHandler` (ProblemDetail).
- [x] **S1-03** `V1__init_schema.sql`: `users`, `financial_profiles`, `accounts`, `transactions`, `recurring_bills`, `categorization_rules`, `import_batches`. Valores monetários em `NUMERIC(19,2)`.
- [x] **S1-04** Auth JWT (`/auth/register`, `/auth/login`) + `GET/PUT /profile` + `GET/POST /accounts`. Teste de isolamento entre usuários.
- [x] **S1-05** Importação CSV e OFX (`/imports`) com dedup por FITID (OFX) ou hash + ordinal (CSV). Testes com arquivos de exemplo (encoding Latin-1/UTF-8, vírgula decimal, datas `dd/MM/yyyy`).
- [x] **S1-06** Categorizador por regras (palavras-chave padrão + regras do usuário com prioridade) e `PATCH /transactions/{id}/category` com opção "aprender regra".
- [x] **S1-07** `POST /transactions` (manual), `GET /transactions` paginado e testes de integração ponta a ponta (registro → login → conta → importação → listagem).

## Sprint 2 — [INOVAÇÃO 1] Motor de Saldo Livre Real

- [x] **S2-01** `BankingCalendar` (`shared/time`): feriados bancários nacionais (fixos + móveis via Páscoa) e `nextPayday(hoje, diaSalario)` com antecipação e dia 31 → último dia do mês.
- [x] **S2-02** CRUD de contas fixas (`/bills`) com `payment_method` e reconciliação automática (transação com valor ±5% e descrição semelhante no ciclo → paga).
- [x] **S2-03** Ciclo de fatura do cartão: dado o dia de fechamento e de vencimento, calcular faturas que vencem até o próximo salário e seus valores.
- [x] **S2-04** `SafeToInvestEngine` puro (PRD §4.1) com snapshots imutáveis e `SafeBalanceBreakdown` + `warnings`.
- [x] **S2-05** `SafeToInvestEngineTest`: todos os casos do PRD §6.2.4 + histórico de 14 a 30 dias + conta fixa no cartão (não deduzir em dobro) + fatura que vence depois do salário.
- [x] **S2-06** `GET /cashflow/safe-balance` com cache Caffeine por usuário, invalidado em qualquer escrita de transação, conta fixa, conta ou perfil.

## Sprint 3 — [INOVAÇÃO 2 e 3] Mercado, Alocador e Simulador

- [x] **S3-01** Cliente BCB SGS (Selic 432, CDI 12, IPCA 433) com cache de 24h e *fallback* para o último valor conhecido persistido.
- [x] **S3-02** Cliente Brapi (cotações) com cache de 15 min, timeout, *retry* com *backoff* e *fallback* para o último preço persistido (com flag `stale`).
- [x] **S3-03** `V2__portfolio_and_catalog.sql`: `asset_catalog` (classe, setor, ticker, liquidez) pré-populado, `portfolio_positions`, `contributions`, `market_snapshots`.
- [x] **S3-04** `RiskFirstAllocator` puro (PRD §4.2, regras R0 a R5) + testes, incluindo testes de propriedade das invariantes (conservação, teto setorial, trava de reserva).
- [x] **S3-05** `CompoundSimulator` puro (PRD §4.3): IR regressivo por aporte, cenários de renda variável, poupança, nominal vs. real + testes com valores conferidos à mão.
- [x] **S3-06** `GET /plan/today` (orquestração) e `POST /contributions` (atualiza posições e saldo da reserva).

## Sprint 4 — Frontend MVP

- [x] **S4-01** Projeto React 19 + TS strict + Vite + Tailwind + TanStack Query + Vitest. Cliente de API tipado e autenticação.
- [x] **S4-02** Onboarding em 3 passos (salário e dia, contas e reserva, estimativas de gasto essencial).
- [x] **S4-03** `SafeBalanceCard`: valor livre em destaque + raio-x das deduções + avisos.
- [x] **S4-04** `InvestmentPlanCard`: plano por classe, exemplos ilustrativos, aviso educacional, botão "Já investi".
- [x] **S4-05** `CompoundSimulatorChart`: slider (com debounce, cálculo no backend), cenários e comparativos.
- [x] **S4-06** `ImportModal` + lançamento rápido + tela de transações com correção de categoria.

## Sprint 5 — Explicação, Empacotamento e Polimento

- [x] **S5-01** `TemplateExplainer`: textos por regra disparada (3 blocos) + testes de *snapshot*.
- [x] **S5-02** (Opcional, *feature flag*) `LlmExplainer` via Spring AI + `OutputGuardrail` (tickers, números, frases proibidas) com *fallback* para template.
- [x] **S5-03** `DELETE /me` (LGPD) + revisão de logs (sem dados pessoais).
- [x] **S5-04** `docker-compose.yml` completo (backend + frontend + postgres), Dockerfiles *multi-stage*, `README.md` final.

## Sprint 6 — Polimento visual e UX do frontend

- [x] **S6-01** Tema "FinPulse Obsidian" (dark-first, vidro, fontes empacotadas), correção do teto do slider do simulador, layout do Início em grade, telas `/contas-fixas` (CRUD + status do ciclo) e `/configuracoes` (perfil, contas, exclusão de conta), e melhorias em Transações (busca, filtro por conta, resumo, toast). 100% frontend.
- [x] **S6-02** Bug do loop no onboarding: o primeiro envio voltava ao formulário (guarda lendo o perfil antigo do cache). Cache sincronizado antes de navegar, guarda que espera a revalidação, trava contra envio duplo e teste ponta a ponta.
- [x] **S6-03** Lançamento manual em conta corrente/reserva ajusta `accounts.balance` (lock pessimista, delta sem mover a data de confirmação); aporte passa a travar as contas e a usar delta; frontend invalida transações, contas, Saldo Livre, plano e simulação.

---

## Sprint 7 — Financial Integrity (P0) · A-INV e G1

Objetivo: o Saldo Livre nunca sai otimista por defeito de dados, nunca é apresentado como acionável sem dados suficientes, e todo valor é rastreável. Requisitos RF-I1 a RF-I12 e contrato de confiança (PRD §12). Menor solução suficiente; partidas dobradas **não** autorizadas (E-02).

**Caminho crítico do G1:** S7-01 → (S7-02 ∥ S7-12) → S7-13 → S7-03 → S7-04 → S7-05 → S7-07 → S7-10 → S7-11. **Fora do G1 (E-07):** S7-06, S7-08 e S7-09; a S7-08 está no caminho crítico do **beta**.

**Ordem das migrations:** cada tarefa com migration usa o próximo número livre **no momento do commit**, na ordem de execução: S7-02, depois S7-12 (se precisar de versão de linha), S7-13 (chaves de idempotência), S7-03 (identidade do OFX e vínculo), S7-05 (cobertura), S7-07 (ocorrências de obrigações) e S7-06. Nenhuma migration aplicada é editada.

- [~] **S7-01** (Codex; complemento Claude Code) Investigação técnica: matriz de cenários de integridade + ADR-001 (modelo temporal, proveniência e atualização de conta). **Portão próprio: A-INV.**
  - **Dep.:** A-DOC aprovado e autorização do fundador. **Risco:** R-01 a R-04, R-07, R-33 a R-38.
  - **Escopo:** nenhuma linha em `src/main`. Entregas: (a) `docs/integrity/MATRIX.md`; (b) testes em `backend/src/test` que executam a matriz; (c) `docs/adr/ADR-001-modelo-temporal-do-saldo.md` cumprindo o PRD §12.3, incluindo a análise da D-08 (atualização de conta: operações separadas × controle otimista de versão × os dois), **sem decidir a arquitetura antes da análise**.
  - **Relógio nos testes (sem tocar `src/main`):** nos ITs, o relógio é controlado por um `Clock` de teste (`@TestBean`/`@MockitoBean` sobre o bean de `TimeConfig`), e `balance_updated_at` é posicionado via JDBC no próprio teste, porque `Account` grava `Instant.now()` direto e ignora o `Clock`. Esse desvio é registrado como achado e corrigido na S7-02.
  - **Colunas obrigatórias da matriz:** ID · estado inicial · relógio fixo (instante e fuso) · sequência de eventos · entrada · resultado esperado (pela regra proposta, com justificativa) · resultado observado (no código atual) · evidência (teste + comando + SHA) · risco · tipo de teste.
  - **Cenários mínimos:**
    - M-01 OFX anterior a um ajuste;
    - M-02 gasto ocorrido entre o `DTASOF` e a importação;
    - M-03 OFX posterior válido, que contém tudo e deve sobrescrever (cobertura legítima da S6-03 em `ImportIT`);
    - M-04 OFX posterior que ainda não contém um evento (data mais recente não prova inclusão);
    - M-05 lançamento já refletido no saldo confirmado;
    - M-06 lançamento ainda não refletido (cobertura legítima da S6-03 em `ManualBalanceIT`);
    - M-07 renomear a conta (R-33): saldo e data de confirmação; duas abas com versão velha;
    - M-08 OFX da conta B na conta A, `CURDEF` ≠ BRL, arquivo com vários extratos, sem `ACCTID` (R-34);
    - M-09 reenvio do mesmo `POST /transactions` (entrada) e do mesmo `POST /contributions` (R-35);
    - M-10 pagamento de fatura e estorno duplicados entre CSV e OFX do cartão; manual × importado (R-03);
    - M-11 duas compras legítimas idênticas no mesmo dia (não podem sumir);
    - M-12 lançamento antigo isolado, lacuna entre extratos e lançamentos manuais esparsos (R-04, R-38);
    - M-13 conta fixa e fatura vencidas no ciclo anterior; obrigação mais antiga que a janela de 150 dias; quitação parcial; mudança de valor e de vencimento (R-07);
    - M-14 R$ 100,00 em 30 dias projetados para 30 dias (R-37);
    - M-15 essenciais desconhecidos com saldo positivo (R-36).
  - **Tipos de teste, registrados separadamente no `PROGRESS.md`:**
    1. **caracterização**: verde, documenta o comportamento atual sem julgar;
    2. **vermelho deliberado**: afirma o comportamento correto e falha hoje; fica `@Disabled("R-xx: reproduz defeito; habilitar na S7-nn")` para a suíte de referência continuar verde e é executado à parte, com a saída anexada (o comando de execução dos desabilitados é validado na própria tarefa);
    3. **ignorado por outro motivo**, com justificativa;
    4. **suíte de referência** (`./mvnw verify` completo), com contagem e SHA.
  - **Preservação:** os testes da S6-03 (`ManualBalanceIT`, `BalanceAdjustmentRuleTest`, `ImportIT`) continuam verdes e com as mesmas expectativas. Qualquer mudança de expectativa em teste existente é proibida nesta tarefa e, nas seguintes, exige justificativa explícita no `PROGRESS.md` e na revisão.
  - **CA (A-INV):** todos os cenários M-01 a M-15 na matriz com as colunas completas; cada P0 (R-01, R-02, R-03, R-04, R-07, R-33, R-34, R-35, R-36) reproduzido por pelo menos um teste vermelho deliberado (ou caracterizado como ambiguidade, com justificativa, no caso do R-01); a ADR compara as alternativas do §12.3 e propõe uma escolha **para aprovação**; `git diff --stat` sem `src/main`; suíte de referência verde; revisão independente. **O A-INV não fecha nenhum risco**: os defeitos continuam abertos.

- [ ] **S7-02** Modelo temporal do saldo + registro de ajustes (migration nova).
  - **Dep.:** A-INV, ADR-001 aprovada, D-01. **Risco:** R-01, R-08.
  - **CA:** RF-I1, RF-I2 e RF-I8 atendidos; `Account` passa a usar o `Clock` injetável em vez de `Instant.now()`; saldo legado migrado como `LEGACY_UNKNOWN`, sem confiança inventada; M-05 e M-06 verdes; lock e ordem de lock da S6-03 preservados; `UserDeletionIT` cobre a nova tabela; devolver `balanceAdjusted` no `POST /transactions` (item do backlog).
  - **Nota (09/12/2026, revisão do achado 6):** os ITs da S7-01 recolocam `balance_updated_at` via JDBC (`AbstractIntegrityIT`, `StatementIdentityIT`); revisar esses `update` diretos quando a origem e o instante do saldo passarem a ser registrados.

- [x] **S7-12** *(novo)* Atualização de conta sem sobrescrever o saldo. *(Claude Code, 06/12/2026; D-08 adotada como proposta na ADR-001; evidência no PROGRESS.)* Reaberta em 08/12/2026 pela revisão do Codex CLI (onboarding confirmava saldo antigo com versão nova; renomear cartão restaurava vencimento antigo; `balance` aceito como número JSON) e **concluída de novo no mesmo dia** (commits do onboarding, da edição parcial e da entrada decimal estrita). Ver PROGRESS.
  - **Dep.:** A-INV, decisão da D-08 na ADR-001; pode andar junto com a S7-02. **Risco:** R-33.
  - **CA:** alterar nome ou ciclo do cartão não modifica o saldo nem a data de confirmação; confirmar saldo é uma operação explícita; atualização sobre versão velha não sobrescreve eventos posteriores (409 ou equivalente); duas abas concorrentes não perdem valor; o onboarding (S6-02) e a tela de Configurações foram ajustados ao novo contrato; M-07 verde; o teste de caracterização do comportamento anterior continua registrado.

- [ ] **S7-13** *(novo)* Idempotência de operação.
  - **Dep.:** S7-02. **Risco:** R-35.
  - **CA:** RF-I11 atendido para lançamento manual, aporte e importação; a mesma chave com o mesmo corpo devolve o resultado original sem repetir o efeito; a mesma chave com corpo diferente → 422; reenvio após timeout simulado; o teste verifica saldo, carteira, reserva, histórico e faturas; M-09 verde.

- [ ] **S7-03** OFX: identidade, moeda, proveniência e instante de referência.
  - **Dep.:** S7-02, D-09. **Risco:** R-02, R-34.
  - **CA:** RF-I3 e RF-I10 atendidos. Extrato da conta A não altera a conta B. Moeda ≠ BRL não gera nenhuma atualização financeira. Arquivo com vários extratos é tratado explicitamente (recusado ou separado por conta, nunca mesclado). Sem `ACCTID`, ou com vínculo desconhecido, exige a resolução segura da D-09 antes de qualquer escrita. As transações respeitam a mesma identidade. O saldo nunca é atualizado só porque a data é recente. M-01 a M-04, M-01b, M-03b e M-08 verdes (o M-04b depende do vínculo manual × OFX e fecha na S7-04); reimportação idempotente.

- [ ] **S7-04** Deduplicação semântica entre fontes (manual × CSV × OFX).
  - **Dep.:** S7-02, S7-03, S7-13. **Risco:** R-03.
  - **Nota (09/12/2026):** ao habilitar os vermelhos do M-10, aceitar também F maior que o esperado ou indeterminado com motivo, se o casamento for ambíguo (L3; pendência da MATRIX). Habilitar o M-04b (`BalanceReferenceIT.m04PairedLaterStatementWithoutTheExpenseKeepsIt`) e manter o controle M-03b verde.
  - **CA:** RF-I4 atendido; regra determinística documentada (mesma conta, valor exato, janela de datas, no máximo uma correspondência); casamento ambíguo **não** é automático e vira o motivo L3; compras legítimas idênticas preservadas (M-11); pagamentos e estornos de cartão duplicados não reduzem a fatura duas vezes (M-10); efeitos conferidos em saldo, histórico e faturas.

- [ ] **S7-05** Cobertura comprovada do histórico e precisão da projeção.
  - **Dep.:** S7-03, D-07 (adotada em 09/12/2026). **Risco:** R-04, R-37, R-38.
  - **Nota (09/12/2026, achado 7 do Codex):** a D-07 já foi implementada (projeção arredondada só no total, piso com taxas exatas, meta da reserva e exibição "R$ X em N dias"); o M-14 está verde e o R-37, `Fechado`. Na S7-05, manter o M-14 verde e preservar a regra ao mexer na cobertura.
  - **Nota (06/12/2026):** já existe a mitigação "estimativa declarada como piso" (PRD §11). A S7-05 decide se mantém ou remove o piso; os textos de ajuda do onboarding e de Configurações mudam junto. Pendente da revisão: o aviso no ramo HISTORY (30 dias ou mais) não menciona o piso; cada item mostra "sua estimativa".
  - **Nota (09/12/2026, achado 6 do Codex):** habilitar `CycleIntegrityTest.m12CannotClaimFullHistoryWithoutProvenCoverage` (base ≠ HISTORY) e acrescentar nele o código de motivo de cobertura definido aqui. O par `m12UnprovenCoverageRequiresIndeterminateAmount` (valor indeterminado) é da S7-10.
  - **CA:** RF-I5 e RF-I12 atendidos; cobertura registrada por conta, fonte e intervalo (ex.: período declarado por cada extrato importado, entre `DTSTART` e `DTEND` no OFX ou declarado pelo usuário no CSV), com lacunas explícitas; lançamentos manuais esparsos **não** comprovam cobertura; cobertura insuficiente → motivo de confiança (I3/L2); M-14 verde (R$ 100,00 → R$ 100,00); M-12 da base verde (`m12CannotClaimFullHistoryWithoutProvenCoverage`; o do valor indeterminado fica verde na S7-10); exibição auditável conforme a D-07; ~~a decisão de 2026-12-02 sobre arredondamento é revista no PRD §11~~ (cumprido pela D-07 em 09/12/2026); o motor continua puro e com as bordas do §6.2.4.

- [ ] **S7-07** Obrigações vencidas, acumuladas e alteradas.
  - **Dep.:** S7-02. **Risco:** R-07.
  - **Nota (09/12/2026):** ao habilitar os vermelhos do M-13, aceitar também F maior que o esperado ou indeterminado com motivo, em obrigação incerta (L4; pendência da MATRIX).
  - **CA:** RF-I6 atendido. Hoje contas fixas são modelos sem ocorrência persistida e somem por gerar ocorrências só a partir de `cycleStart`; faturas somem por `cycleStart` e por `ABSORBER_LOOKBACK_DAYS = 40`, além da janela de 150 dias das transações. A tarefa cria **ocorrências persistidas** de obrigação (migration própria, na ordem acima) com estado (aberta, paga, parcial, dispensada), para que obrigações em aberto não dependam de nenhuma janela; regras explícitas para quitação parcial, dispensa ou cancelamento pelo usuário, mudança de valor e de vencimento (vale a versão vigente na data do vencimento); incerteza → motivo L4; M-13 verde, com viradas de ciclo, mês e ano.
  - **Nota (06/12/2026):** com a mitigação do R-36, contas fixas no cartão podem virar ocorrência em C quando o cartão está sem dados (sempre pendentes, nunca vencidas nem quitadas pela corrente). As ocorrências persistidas precisam cobrir esse caso.

- [ ] **S7-10** Financial Confidence Engine e contrato de exibição.
  - **Dep.:** S7-02, S7-03, S7-04, S7-05, S7-07, S7-12, S7-13. Propõe os valores da D-04 e só fecha depois da decisão. **Risco:** R-36.
  - **CA:** critérios I1–I6 e L1–L6 do PRD §12.2 implementados sem percentual; `status`/`safeToInvest=null` para o indeterminado (nunca zero); contrato por canal do §12.2 com o módulo disponível em `safe-balance`, `plan/today`, `plan/simulation`, dashboard, simulador, explicações por template e LLM e "Já investi"; testes de API **e** de frontend obrigatórios do §12.2 (a) a (f), incluindo salvar a estimativa e recalcular pelo painel; M-15 verde.
  - **Nota (10/12/2026, antecipação parcial pedida pelo fundador):** o critério **I3** já está implementado: `status` (`COMPUTED`/`INDETERMINATE`) e `reasons` (`ESSENTIAL_WITHOUT_DATA` + categoria) em `GET /cashflow/safe-balance` e no resumo de `GET /plan/today`; no indeterminado, `safeToInvest`, V, B e total nulos, plano, projeção, mercado e explicação nulos; painel sem valor, com o formulário para informar as estimativas e recalcular (teste f), e simulador num valor genérico; M-15 verde. Falta nesta tarefa: I1, I2, I4 a I6, L1 a L6, o campo `confidence`, o 409 de `POST /contributions` com `INSUFFICIENT` (hoje só a interface esconde o "Já investi"), a D-04 e os testes (b), (d) e (e). Backlog da revisão: o `ProfileSettings` grava com o perfil do cache (mesma atualização perdida corrigida no formulário do painel).
  - **Nota (06/12/2026):** os avisos `CARD_WITHOUT_RECENT_DATA` e `CARD_BILL_WITHOUT_CARD` e o `BillReconciler.pending(..., includeCardBills)` são mitigação provisória do R-36: substituir pelo motivo L5 (LIMITED) e rever ou remover a heurística de 30 dias com a D-04. Considerar um estado "ativo" para cartão parado.

- [ ] **S7-11** Portão G1.
  - **Dep.:** S7-02, S7-03, S7-04, S7-05, S7-07, S7-10, S7-12, S7-13.
  - **CA:** checklist do G1 (PRD §13.1) item a item, com evidências no formato do `AGENTS.md`; toda a matriz M-01 a M-15 verde com os vermelhos deliberados habilitados; `RISKS.md` com R-01, R-02, R-03, R-04, R-07, R-08 e R-33 a R-38 fechados por commit; revisão por agente diferente do implementador (outro CLI ou modelo quando disponível; senão, declarar); decisão do fundador.

### Módulo de investimento (fora do G1; a S7-08 é pré-requisito do beta)

- [ ] **S7-08** Flag `investment-guidance` no backend.
  - **Dep.:** D-02. **Risco:** R-24, R-09. **Necessária antes de qualquer exposição externa** (dependência do S10-04), não do G1.
  - **CA:** comportamento do PRD §12.4 em backend, API, frontend, explicações e `POST /contributions`; teste de integração prova que, com a flag desligada, POST /contributions responde 404 em cada estado de confiança e nenhuma resposta contém ticker do catálogo; esconder só na interface **não** atende. O teto por ativo (D-03) fica adiado.
- [ ] **S7-06** Concorrência do aporte: reserva única e exclusão sem deadlock.
  - **Dep.:** S7-02 (migration própria, a seguinte; nunca editar uma já aplicada). **Risco:** R-05, R-06. **Prioridade P2.**
  - **CA:** o usuário continua podendo ter várias RESERVE; o aporte não cria duplicata (marca de "reserva padrão" com índice único parcial **ou** trava no usuário); a migration trata duplicatas existentes antes do índice; `DELETE /me` trava as contas na mesma ordem do aporte; testes paralelos.
- [ ] **S7-09** Guardrail: limites semânticos (só se o LLM for religado).
  - **Dep.:** decisão do fundador de religar o LLM. **Risco:** R-10.
  - **CA:** enquanto o LLM estiver desligado (E-03), a tarefa fica registrada e não é executada.

## Sprint 8 — Production Readiness · portão G2

Objetivo: segurança, privacidade e operação para **qualquer** exposição externa, inclusive com dados fictícios (E-08). Preserva Docker Compose, Spring Boot, React, PostgreSQL e Nginx. **Sem deploy público sem autorização explícita.** Requisitos: PRD §12.5.

- [ ] **S8-01** CI no GitHub Actions: `./mvnw verify` (Testcontainers) e `npm test && npm run lint && npm run build` em todo push e PR. **Dep.:** G1. **Risco:** R-12. **CA:** workflow versionado; falha bloqueia o merge; nenhum segredo no workflow. Publicar exige push autorizado.
- [ ] **S8-02** Varredura de dependências vulneráveis (Maven e npm) no CI, com política de exceção. **Dep.:** S8-01. **CA:** relatório no CI; crítica falha o build ou tem exceção justificada.
- [ ] **S8-03** Prazos e fallback nas integrações externas (cotações, BCB, LLM); `proxy_read_timeout` volta a 30 s. **Risco:** R-11, R-23. **CA:** testes com provedor lento e fora do ar; `/plan/today` dentro do prazo nos dois casos.
- [ ] **S8-04** Proteção contra abuso: limite de tentativas em login e cadastro e limite geral por cliente, com lista de proxies confiáveis. **Risco:** R-14, R-17. **CA:** teste de integração; `X-Forwarded-For` forjado não burla o limite; o limite também cobre `POST /auth/register`, porque o cadastro revela se o e-mail existe (decisão do fundador de 08/12/2026: manter a mensagem clara e conter a enumeração pelo limite).
- [ ] **S8-05** HTTPS obrigatório (HSTS, redirecionamento), CSP e **bloqueio de HTTP direto**. **Risco:** R-16. **CA:** CSP sem violação no navegador; varredura externa confirma que só o 443 do proxy responde (o Docker publica portas por fora do ufw).
- [ ] **S8-06** Reautenticação com senha para operações sensíveis (`DELETE /me`). **Risco:** R-15. **CA:** senha errada → nada apagado; teste de integração; frontend pede a senha.
- [ ] **S8-07** Backup cifrado e restauração segura. **Dep.:** S8-12. **Risco:** R-13. **CA:** backup cifrado fora do host com acesso restrito; restauração em ambiente limpo validada por somas de controle por conta, teste de fumaça da aplicação e prova de que **usuários excluídos depois do backup não voltam** (registro de exclusões, só com IDs pseudônimos, reaplicado depois da restauração, e testado); RPO e RTO medidos.
- [ ] **S8-08** Monitoramento de disponibilidade e métricas técnicas sem PII; JWT com o banco fora → 503 controlado. **Risco:** R-19, R-20. **CA:** teste no estilo do `LogPrivacyIT` para métricas; alerta testado.
- [ ] **S8-09** Teste de carga e p95 do plano em três regimes: cache quente, cache frio e provedor fora. **Dep.:** S8-03. **Risco:** R-11, R-18. **CA:** cenário, ferramenta, máquina, SHA e resultados registrados; a hipótese de p95 < 3 s é confirmada ou refutada (as duas são resultados válidos).
- [ ] **S8-10** Runbook de deploy e rollback + ambiente do beta (D-06) com custo estimado. **CA:** testado num ambiente descartável; deploy real só com autorização.
- [ ] **S8-12** *(novo)* Inventário de dados pessoais, minimização, política de retenção, política de privacidade e termos do beta, base legal e canal do titular; exclusão estendida a backups, logs e métricas. **Risco:** R-25. **CA:** inventário por campo (dado, finalidade, onde fica, retenção, como se apaga); nenhum dado coletado sem finalidade; aprovado pelo fundador; sem declarar conformidade jurídica.
- [ ] **S8-13** *(novo)* Plano de resposta a incidentes: responsável (D-10), classificação, contenção, critério e prazo de comunicação, registro pós-incidente e regra de pausa do beta (PRD §12.6). **CA:** simulação de mesa de um incidente executada e registrada.
- [ ] **S8-11** Portão G2: checklist do PRD §13.1 e §12.5 com evidências e decisão do fundador. **Dep.:** S8-01 a S8-10, S8-12 e S8-13.

## Sprint 9 — Frictionless Experience · portão G3

Objetivo: verificar, com o menor esforço, se as pessoas entendem o valor do diagnóstico, **antes** de implementar (E-06).

- [ ] **S9-01** Protótipo de validação do Quick Scan: roteiro ou protótipo navegável com **dados fictícios** (sem backend), mostrando premissas, limitações, horizonte (até o próximo salário) e a diferença entre estimativa e cálculo completo. **Dep.:** A-DOC (independe do A-INV, do G1 e do G2, porque não toca o produto). Só em sessões presenciais ou locais, sem exposição pública (PRD §13.2). **Risco:** R-27.
  - **CA:** roteiro aprovado pelo fundador; nenhum dado pessoal coletado além do consentimento da sessão.
- [ ] **S9-02** Sessões de validação (5 a 8 pessoas). **Dep.:** S9-01. **CA:** para cada sessão, tempo até entender o resultado, explicação nas palavras da pessoa e confusões observadas; conclusões limitadas a usabilidade e compreensão (PRD §12.6).
- [ ] **S9-03** Decisão: implementar, ajustar ou abandonar o Quick Scan, com base na S9-02. **CA:** decisão do fundador registrada no PRD §11.
- [ ] **S9-04** *(condicionada à S9-03)* Especificação e implementação: endpoint anônimo sem estado (depende de S8-04 e G2 para exposição) e tela. Compartilha só a matemática realmente comum com o motor (E-06); nada persistido; logs sem valores. **Risco:** R-28.
- [ ] **S9-05** Modo demonstração com dados 100% fictícios, gerados de forma determinística e com reset automático. Absorve o item "Modo Demo / Guest" do backlog. **Dep.:** G1 (mostra o contrato de confiança real); compartilhar o link (exposição externa) exige G2 (E-08).
- [ ] **S9-06** Portão G3: evidências separando o que foi visto em protótipo do que foi visto em funcionalidade implementada.

## Sprint 10 — Private Beta · portão G4 (parte 1)

Objetivo: validar a utilidade real, dentro das conclusões admissíveis do PRD §12.6. Todas as metas são hipóteses.

- [ ] **S10-01** Protocolo do beta: recrutamento (~20 pessoas), consentimento específico do experimento, critérios de exclusão de participante e a regra de pausa por incidente crítico. Usa os documentos da S8-12. **Dep.:** S8-12.
- [ ] **S10-02** Instrumentação mínima conforme o §12.6 (definição, denominador e janela de cada medida). **Dep.:** D-05. **Risco:** R-29. **CA:** só contadores agregados e ID pseudônimo; teste provando que nenhum valor financeiro sai nos eventos.
- [ ] **S10-03** Roteiro de entrevistas (≥ 10), cobrindo separadamente: usabilidade, compreensão, utilidade recorrente, retenção, intenção declarada de pagamento. **CA:** perguntas abertas e não indutoras; registro anonimizado.
- [ ] **S10-04** Rodada 1 (dados fictícios). **Dep.:** G1, G2, G3, S7-08 com a flag desligada, S10-01 a S10-03, ambiente publicado (S8-10) com autorização de deploy (E-05). **Conclusões admissíveis:** usabilidade e compreensão, nada além.
- [ ] **S10-05** Rodada 2 (dados reais), só com autorização explícita do fundador depois da rodada 1. **Conclusões admissíveis:** indícios de utilidade recorrente e retenção D7.
- [ ] **S10-06** Relatório: cada indicador contra a hipótese, com denominador, janela e a conclusão admissível; incidentes e pausas.

## Sprint 11 — Strategic Evaluation · portão G4 (parte 2)

- [ ] **S11-01** Consolidar as evidências e propor GO / ITERATE / PIVOT / NO-GO **para a rodada realizada**; o fundador decide; registro no PRD §11. Nenhuma funcionalidade nova é autorizada automaticamente.
- [ ] **S11-02** Revisar o escopo congelado (PRD §0.4), o módulo de investimento (parecer jurídico?) e o `RISKS.md` à luz da decisão.

---

## Backlog

- [x] Estabilizar o cenário de recorrência em `CashflowIT.cacheIsInvalidatedOnWrites` (manutenção de testes pré-Sprint 7).

- [ ] `P2` Estabilizar a asserção de horizonte em `CashflowIT.computesFromEstimatesAndIgnoresReserveAccount`. De 04/12/2026 até 05/01/2027 são 32 dias, mas o teste exige no máximo 31. Achado da revisão do teste de cache.

- [ ] `P3` Resumo de Transações: `TRANSFER` entre contas do próprio usuário (ex.: corrente → reserva) conta como saída e como entrada, como o pagamento de fatura contava antes de 08/12/2026. Achado da revisão do 5º erro do teste manual.
- [ ] `P3` Resumo de Transações: com um cartão cadastrado mas sem o extrato dele importado, o pagamento de fatura da corrente sai de Saídas e as compras não aparecem (a página subestima as saídas). Afeta só o resumo da página, não o Saldo Livre. Ligar ao critério de "cartão sem dados" da S7-10.

- [ ] `P3` Início: ao voltar com os dados vencidos (mais de 30 s), o plano e o simulador somem durante a atualização ("Atualizando seu plano…") e o valor escolhido no simulador se perde. É coerente com a falha segura (plano em dia com o Saldo Livre, 10/12/2026), mas é uma regressão de experiência: guardar o estado do simulador fora do cartão. Achado menor da revisão.
- [ ] `P3` Início: as regiões `role="status"`/`role="alert"` do plano entram no DOM já preenchidas; alguns leitores de tela não as anunciam. Manter a região montada e trocar só o texto. Achado menor da revisão de 10/12/2026.
- [ ] `P2` `POST /contributions` não confere se os itens correspondem ao Saldo Livre atual: só a interface impede confirmar um plano desatualizado (10/12/2026). Tratar com a S7-06/S7-10.

- [ ] `P3` Onboarding, passo dos gastos: o placeholder `0,00` do `MoneyField` faz um campo vazio parecer "0", mas vazio = não informado e 0 = não gasto (10/12/2026). Usar placeholder neutro ou dica explicando a diferença. Achado menor da revisão.

- [ ] `P1` **Várias datas de renda (vale + salário)** *(R-40, pedido do fundador em 08/12/2026)*. Permitir mais de um pagamento por mês, com dia e valor de cada um (ex.: vale no dia 20 e restante no dia 5), para o horizonte do Saldo Livre ir até a próxima entrada sabendo quanto entra, sem perder as obrigações até o pagamento seguinte. Mexe no motor, numa migration e nas telas; precisa de decisão de produto (PRD §11) antes de entrar numa sprint. **CA mínimo:** teste de borda com o vale no meio do ciclo, mostrando que o Saldo Livre nunca fica maior do que com um único dia (o do pagamento principal); migração dos perfis atuais sem inventar uma segunda data.

Itens descobertos antes do reset (texto original preservado). A marca à frente diz para onde cada um foi. `→ S7-0n` = absorvido pela tarefa (feche aqui quando ela fechar). `P1`–`P3` = continua no backlog com essa prioridade.

- [ ] `P3` Onboarding: depois de um conflito de saldo (409), preencher o campo com o saldo atual, para evitar que a pessoa avance sem querer com o valor antigo. Achado da revisão do achado 1 do Codex (08/12/2026).
- [ ] `P3` Onboarding: entre tentativas, mudar o nome do cartão cria um segundo cartão, e mudar o valor da reserva é ignorado, porque a reserva já existe. Anterior à correção do R-33; achado da mesma revisão.
- [ ] `P3` `PUT /accounts/{id}` sem mudança (corpo `{}` ou valores iguais) responde 200 e publica `FinancialDataChanged` à toa (invalida o cache do Saldo Livre). Publicar só se algo mudou. Achado da revisão do achado 3 do Codex (08/12/2026).
- [ ] `P3` Corpo JSON inválido (ex.: decimal enviado como número) responde 400 com o detalhe genérico do Spring ("Failed to read request"), em inglês e sem o campo. Sobrescrever `handleHttpMessageNotReadable` com mensagem em português, sem repetir a entrada. Achado da revisão do achado 5 do Codex (08/12/2026).
- [ ] `P3` Permitir ao usuário escolher as categorias essenciais (hoje fixas em GROCERIES, MEALS, TRANSPORT e HEALTH).
- [ ] `P3` Feriados estaduais e municipais no calendário bancário (exige a UF/cidade no perfil).
- [ ] `→ S7-04` Reconhecer como duplicada a mesma transação importada por CSV e por OFX.
- [ ] `P3` Endpoint de leitura da carteira (`GET /portfolio`) com posições a valor de mercado (hoje só via plano).
- [ ] `P3` Marcação a mercado da renda fixa (hoje vale o custo).
- [ ] `→ S7-03` OFX gerado no mesmo dia, mas antes do Pix de um aporte confirmado, substitui o saldo pelo valor pré-aporte (o importador **substitui** o saldo pelo LEDGERBAL, nunca soma transações, então não há dupla dedução). Estratégia proposta: guardar `balance_source`/`balance_as_of` com hora e só aceitar LEDGERBAL com `DTASOF` (data e hora) posterior ao último ajuste manual ou de aporte. *(Auditoria de 2026-12-03: o problema também apaga lançamentos manuais, não só aportes. Ver R-02.)*
- [ ] `→ módulo de investimento (D-03 adiada)` Primeiro aporte em renda variável com valor alto pode ir inteiro para um único ativo (o teto setorial é regra de convergência, e com < 4 setores não limita). Avaliar um teto por ativo no aporte (ex.: máx. 50% do bucket de RV) — exige decisão de produto.
- [ ] `P3` Expectativa de IPCA via Focus/BCB em vez do valor fixo configurável (4%).
- [ ] `P3 · congelado até G4` Modo Simulação (carteira virtual sem dinheiro real): flag `simulated` em posições e aportes para iniciantes testarem o plano sugerido acompanhando cotações reais da B3/BCB antes de abrir conta em corretora.
- [ ] `P3 · congelado até G4` Simulador de queda e diversificação em reais: botão "E se o mercado cair?" (exibindo a oscilação em R$, não só em %) e comparativo visual entre concentrar em 1 ação isolada vs. seguir a cesta diversificada.
- [ ] `P3` Alocador expor o **motivo** do R4 por ativo (cota maior que o valor × setor no teto × sem cotação). Hoje a explicação usa um texto neutro quando R3 e R4 disparam juntos, porque `accumulatingFor` pode citar um ativo pulado pelo teto.
- [ ] `P3` Explicação por LLM: cota diária e cache estão em memória (zeram no restart e valem por instância). Com mais de uma instância, mover para Redis/banco.
- [ ] `→ S7-09` Guardrail: nomes de empresas ("Petrobras") e números por extenso ("sessenta") não são detectáveis por regex. Mitigado pelo system prompt e pela lista de frases. Avaliar uma lista de nomes do catálogo/empresas da B3.
- [ ] `→ S7-09` Guardrail: frases negadas ("o retorno não é garantido") são rejeitadas (lado seguro). Se a taxa de `GUARDRAIL_PHRASE` ficar alta, permitir as formas negadas.
- [ ] `→ S8-08` Validador de JWT com o banco fora do ar e cache frio: a exceção escapa do filtro e vira 500 pelo `/error`, com a stack trace logada pelo Tomcat (sem PII, mas fora do formato do `GlobalExceptionHandler`). Decidir se vira 503 controlado (não 401, que desloga o usuário).
- [ ] `P3` `CashflowService.generations` e a cota de IA podem recriar a entrada (UUID + contador) de um usuário apagado se uma requisição já autenticada chegar logo após a exclusão. Vazamento mínimo de memória; trocar por Caffeine com `expireAfterAccess`.
- [~] `→ S8-06` Confirmação da exclusão de conta no frontend: botão em Configurações + digitar EXCLUIR feitos (S6-01). Falta a reautenticação com senha antes do `DELETE /me` (exige endpoint no backend).
- [ ] `P2` Status das contas fixas vem de uma derivação no frontend (lista de pendentes do Saldo Livre + ciclo, espelhando o `BillReconciler`). Expor `status` por conta no backend (ex.: `GET /bills?withStatus`) e apagar `lib/billStatus.ts`. *(Rever junto com a S7-07, que muda a regra de vencidas.)*
- [ ] `P3` Busca de transações por texto é feita no frontend sobre as 200 mais recentes (limite do `MAX_PAGE_SIZE`). Adicionar `q` ao `GET /transactions`.
- [ ] `→ S8-03` Prazo total para as cotações em `QuoteService`/`BrapiClient` (ex.: 10 s; ao estourar, usar o snapshot `stale=true`). Com `BRAPI_BATCH_SIZE=1`, a Brapi lenta e o cache frio, o `/plan/today` pode levar minutos (até 3 tentativas × 5 s por ticker), e falhas não entram em cache. Hoje é mitigado no Nginx com `proxy_read_timeout 120s` só nessa rota; depois do prazo, voltar para 30 s.
- [ ] `→ S8-05` Content-Security-Policy no Nginx (`default-src 'self'; style-src 'self' 'unsafe-inline'` por causa do Recharts...). Exige teste no navegador.
- [ ] `→ S8-04` Confiança nos `X-Forwarded-*`: o Nginx anexa o `X-Forwarded-For` e preserva o `X-Forwarded-Proto` recebido (para funcionar atrás de um proxy TLS). Hoje nada usa o IP ou o esquema do cliente; qualquer regra futura por IP (rate limit) exige rever isso.
- [ ] `→ S8-09` Heap do backend em 70% de 1 GB: sob carga, metaspace + threads podem estourar o limite do cgroup (OOM kill em vez de `OutOfMemoryError`). Medir; se preciso, baixar para 60–65% ou limitar `server.tomcat.threads.max`.
- [ ] `→ S9-01..S9-05` Modo Demo / Guest em 1 clique: perfil temporário pré-populado ou diagnóstico rápido de 4 perguntas sem cadastro/CSV para enviar o link no WhatsApp e validar com amigos.
- [ ] `→ S7-02 (D-01)` **Lançamento no mesmo dia da confirmação do saldo (decisão de produto).** Hoje ajusta (regra inclusiva). Se a pessoa informou o saldo às 18h já contando o almoço das 12h e depois lança o almoço com a data de hoje, ele é descontado duas vezes. O mesmo vale para um OFX do dia seguido do lançamento manual da mesma compra. `occurredOn` não tem hora. Opções: perguntar no formulário quando a data for o dia da confirmação (flag `adjustBalance` no POST) ou guardar a hora do lançamento.
- [ ] `→ S7-04` Casar lançamento manual com o mesmo gasto importado depois por CSV/OFX (mesma conta, data e valor). Hoje ficam duas transações: o saldo não é afetado, mas o histórico por categoria conta em dobro e deixa a projeção de essenciais pessimista.
- [ ] `→ S7-02` Devolver `balanceAdjusted` na resposta do `POST /transactions`. Hoje a mensagem "Saldo da conta atualizado" é deduzida no frontend a partir da lista de contas em cache e pode errar se um OFX importado em outra aba mudou a data de confirmação.
- [ ] `→ S7-06` Dois primeiros aportes simultâneos sem conta de reserva podem criar duas reservas: o `FOR UPDATE` trava as linhas existentes, mas não enxerga a reserva que a outra transação inseriu. Opções: índice único parcial (um RESERVE por usuário, via migration nova) ou trava no usuário.
- [ ] `→ S7-06` `DELETE /me` concorrente com um aporte do mesmo usuário pode dar deadlock: o cascade apaga as contas na ordem física da tabela, e o aporte trava por id. O Postgres aborta uma das transações, então não corrompe nada, mas devolve um 500 esporádico. Opção: travar as contas por id antes do delete.
- [ ] `→ S7-05` *(novo, auditoria de 2026-12-03)* A cobertura do histórico usa a transação mais antiga do usuário em qualquer conta (`findEarliestOccurredOn`); um lançamento antigo isolado subestima os essenciais. Ver R-04.
- [ ] `→ S7-07` *(novo, auditoria de 2026-12-03)* Conta fixa vencida num ciclo anterior e não paga sai de C na virada do ciclo (`BillReconciler` filtra por `[cycleStart, nextPayday]`). Ver R-07.
- [ ] `→ S7-12` *(novo, RESET-002)* Editar a conta reenvia o saldo e o sobrescreve (R-33). Ainda não corrigido.
- [ ] `→ S7-03` *(novo, RESET-002)* OFX sem identidade nem moeda; arquivos com vários extratos são mesclados (R-34). Ainda não corrigido.
- [ ] `→ S7-13` *(novo, RESET-002)* Sem idempotência em lançamento manual e aporte (R-35). Ainda não corrigido.
- [ ] `P3` *(novo, auditoria de 2026-12-03)* PRD §5.1 cita um "guia de compra passo a passo" que não foi implementado. Implementar só se o beta mostrar necessidade.
