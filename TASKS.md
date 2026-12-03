# TASKS — FinPulse AI

Checklist executável. Regras:
- Marque `[x]` **somente** quando a tarefa atende à *Definição de Pronto* abaixo.
- Uma tarefa em andamento recebe `[~]` e o nome do agente/CLI. Ex.: `[~] (claude)`.
- Tarefas novas descobertas durante o trabalho entram em **Backlog descoberto**, no fim deste arquivo, e não no meio de uma sprint.

**Definição de Pronto (DoD):**
1. Código compila e `cd backend && ./mvnw verify` (e/ou `cd frontend && npm test && npm run build`) passa.
2. Testes cobrem o caminho feliz e as bordas exigidas pelo PRD §6.2.
3. Nenhuma violação das invariantes do PRD §6.2.
4. `PROGRESS.md` atualizado.
5. Commit feito no formato `S{n}-{nn}: descrição curta`.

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

## Backlog descoberto

- [ ] Permitir ao usuário escolher as categorias essenciais (hoje fixas em GROCERIES, MEALS, TRANSPORT e HEALTH).
- [ ] Feriados estaduais e municipais no calendário bancário (exige a UF/cidade no perfil).
- [ ] Reconhecer como duplicada a mesma transação importada por CSV e por OFX.
- [ ] Endpoint de leitura da carteira (`GET /portfolio`) com posições a valor de mercado (hoje só via plano).
- [ ] Marcação a mercado da renda fixa (hoje vale o custo).
- [ ] OFX gerado no mesmo dia, mas antes do Pix de um aporte confirmado, substitui o saldo pelo valor pré-aporte (o importador **substitui** o saldo pelo LEDGERBAL, nunca soma transações, então não há dupla dedução). Estratégia proposta: guardar `balance_source`/`balance_as_of` com hora e só aceitar LEDGERBAL com `DTASOF` (data e hora) posterior ao último ajuste manual ou de aporte.
- [ ] Primeiro aporte em renda variável com valor alto pode ir inteiro para um único ativo (o teto setorial é regra de convergência, e com < 4 setores não limita). Avaliar um teto por ativo no aporte (ex.: máx. 50% do bucket de RV) — exige decisão de produto.
- [ ] Expectativa de IPCA via Focus/BCB em vez do valor fixo configurável (4%).
- [ ] Modo Simulação (carteira virtual sem dinheiro real): flag `simulated` em posições e aportes para iniciantes testarem o plano sugerido acompanhando cotações reais da B3/BCB antes de abrir conta em corretora.
- [ ] Simulador de queda e diversificação em reais: botão "E se o mercado cair?" (exibindo a oscilação em R$, não só em %) e comparativo visual entre concentrar em 1 ação isolada vs. seguir a cesta diversificada.
- [ ] Alocador expor o **motivo** do R4 por ativo (cota maior que o valor × setor no teto × sem cotação). Hoje a explicação usa um texto neutro quando R3 e R4 disparam juntos, porque `accumulatingFor` pode citar um ativo pulado pelo teto.
- [ ] Explicação por LLM: cota diária e cache estão em memória (zeram no restart e valem por instância). Com mais de uma instância, mover para Redis/banco.
- [ ] Guardrail: nomes de empresas ("Petrobras") e números por extenso ("sessenta") não são detectáveis por regex. Mitigado pelo system prompt e pela lista de frases. Avaliar uma lista de nomes do catálogo/empresas da B3.
- [ ] Guardrail: frases negadas ("o retorno não é garantido") são rejeitadas (lado seguro). Se a taxa de `GUARDRAIL_PHRASE` ficar alta, permitir as formas negadas.
- [ ] Validador de JWT com o banco fora do ar e cache frio: a exceção escapa do filtro e vira 500 pelo `/error`, com a stack trace logada pelo Tomcat (sem PII, mas fora do formato do `GlobalExceptionHandler`). Decidir se vira 503 controlado (não 401, que desloga o usuário).
- [ ] `CashflowService.generations` e a cota de IA podem recriar a entrada (UUID + contador) de um usuário apagado se uma requisição já autenticada chegar logo após a exclusão. Vazamento mínimo de memória; trocar por Caffeine com `expireAfterAccess`.
- [~] Confirmação da exclusão de conta no frontend: botão em Configurações + digitar EXCLUIR feitos (S6-01). Falta a reautenticação com senha antes do `DELETE /me` (exige endpoint no backend).
- [ ] Status das contas fixas vem de uma derivação no frontend (lista de pendentes do Saldo Livre + ciclo, espelhando o `BillReconciler`). Expor `status` por conta no backend (ex.: `GET /bills?withStatus`) e apagar `lib/billStatus.ts`.
- [ ] Busca de transações por texto é feita no frontend sobre as 200 mais recentes (limite do `MAX_PAGE_SIZE`). Adicionar `q` ao `GET /transactions`.
- [ ] Prazo total para as cotações em `QuoteService`/`BrapiClient` (ex.: 10 s; ao estourar, usar o snapshot `stale=true`). Com `BRAPI_BATCH_SIZE=1`, a Brapi lenta e o cache frio, o `/plan/today` pode levar minutos (até 3 tentativas × 5 s por ticker), e falhas não entram em cache. Hoje é mitigado no Nginx com `proxy_read_timeout 120s` só nessa rota; depois do prazo, voltar para 30 s.
- [ ] Content-Security-Policy no Nginx (`default-src 'self'; style-src 'self' 'unsafe-inline'` por causa do Recharts...). Exige teste no navegador.
- [ ] Confiança nos `X-Forwarded-*`: o Nginx anexa o `X-Forwarded-For` e preserva o `X-Forwarded-Proto` recebido (para funcionar atrás de um proxy TLS). Hoje nada usa o IP ou o esquema do cliente; qualquer regra futura por IP (rate limit) exige rever isso.
- [ ] Heap do backend em 70% de 1 GB: sob carga, metaspace + threads podem estourar o limite do cgroup (OOM kill em vez de `OutOfMemoryError`). Medir; se preciso, baixar para 60–65% ou limitar `server.tomcat.threads.max`.
- [ ] Modo Demo / Guest em 1 clique: perfil temporário pré-populado ou diagnóstico rápido de 4 perguntas sem cadastro/CSV para enviar o link no WhatsApp e validar com amigos.
- [ ] **Lançamento no mesmo dia da confirmação do saldo (decisão de produto).** Hoje ajusta (regra inclusiva). Se a pessoa informou o saldo às 18h já contando o almoço das 12h e depois lança o almoço com a data de hoje, ele é descontado duas vezes. O mesmo vale para um OFX do dia seguido do lançamento manual da mesma compra. `occurredOn` não tem hora. Opções: perguntar no formulário quando a data for o dia da confirmação (flag `adjustBalance` no POST) ou guardar a hora do lançamento.
- [ ] Casar lançamento manual com o mesmo gasto importado depois por CSV/OFX (mesma conta, data e valor). Hoje ficam duas transações: o saldo não é afetado, mas o histórico por categoria conta em dobro e deixa a projeção de essenciais pessimista.
- [ ] Devolver `balanceAdjusted` na resposta do `POST /transactions`. Hoje a mensagem "Saldo da conta atualizado" é deduzida no frontend a partir da lista de contas em cache e pode errar se um OFX importado em outra aba mudou a data de confirmação.
- [ ] Dois primeiros aportes simultâneos sem conta de reserva podem criar duas reservas: o `FOR UPDATE` trava as linhas existentes, mas não enxerga a reserva que a outra transação inseriu. Opções: índice único parcial (um RESERVE por usuário, via migration nova) ou trava no usuário.
- [ ] `DELETE /me` concorrente com um aporte do mesmo usuário pode dar deadlock: o cascade apaga as contas na ordem física da tabela, e o aporte trava por id. O Postgres aborta uma das transações, então não corrompe nada, mas devolve um 500 esporádico. Opção: travar as contas por id antes do delete.
