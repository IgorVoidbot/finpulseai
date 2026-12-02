# Status de Desenvolvimento — FinPulse AI

> Protocolo: ao terminar uma tarefa ou antes de encerrar a sessão, **substitua** a seção "Estado atual" e **acrescente** uma linha no "Histórico". Detalhes em `AGENTS.md`.

## Estado atual

- **Fase:** MVP
- **Sprint atual:** Sprint 4 (em andamento)
- **Última tarefa concluída:** S4-04 (InvestmentPlanCard)
- **Próxima tarefa imediata:** S4-05 CompoundSimulatorChart com slider (frontend-engineer)
- **Status dos testes:** todos passando, `cd backend && ./mvnw verify` → 203 de unidade + 47 de integração (backend) · 51 testes (frontend) (2026-12-02)
- **Repositório:** `origin` = https://github.com/IgorVoidbot/finpulseai (branch `main`), um commit por tarefa.

### Notas da Sprint 4
- **S4-04:** `InvestmentPlanCard` lista os itens por classe, com ticker marcado como "exemplo", descrição, "N cotas × preço", selo de preço desatualizado, a sobra em liquidez com "juntando para", chips das regras (R0–R5) e a barra de progresso da reserva. A largura da barra é o **único** uso de `Number()`, documentado como apresentação. Explica o caso R0 e esconde o botão. `MarketStatus` mostra `market.warning` (BCB fora ou ativos sem cotação), `staleQuotes` e os indicadores, com marcação de último valor conhecido. "Já investi esse valor" pede confirmação inline e envia cotas + preço para renda variável e `amount` para renda fixa. Depois invalida `['safe-balance']` e `['plan']` (teste confirma o Saldo Livre recarregado). O aviso educacional fica sempre visível.
- **S4-03:** `SafeBalanceCard` mostra o valor em destaque, o próximo salário e D, e o raio-x (+ saldo, − faturas, − contas fixas, − essenciais, − margem, = Saldo Livre) com detalhes expansíveis (`<details>` nativo, acessível): faturas com selos "aberta"/"vencida", essenciais com a conta "R$ X/dia × D (base)". `WarningList` renderiza **todos** os avisos do backend ordenados por gravidade (danger → warning → info; empate pela ordem de `WARNING_TONES`). O déficit mostra "Faltam R$ X" e usa `role=alert`. Rótulos em PT ficam em `lib/labels.ts`.
- **S4-02:** `/boas-vindas` em 3 passos (salário e dia → contas, reserva e cartão opcional → estimativas de gasto essencial). **Não exige CSV/OFX.** Nada é gravado antes do último passo; no envio: `GET /accounts`, `PUT /profile`, depois cria ou atualiza a CHECKING (idempotente, não duplica se repetir), cria a RESERVE se > 0 e o cartão se marcado. `OnboardingGate` redireciona quando `onboardingComplete=false`. `lib/moneyInput.ts` converte o texto digitado ("4.500,00", "4500", "-120,50") na string canônica por manipulação de texto, sem float. "4.50" = R$ 4,50 (milhar exige 3 dígitos).
- **S4-01:** React 19.3, Vite 8, Tailwind 4 (`@tailwindcss/vite`), TanStack Query 5, React Router 8, Vitest 5 + Testing Library, ESLint 10 + typescript-eslint. **TypeScript fixado em ~6.0** (typescript-eslint exige < 6.1; o TS 7 ainda não tem lint) e **jsdom em ^29** (a 30+ exige Node 22.22.2; local é 22.22.1). Proxy do Vite: `/api` → `VITE_BACKEND_URL` (padrão :8080). `api/client.ts` converte ProblemDetail em `ApiError` (mensagem do backend ou fallback em PT por status, `fieldErrors`). 401 em rota autenticada → `clearSession` + logout automático; 401 em login/cadastro (`auth:false`) apenas mostra o erro. Token em memória + sessionStorage, com logout também na expiração. `lib/format.ts`: `Intl.NumberFormat('pt-BR')` recebendo a **string** decimal (decimal exato, sem float); o ESLint proíbe `parseFloat`. Backend: `CorsIT` cobre `CORS_ALLOWED_ORIGINS` (permitida → 200 com header; desconhecida → 403).

### Notas da Sprint 3
- **Checagens pré-S4:** (1) o importador **não soma** transações ao saldo: o CSV nunca altera `balance`; o OFX substitui pelo `LEDGERBAL` (absoluto) se o `DTASOF` não for anterior à última atualização. Logo o Pix do aporte no extrato não debita duas vezes. Caso raro no backlog: OFX do mesmo dia gerado antes do Pix desfaz o débito. (2) Criado `GET /api/v1/plan/simulation?monthlyContribution=` para o slider: só indicadores (cache de 24h) + simulador, sem Brapi e sem Saldo Livre (teste verifica `verifyNoInteractions(brapiClient)`).
- **S3-06:** `PlanService` encadeia Saldo Livre, mercado, alocador e simulador. Ativo cotado sem preço fica fora do plano (listado em `market.unavailableQuotes`). Se o BCB estiver fora e não houver snapshot, o plano sai **sem projeção** e com `market.warning` (não falha inteiro). Meta da reserva = (Σ médias diárias essenciais × 30 + contas fixas ativas) × meses; **sem nenhum dado, usa o salário líquido** (a meta nunca fica zero). Simulador: padrão = Saldo Livre (mínimo = `minContribution`); premissas em `finpulse.plan.*`. `POST /contributions`: renda variável exige quantidade inteira e preço (valor = q × p); reserva soma na conta RESERVE (cria "Reserva de emergência" se não existir); **debita a conta corrente** de origem (padrão: a primeira CHECKING) e publica `FinancialDataChanged`, que invalida o cache após o commit respeitando a geração. Não cria transação (evita duplicar quando o extrato for importado). ITs usam `@MockitoBean` de `BcbSgsClient`/`BrapiClient` na base (`stubMarket()`).
- **S3-05:** `engine/projection/CompoundSimulator` (Java puro). Aportes no início do mês. **IR regressivo lote a lote**, pelos dias corridos de cada aporte até o resgate, só sobre o lucro. CDI: diária = (1+CDI)^(1/252) − 1, × %CDI, mensal = (1+d)^21 − 1. **Poupança** com gatilho de Selic ≤ 8,5% (inclusive) → 70% da Selic mensalizada; acima disso, 0,5% a.m. (+TR = 0). **Fisher** tanto para deflacionar quanto para converter cenários reais em nominais. Renda variável em 3 cenários, antes de impostos. `Money.nthRoot` (Newton em DECIMAL128) substitui `Math.pow`. Valores esperados vêm de uma implementação independente em Python: `backend/src/test/resources/reference/compound_simulator_reference.py`.
- **S3-04:** `engine/allocation/RiskFirstAllocator` (Java puro) aplica as regras R0 a R5 (PRD §4.2 revisado). **Regra de resíduo explícita:** classes truncadas com ROUND_DOWN e todo resíduo/troco vai para `leftover`, então a conservação fecha por construção. O teto setorial é uma regra de convergência (ver PRD §11). O teste de propriedade (3.000 cenários, seed fixa) pegou dois bugs com teto = 100% (divisão por 1 − teto e setor a 100% bloqueado): teto ≥ 1 agora significa sem teto. A escolha é por setor, depois prioridade, depois ticker, **nunca por preço** (há teste para isso). `AssetClass` (enum de `portfolio`) é usado pelo motor: é um enum puro.
- **S3-02:** `BrapiClient` faz consulta em lote (`BRAPI_BATCH_SIZE`, padrão 10; o plano gratuito pode exigir 1), envia `BRAPI_TOKEN` no header `Authorization: Bearer` (nunca na URL) e remove o sufixo F (PETR4F → PETR4). Tickers validados como `[A-Z0-9]{4,12}`; a vírgula do lote vai literal (o teste pegou o `%2C` da variável de template). Retry exponencial (300 ms, 600 ms) em 5xx, 429 e falha de rede; 4xx definitivo não repete. `QuoteService`: cache de 15 min por ticker, preço normalizado HALF_EVEN para centavos, fallback para o snapshot com `stale=true`, e ticker sem dado algum fica de fora (o alocador ignora). **Só passe ativos cotados (ETF, STOCK, FII)**: tickers como TESOURO-SELIC são rejeitados.
- **S3-01:** `BcbSgsClient` sempre envia `dataInicial`/`dataFinal` (Selic e CDI: últimos 15 dias; IPCA: desde o 1º dia de 15 meses atrás). Unidades em `IndicatorMath`: Selic 432 % a.a. → fração; CDI 12 % a.d. → (1+d)^252 − 1; IPCA 433 % a.m. → produto dos 12 últimos meses − 1. `IndicatorService`: cache de 24h só quando tudo veio da fonte. Se a fonte falha, usa o snapshot com `stale=true`. **Sem fonte e sem snapshot → 503; nunca inventa taxa.** Testes HTTP com `MockRestServiceServer`.
- **S3-03:** V2 cria `asset_catalog` (18 ativos curados; `priority` define a escolha, nunca o preço), `portfolio_positions` (renda fixa sem quantidade, valor = custo), `contributions`/`contribution_items` e `market_snapshots` (PK kind+code, taxas em FRAÇÃO). O perfil ganhou a alocação-alvo (60/25/15 por padrão, as três frações precisam somar 1). Tickers sem sufixo F.

### Arquivos criados/modificados na Sprint 2
- `shared/time/BankingCalendar.java`: feriados nacionais, Páscoa, `effectivePayday`, `nextPayday`, `previousPayday`
- `engine/cashflow/`: `CashflowModel` (snapshots), `BillReconciler`, `CardInvoiceCalculator`, `SafeToInvestInput`, `SafeBalanceBreakdown`, `SafeToInvestEngine`
- `bill/`: CRUD de contas fixas (`/api/v1/bills`)
- `cashflow/`: `CashflowService` (monta o snapshot, cache Caffeine por usuário) e `CashflowController`
- `shared/event/FinancialDataChanged`: publicado por transações, importação, contas, perfil e contas fixas
- `config/TimeConfig`: `Clock` (America/Sao_Paulo) e `BankingCalendar` como beans
- `pom.xml`: + `caffeine`

### Notas técnicas / decisões
- **Fórmula e regras finas:** PRD §4.1 e as novas linhas do §11 (vencidos contam, compra no dia do fechamento vai para a fatura seguinte, fonte única de pagamento, média arredondada antes de × D).
- **Ciclo:** `cycleStart = previousPayday(hoje)` e `nextPayday` é estritamente depois de hoje (no dia do salário, o próximo é o do mês seguinte).
- **Cache:** chave = userId, valor = (data, resultado). Só é servido se a data for igual a hoje (virada da meia-noite) e expira em 15 min. Invalidação por `FinancialDataChanged` em `AFTER_COMMIT`. Uma **geração por usuário** impede que um GET iniciado antes do commit regrave o valor antigo (`asMap().compute`). Testado em `CashflowServiceTest`. **Toda nova escrita que afete o cálculo deve publicar esse evento.**
- **Janela de transações** carregada para o motor: 150 dias (médias de 30 dias + faturas "absorvedoras" de pagamentos atrasados).
- **Essenciais:** `TransactionCategory.isEssentialByDefault()` (GROCERIES, MEALS, TRANSPORT, HEALTH). A personalização pelo usuário ainda não existe (fica para o backlog).
- **API:** `SafeBalanceBreakdown` é devolvido direto (record imutável do motor, sem entidade JPA). Valores monetários saem como string.
- **Testes de integração dependentes da data real** (`CashflowIT`) derivam o esperado de `daysRemaining`/`nextPayday` da própria resposta. A matemática exata com datas fixas está em `SafeToInvestEngineTest`.
- **Para a S3:** a reserva de emergência atual = soma das contas `RESERVE` (já modelada). O "gasto essencial mensal" da Regra R1 pode reutilizar as médias do `SafeBalanceBreakdown` (essentialTotal / D × 30) ou as estimativas do perfil.

## Histórico

| Data | Agente | Tarefas | Resultado |
| :--- | :--- | :--- | :--- |
| 2026-12-02 | Claude Code (Opus 5.5) | PRD v2, agentes, S1-01 a S1-07 | `./mvnw verify` verde (109 testes) |
| 2026-12-02 | Claude Code (Opus 5.5) | S2-01 a S2-06 | `./mvnw verify` verde (177 testes) |
| 2026-12-02 | Claude Code (Opus 5.5) | Revisão pós-S2: aviso OPEN_INVOICE, corrida no cache, bordas extras | `./mvnw verify` verde (186 testes) |
| 2026-12-02 | Claude Code (Opus 5.5) | S3-01 a S3-06 | `./mvnw verify` verde (246 testes) |
