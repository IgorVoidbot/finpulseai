# TASKS — FinPulse AI

> **Próxima tarefa executável: S7-01** (reproduzir os defeitos de integridade e decidir o modelo do saldo). Pronta tecnicamente; **só começa com autorização do fundador** (`AGENTS.md`, protocolo).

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

1. **Sprint 7, Financial Integrity (P0)** → portão G1 (PRD §13)
2. **Sprint 8, Production Readiness** → G2
3. **Sprint 9, Frictionless Experience** → G3
4. **Sprint 10, Private Beta** e **Sprint 11, Strategic Evaluation** → G4
5. Backlog P2/P3, só se uma sprint o puxar ou depois do G4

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

## Sprint 7 — Financial Integrity (P0) · portão G1

Objetivo: o Saldo Livre nunca sai otimista por defeito de dados e todo valor é rastreável. Requisitos RF-I1 a RF-I8 (PRD §12). Restrição: menor solução suficiente; partidas dobradas **não** (PRD §0.6 E-02).

- [ ] **S7-01** Reproduzir os defeitos de integridade e decidir o modelo do saldo (ADR-001).
  - **Dep.:** nenhuma. **Risco:** R-01, R-02, R-04, R-07 (e R-03, R-05, R-06 como bônus).
  - **Escopo:** (a) testes de caracterização em `backend/src/test` que reproduzem cada defeito: OFX do mesmo dia apagando delta manual posterior e o caminho (b) do R-02 (confirmação gravada como `Instant.now()` em vez do `DTASOF`); um lançamento antigo isolado deixando a média de essenciais subestimada (R-04); conta fixa e fatura vencidas no ciclo anterior sumindo de C/F (R-07). Para o R-01, que é uma ambiguidade de modelo, um teste que **documenta** o comportamento atual (verde, sem afirmar qual é o certo). O teste de regressão do R-01 fica para a S7-02, depois da D-01. Os testes que confirmam um defeito entram com `@Disabled("R-xx: reproduz defeito; habilitar na S7-0n")`, para a suíte continuar verde. (b) `docs/adr/ADR-001-modelo-do-saldo.md` comparando ao menos três alternativas: (1) instante de referência + origem do saldo + tabela de ajustes; (2) saldo derivado de eventos; (3) partidas dobradas. Escolher pelo critério "menor solução que satisfaz RF-I1 a RF-I8", com o esquema da migration V3 proposto (sem aplicar) e a resposta proposta para a D-01.
  - **Fora do escopo:** qualquer mudança em `src/main`.
  - **Arquivos prováveis:** `backend/src/test/java/com/finpulse/{transaction,ingestion,cashflow,engine/cashflow}/*`, `docs/adr/ADR-001-modelo-do-saldo.md`.
  - **CA:** R-02 (a e b), R-04 e R-07 (contas fixas e faturas) têm testes que, habilitados, falham no código atual (saída anexada ao `PROGRESS.md`); R-01 tem teste de caracterização documentando a ambiguidade; a ADR lista as alternativas, os custos, a escolha e o que fica explicitamente de fora; `./mvnw verify` verde; nenhuma linha em `src/main` alterada (`git diff --stat`); revisão do `reviewer` sobre os testes e a ADR; D-01 apresentada ao fundador.

- [ ] **S7-02** Referência temporal e origem do saldo + registro de ajustes (migration V3).
  - **Dep.:** S7-01, D-01 decidida. **Risco:** R-01, R-08.
  - **CA:** migration nova (nenhuma editada) com instante de referência e origem do saldo e uma tabela de ajustes imutável; toda escrita de saldo (informado, OFX, manual, aporte) grava origem, instante e ajuste na mesma transação; teste de propriedade "saldo confirmado + Σ ajustes posteriores = saldo persistido"; testes de R-01 habilitados e verdes; lock e ordem de lock da S6-03 preservados; isolamento por usuário; `UserDeletionIT` continua provando o CASCADE da nova tabela; revisão independente APROVADO.

- [ ] **S7-03** OFX não sobrescreve estado mais novo.
  - **Dep.:** S7-02. **Risco:** R-02.
  - **CA:** OFX só substitui o saldo se o seu instante de referência (`DTASOF` com hora; sem hora, regra conservadora definida na ADR) for posterior ao último ajuste; caso contrário, importa as transações, mantém o saldo e devolve um motivo no resultado da importação; a confirmação aceita guarda o instante do `DTASOF`, não o da importação; testes de R-02 (a e b) habilitados e verdes; reimportar o mesmo arquivo continua idempotente.

- [ ] **S7-04** Conciliação entre fontes (manual × CSV × OFX).
  - **Dep.:** S7-02. **Risco:** R-03.
  - **CA:** regra determinística de casamento (mesma conta, valor exato, data dentro de uma janela definida, uma correspondência no máximo) documentada; um casamento marca a transação como conciliada e não duplica o histórico nem o saldo; casamento ambíguo **não** é automático e vira motivo de `LIMITED` (S7-10); testes cobrem duas compras legítimas idênticas no mesmo dia (não podem sumir).

- [ ] **S7-05** Cobertura real do histórico.
  - **Dep.:** S7-01. **Risco:** R-04.
  - **CA:** a base da média de essenciais vem da cobertura por conta (período coberto por importação ou lançamento), não da transação mais antiga; conta sem cobertura nos últimos 30 dias não conta como "histórico completo"; o motor continua puro e com as bordas do PRD §6.2.4; teste de R-04 habilitado e verde; aviso ao usuário explica a base usada.

- [ ] **S7-06** Concorrência: reserva única e exclusão sem deadlock.
  - **Dep.:** S7-02 (a migration desta tarefa é a seguinte, V4; nunca editar a V3). **Risco:** R-05, R-06.
  - **CA:** o usuário continua podendo ter várias contas RESERVE (`AccountService.create` permite e o `PlanService` soma todas); o aporte deixa de criar reservas duplicadas por uma marca de "reserva padrão" com índice único parcial **ou** por trava na linha do usuário (decidir na tarefa); se for migration, ela trata duplicatas já existentes antes de criar o índice (senão o Flyway falha e a aplicação não sobe); o aporte trata o conflito sem erro ao usuário; `DELETE /me` trava as contas na mesma ordem do aporte antes do delete; testes paralelos reproduzem o problema sem a correção e passam com ela.

- [ ] **S7-07** Compromissos vencidos e acumulados.
  - **Dep.:** S7-01 (confirmação do R-07). **Risco:** R-07.
  - **CA:** conta fixa vencida e não paga de ciclos anteriores continua em C (com aviso e um limite de ciclos para trás definido na tarefa) até ser conciliada ou dispensada pelo usuário; o mesmo vale para faturas; regra registrada no PRD §11; testes de virada de ciclo, de mês e de ano.

- [ ] **S7-08** Concentração no primeiro aporte e exibição de tickers.
  - **Dep.:** D-02 e D-03 decididas. **Risco:** R-09, R-24.
  - **CA:** *feature flag* que mostra o plano só por classe (sem ticker) e fica desligada no beta, se a D-02 for aprovada; teto por ativo no aporte, se a D-03 for aprovada, mantendo a conservação exata do alocador (teste de propriedade dos 3.000 cenários verde); snapshots de explicação atualizados.

- [ ] **S7-09** Guardrail: limites semânticos (só se o LLM for religado).
  - **Dep.:** decisão do fundador de religar o LLM. **Risco:** R-10.
  - **CA:** enquanto o LLM estiver desligado (E-03), a tarefa fica registrada e **não** é executada. Se for executada: lista de nomes do catálogo/empresas, números por extenso e conjunto de casos adversariais versionados, com taxa de rejeição medida.

- [ ] **S7-10** Financial Confidence Engine.
  - **Dep.:** S7-02, S7-03, S7-04, S7-05, S7-07. A tarefa propõe os limiares e só fecha depois da D-04. **Risco:** contribui para todos os R-01 a R-08.
  - **CA:** motor Java puro com estados HIGH / LIMITED / INSUFFICIENT e lista de motivos (código + texto), sem percentual; fatores e limiares do PRD §12.2 documentados como heurísticas; `INSUFFICIENT` faz a API omitir o plano de aporte (falha segura) e o frontend explica o que falta; testes de cada fator, de combinação e de fronteira; snapshot anônimo, sem PII.

- [ ] **S7-11** Portão G1: revisão independente e decisão.
  - **Dep.:** S7-02 a S7-08 e S7-10 (S7-09 só se executada).
  - **CA:** checklist do G1 (PRD §13) item a item com evidência; revisão por agente diferente do implementador (outro CLI/modelo quando disponível; senão, declarar a limitação); `RISKS.md` sem P0 aberto; decisão GO/NO-GO do fundador registrada.

## Sprint 8 — Production Readiness · portão G2

Objetivo: infraestrutura segura para beta privado. Preserva Docker Compose, Spring Boot, React, PostgreSQL e Nginx. **Sem deploy público sem autorização explícita.**

- [ ] **S8-01** CI no GitHub Actions: `./mvnw verify` (Testcontainers) e `npm test && npm run lint && npm run build` em todo push e PR. **Dep.:** G1. **Risco:** R-12. **CA:** workflow versionado; falha bloqueia o merge; tempo do pipeline registrado; nenhum segredo no workflow. Publicar o workflow exige push, que depende de autorização.
- [ ] **S8-02** Varredura de dependências vulneráveis (Maven e npm) no CI, com política de exceção documentada. **Dep.:** S8-01. **CA:** relatório no CI; vulnerabilidade crítica falha o build ou tem exceção justificada.
- [ ] **S8-03** Prazos e fallback nas integrações externas: prazo total para cotações (ex.: 10 s → snapshot `stale=true`), BCB e LLM; `proxy_read_timeout` de volta a 30 s. **Risco:** R-11, R-23. **CA:** teste com provedor lento e fora do ar; `/plan/today` responde dentro do prazo nos dois casos.
- [ ] **S8-04** Proteção contra abuso: limite de tentativas em login/cadastro e limite geral por cliente, com lista de proxies confiáveis para `X-Forwarded-For`. **Risco:** R-14, R-17. **CA:** teste de integração do limite; cabeçalho forjado não burla o limite; sem dependência nova sem justificativa no PRD §11.
- [ ] **S8-05** HTTPS obrigatório (HSTS, redirecionamento) e Content-Security-Policy no Nginx. **Risco:** R-16. **CA:** CSP testada no navegador sem violação (Recharts incluso); headers conferidos por teste automatizado ou script.
- [ ] **S8-06** Reautenticação com senha em operações sensíveis (`DELETE /me`, troca de senha quando existir). Fecha o item `[~]` do backlog. **Risco:** R-15. **CA:** sem a senha correta → 401/403 sem apagar nada; teste de integração; frontend pede a senha.
- [ ] **S8-07** Backup automatizado do Postgres + **teste de restauração** documentado e executado. **Risco:** R-13. **CA:** backup cifrado fora do host; restauração em ambiente limpo comprovada com contagem de linhas; RPO e RTO medidos.
- [ ] **S8-08** Monitoramento de disponibilidade e métricas técnicas sem PII (latência, erros, status das integrações); JWT com banco fora → 503 controlado. **Risco:** R-19, R-20. **CA:** nenhuma métrica com valor, descrição, e-mail ou ID de usuário (teste no estilo do `LogPrivacyIT`); alerta de indisponibilidade testado.
- [ ] **S8-09** Teste de carga e medição de p95 do plano em três regimes: cache quente, cache frio e provedor externo fora. Ajuste do heap. **Dep.:** S8-03. **Risco:** R-11, R-18. **CA:** cenário, ferramenta, máquina e resultados registrados; meta-hipótese p95 < 3 s confirmada ou refutada (as duas são resultados válidos).
- [ ] **S8-10** Runbook de deploy e rollback + escolha do ambiente do beta (D-06) com custo estimado. **CA:** passo a passo testado num ambiente descartável; custo mensal estimado contra a meta de ~R$ 100; deploy real só com autorização.
- [ ] **S8-11** Portão G2: checklist do PRD §13 com evidências e decisão do fundador.

## Sprint 9 — Frictionless Experience · portão G3

Objetivo: entender o benefício principal em até 60 s (hipótese).

- [ ] **S9-01** Especificação do **FinPulse Quick Scan**: perguntas (saldo disponível, compromissos até o próximo salário, essenciais previstos, data do salário), margem, resultado, premissas e limitações, texto de "estimativa × cálculo completo". **Dep.:** G1. **Risco:** R-27. **CA:** fluxo e textos aprovados pelo fundador; reutiliza o `SafeToInvestEngine` (PRD §0.6 E-06); nenhum plano de ativos no Quick Scan.
- [ ] **S9-02** Endpoint anônimo e sem estado do Quick Scan. **Dep.:** S9-01, S8-04. **Risco:** R-28. **CA:** nada persistido; logs sem valores; limite por cliente; testes de borda do motor reaproveitados; isolamento não se aplica (sem dados armazenados), o que fica documentado.
- [ ] **S9-03** Tela do Quick Scan + convite opcional para a experiência completa. **Dep.:** S9-02. **CA:** funciona sem cadastro; resultado marcado como estimativa; acessível (teclado, contraste AA); testes de frontend.
- [ ] **S9-04** Modo demonstração com dados 100% fictícios (substitui o item "Modo Demo / Guest" do backlog). **CA:** nenhum dado real; dados gerados de forma determinística; sem escrita fora do usuário demo; reset automático.
- [ ] **S9-05** Medição do tempo até o primeiro diagnóstico em sessões observadas (sem coletar PII). **CA:** método registrado; resultado por sessão; mediana e pior caso.
- [ ] **S9-06** Portão G3.

## Sprint 10 — Private Beta · portão G4 (parte 1)

Objetivo: validar a utilidade real. Começa com dados fictícios (E-04). Todas as metas são hipóteses.

- [ ] **S10-01** Protocolo do beta: recrutamento (~20 pessoas), consentimento, política de privacidade e termos do beta, base legal (LGPD), canal do titular, critérios de exclusão de participante. **Risco:** R-25. **CA:** documentos aprovados pelo fundador; nenhum dado real antes da S10-05.
- [ ] **S10-02** Instrumentação mínima: conclusão do onboarding, retorno em D7, tempo até o primeiro diagnóstico e incidentes financeiros. **Dep.:** D-05. **Risco:** R-29. **CA:** cada indicador com definição operacional e fórmula; só contadores agregados e ID pseudônimo; teste provando que nenhum valor financeiro sai nos eventos.
- [ ] **S10-03** Roteiro de entrevistas (≥ 10): o problema existe? o produto resolve? a pessoa entende o resultado? voltaria? pagaria? o que gerou valor? **CA:** roteiro com perguntas abertas e não indutoras; registro anonimizado.
- [ ] **S10-04** Rodada 1 com dados fictícios (modo demonstração e Quick Scan). **Dep.:** G3, S10-01, S10-02, S10-03 e, com participantes externos, ambiente publicado (S8-10) com autorização de deploy (E-05).
- [ ] **S10-05** Portão para dados reais: G1 e G2 aprovados, S10-01 aprovado e autorização explícita do fundador. Rodada 2 com dados reais, se autorizada.
- [ ] **S10-06** Relatório do beta: indicadores medidos contra as hipóteses, achados qualitativos e incidentes.

## Sprint 11 — Strategic Evaluation · portão G4 (parte 2)

- [ ] **S11-01** Consolidar as evidências e propor GO / ITERATE / PIVOT / NO-GO com justificativa; o fundador decide; registrar no PRD §11. Nenhuma funcionalidade nova é autorizada automaticamente.
- [ ] **S11-02** Revisar o escopo congelado (PRD §0.4) e o `RISKS.md` à luz da decisão.

---

## Backlog

Itens descobertos antes do reset (texto original preservado). A marca à frente diz para onde cada um foi. `→ S7-0n` = absorvido pela tarefa (feche aqui quando ela fechar). `P1`–`P3` = continua no backlog com essa prioridade.

- [ ] `P3` Permitir ao usuário escolher as categorias essenciais (hoje fixas em GROCERIES, MEALS, TRANSPORT e HEALTH).
- [ ] `P3` Feriados estaduais e municipais no calendário bancário (exige a UF/cidade no perfil).
- [ ] `→ S7-04` Reconhecer como duplicada a mesma transação importada por CSV e por OFX.
- [ ] `P3` Endpoint de leitura da carteira (`GET /portfolio`) com posições a valor de mercado (hoje só via plano).
- [ ] `P3` Marcação a mercado da renda fixa (hoje vale o custo).
- [ ] `→ S7-03` OFX gerado no mesmo dia, mas antes do Pix de um aporte confirmado, substitui o saldo pelo valor pré-aporte (o importador **substitui** o saldo pelo LEDGERBAL, nunca soma transações, então não há dupla dedução). Estratégia proposta: guardar `balance_source`/`balance_as_of` com hora e só aceitar LEDGERBAL com `DTASOF` (data e hora) posterior ao último ajuste manual ou de aporte. *(Auditoria de 2026-12-03: o problema também apaga lançamentos manuais, não só aportes. Ver R-02.)*
- [ ] `→ S7-08` Primeiro aporte em renda variável com valor alto pode ir inteiro para um único ativo (o teto setorial é regra de convergência, e com < 4 setores não limita). Avaliar um teto por ativo no aporte (ex.: máx. 50% do bucket de RV) — exige decisão de produto.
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
- [ ] `→ S9-01..S9-04` Modo Demo / Guest em 1 clique: perfil temporário pré-populado ou diagnóstico rápido de 4 perguntas sem cadastro/CSV para enviar o link no WhatsApp e validar com amigos.
- [ ] `→ S7-02 (D-01)` **Lançamento no mesmo dia da confirmação do saldo (decisão de produto).** Hoje ajusta (regra inclusiva). Se a pessoa informou o saldo às 18h já contando o almoço das 12h e depois lança o almoço com a data de hoje, ele é descontado duas vezes. O mesmo vale para um OFX do dia seguido do lançamento manual da mesma compra. `occurredOn` não tem hora. Opções: perguntar no formulário quando a data for o dia da confirmação (flag `adjustBalance` no POST) ou guardar a hora do lançamento.
- [ ] `→ S7-04` Casar lançamento manual com o mesmo gasto importado depois por CSV/OFX (mesma conta, data e valor). Hoje ficam duas transações: o saldo não é afetado, mas o histórico por categoria conta em dobro e deixa a projeção de essenciais pessimista.
- [ ] `→ S7-02` Devolver `balanceAdjusted` na resposta do `POST /transactions`. Hoje a mensagem "Saldo da conta atualizado" é deduzida no frontend a partir da lista de contas em cache e pode errar se um OFX importado em outra aba mudou a data de confirmação.
- [ ] `→ S7-06` Dois primeiros aportes simultâneos sem conta de reserva podem criar duas reservas: o `FOR UPDATE` trava as linhas existentes, mas não enxerga a reserva que a outra transação inseriu. Opções: índice único parcial (um RESERVE por usuário, via migration nova) ou trava no usuário.
- [ ] `→ S7-06` `DELETE /me` concorrente com um aporte do mesmo usuário pode dar deadlock: o cascade apaga as contas na ordem física da tabela, e o aporte trava por id. O Postgres aborta uma das transações, então não corrompe nada, mas devolve um 500 esporádico. Opção: travar as contas por id antes do delete.
- [ ] `→ S7-05` *(novo, auditoria de 2026-12-03)* A cobertura do histórico usa a transação mais antiga do usuário em qualquer conta (`findEarliestOccurredOn`); um lançamento antigo isolado subestima os essenciais. Ver R-04.
- [ ] `→ S7-07` *(novo, auditoria de 2026-12-03)* Conta fixa vencida num ciclo anterior e não paga sai de C na virada do ciclo (`BillReconciler` filtra por `[cycleStart, nextPayday]`). Ver R-07.
- [ ] `P3` *(novo, auditoria de 2026-12-03)* PRD §5.1 cita um "guia de compra passo a passo" que não foi implementado. Implementar só se o beta mostrar necessidade.
