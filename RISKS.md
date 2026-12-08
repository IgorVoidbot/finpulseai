# RISKS — FinPulse AI

Registro único de riscos (fonte de verdade definida no `PRD.md`, "Fonte de verdade"). Criado em 2026-12-03 no reset estratégico FINPULSE-STRATEGIC-RESET-001 e revisado na RESET-002 (revisão corretiva após o NO-GO do Codex sobre o commit `beebdd0`).

**Como manter:** ao corrigir um risco, mude o status para `Mitigado` ou `Fechado`, aponte o commit da tarefa e **não apague a linha**. Risco novo recebe o próximo ID livre. A tarefa que trata o risco fica no `TASKS.md` e cita o ID.

## Escala de prioridade

| Prioridade | Critério |
| :--- | :--- |
| **P0** | Pode exibir um número financeiro **otimista e errado** ou criar, duplicar ou apagar valor indevidamente. Bloqueia qualquer beta, mesmo com dados fictícios usados como se fossem reais |
| **P1** | Bloqueia o beta com dados reais, a exposição pública ou a exploração comercial |
| **P2** | Degrada qualidade, operação ou confiança; tratar antes de escalar |
| **P3** | Impacto baixo; tratar quando conveniente |

**Status:** `Aberto` = defeito presente no código. Nenhum risco deste arquivo está corrigido tecnicamente só por ter entrado no planejamento: `Mitigado`/`Fechado` exige commit com teste.

**Evidência:** `Código` = confirmado lendo o código nesta data (falta teste que reproduza); `Teste` = reproduzido por teste; `Doc` = registrado em sessão anterior, não reverificado; `Análise` = julgamento sem medição.

## Riscos técnicos: integridade financeira (Sprint 7)

A [matriz da S7-01](docs/integrity/MATRIX.md) reproduz, com testes vermelhos deliberados (desabilitados na suíte de referência), R-02, R-03, R-04, R-07, R-33, R-34, R-35, R-36 e R-37. Para R-03, R-34, R-35, R-07 e R-33, ela também mede o efeito persistido de ponta a ponta. R-01 está caracterizado como ambiguidade (D-01). Reproduzir não é corrigir: **todos os riscos continuam abertos** até a tarefa de correção de cada um (PRD §0.6, E-10).

| ID | Prioridade | Risco | Evidência | Efeito no número | Tarefa | Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| R-01 | **P0** | **Ambiguidade de modelo**, não um defeito com resposta certa hoje. Um lançamento manual no mesmo dia da confirmação do saldo sempre ajusta (regra inclusiva, escolhida na S6-03). Se o saldo informado já o continha, conta duas vezes, e uma **entrada** contada duas vezes infla o saldo. A regra oposta erraria no sentido contrário (gasto às 20h após confirmação às 18h não seria descontado). Só se resolve com hora no lançamento e/ou a D-01 | Código: `TransactionService.adjustsBalance` compara só a data (`!occurredOn.isBefore(confirmedOn)`); `occurredOn` não tem hora | Otimista (entrada) ou pessimista (gasto) | S7-02 | Aberto |
| R-02 | **P0** | (a) Um OFX com `DTASOF` na data da última confirmação (ou depois dela), mas gerado antes de ajustes manuais ou de aportes, sobrescreve o saldo e **apaga esses ajustes**. É mais amplo do que o item do backlog, que citava só o aporte. (b) Ao aceitar um OFX, a confirmação é gravada como `Instant.now()`, não como o `DTASOF`. Por isso um gasto manual entre o `DTASOF` e a importação nunca é descontado, e um OFX mais novo que o extrato anterior, mas datado antes do dia da importação anterior, é recusado | Código: `ImportService.maybeUpdateBalance` compara só a data (`DTASOF` vira `LocalDate` em `OfxStatementParser`); os deltas não movem `balanceUpdatedAt` (`Account.applyDelta`); `Account.updateBalance` grava `Instant.now()` | Otimista (gasto ou aporte apagado/ignorado) ou pessimista (entrada apagada); saldo velho em (b) | S7-03 | Aberto |
| R-03 | **P0** *(era P1; elevado na RESET-002)* | O mesmo evento lançado à mão e importado depois por CSV/OFX (ou importado pelas duas vias) vira duas transações. Gasto duplicado infla as médias de essenciais (pessimista). Mas **pagamento de fatura ou estorno duplicado no cartão reduz a fatura** em F (otimista) | Código: dedup por `(account_id, dedup_key)` com chave diferente por fonte (`MANUAL:<uuid>`, `OFX:<FITID>`, `HASH:`); `CardInvoiceCalculator` soma pagamentos `CREDIT_CARD_PAYMENT` e estornos positivos | Pessimista (gastos) **ou otimista** (pagamentos e estornos) | S7-04 | Aberto |
| R-04 | **P0** | A cobertura do histórico é medida pela transação **mais antiga do usuário**, em qualquer conta e fonte. Um único lançamento antigo faz o motor dividir 30 dias de dados esparsos por 30 e subestimar os gastos essenciais | Código: `CashflowService` usa `findEarliestOccurredOn(userId)` como `historyStart`; `SafeToInvestEngine.essentials` | Otimista | S7-05 | Aberto; mitigado parcialmente em 06/12/2026 (piso da estimativa), só para categorias com estimativa informada |
| R-05 | P2 | Dois primeiros aportes simultâneos sem conta de reserva podem criar duas reservas | Doc (revisão da S6-03) + Código: `ContributionService` cria a RESERVE se não existir, sem restrição única | Neutro (a soma das reservas se mantém) | S7-06 | Aberto |
| R-06 | P2 | `DELETE /me` concorrente com um aporte pode dar deadlock (o cascade trava as contas em outra ordem). O Postgres aborta uma das transações e o usuário recebe um 500 | Doc (revisão da S6-03) | Nenhum (há rollback) | S7-06 | Aberto |
| R-07 | **P0** | Conta fixa ou fatura vencida num ciclo **anterior** e nunca paga some de C/F na virada do ciclo, porque só entram vencimentos a partir de `cycleStart`. Contas fixas são modelos sem ocorrência persistida: ocorrências só são geradas a partir de `cycleStart`. Faturas anteriores a `cycleStart − 40 dias` (`CardInvoiceCalculator.ABSORBER_LOOKBACK_DAYS`) nem viram rascunho, e transações (inclusive pagamentos) mais antigas que 150 dias não são carregadas (`CashflowService.TRANSACTION_WINDOW_DAYS`) | Código: `BillReconciler.pending` (`!due.isBefore(cycleStart)`) e `CardInvoiceCalculator` (`if (d.due.isBefore(cycleStart) ...) continue;`); as faturas anteriores só absorvem pagamentos | Otimista | S7-07 | Aberto (reproduzido em M-13: motor e ponta a ponta) |
| R-08 | P1 | O saldo é um número mutável sem trilha: não dá para explicar como chegou ao valor atual nem detectar divergência | Código: `accounts.balance` sem tabela de ajustes | Indetectável | S7-02 | Aberto |
| R-09 | P1 | O primeiro aporte em renda variável pode ir inteiro para um único ativo (o teto setorial é regra de convergência) | Doc + PRD §4.2 R3 | Concentração (produto/regulatório) | Módulo de investimento: S7-08 tira do beta; D-03 adiada | Aberto |
| R-10 | P2 (P1 se o LLM for ligado) | O `OutputGuardrail` é léxico: não detecta nomes de empresas, números por extenso nem paráfrases de promessa | Doc (S5-02) | Texto enganoso, nunca número de motor | E-03 (LLM desligado); S7-09 | Mitigado no padrão versionado (`application.yml`, compose, `.env.example`). O `.env` local de desenvolvimento está com o LLM **ligado**: desligar em qualquer ambiente de beta |

### Riscos acrescentados na RESET-002

| ID | Prioridade | Risco | Evidência | Efeito no número | Tarefa | Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| R-33 | **P0** | **Editar a conta sobrescreve o saldo** (achado C01). `PUT /accounts/{id}` exige `balance` e sempre chama `updateBalance`, que grava o valor e move `balanceUpdatedAt` para agora. A tela de Configurações reenvia o saldo carregado quando o formulário abriu. Renomear a conta apaga ajustes feitos depois (outra aba, lançamento, aporte) e move a data de confirmação, o que faz lançamentos com data anterior deixarem de ajustar | Código: `AccountService.update` (`account.updateBalance(...)`), `AccountDtos.UpdateAccountRequest` (`@NotNull balance`), `AccountsSettings.tsx` (`balance: value ?? account.balance`); o onboarding também usa o `PUT` | Otimista ou pessimista; perda de ajustes | S7-12 | **Resolvido tecnicamente em 06/12/2026 (S7-12, D-08):** PUT só de metadados (saldo enviado → 400), confirmação explícita `PUT /accounts/{id}/balance` com `expectedVersion` (409 se a conta mudou), migration V3 com `@Version` |
| R-34 | **P0** | **OFX sem verificação de identidade nem de moeda** (achado C02). O parser não lê `BANKID`/`ACCTID`/`ACCTTYPE`/`CURDEF`, junta os `<STMTTRN>` de **todos** os extratos do arquivo e usa o primeiro `<LEDGERBAL>`. Um extrato da conta B, de outra moeda ou de um arquivo com vários extratos atualiza o saldo e as transações da conta A escolhida na tela | Código: `OfxStatementParser` (regex de `STMTTRN` e `LEDGERBAL` sobre o texto inteiro; nenhum campo de identidade ou moeda); `ImportService.maybeUpdateBalance` decide só pela data | Arbitrário | S7-03 | Aberto |
| R-35 | **P0** | **Sem idempotência de operação** (achado H03). Reenviar o mesmo `POST /transactions` (timeout, duplo toque fora da trava do frontend, retry do cliente) cria outra transação e outro ajuste de saldo; uma **entrada** repetida infla o saldo. Reenviar `POST /contributions` debita a corrente de novo e soma de novo na reserva e na carteira, o que faz a R1 julgar a reserva mais completa do que está | Código: nenhum `Idempotency-Key` no backend; manual gera `dedup_key = MANUAL:<uuid aleatório>`; `ContributionService.confirm` não tem chave de operação | Otimista (entrada; reserva) ou pessimista (débito) | S7-13 | Aberto |
| R-36 | **P0** | **Resultado não confiável apresentado como acionável** (achado C03). Hoje o motor sempre devolve um número: sem dados, usa estimativas ou zeros, e o `max(0, ...)` torna "não sei" indistinguível de "calculado e igual a zero". Nada impede exibir um Saldo Livre positivo derivado de dados insuficientes | Código: `SafeToInvestEngine` sempre produz `safeToInvest`; não existe estado de confiança no contrato | Otimista | S7-10 | Aberto; mitigado parcialmente em 06/12/2026 só no caso "cartão sem dados" (L5): cartão sem compras nos últimos 30 dias gera aviso, a linha de faturas mostra "sem dados recentes" e as contas fixas no cartão entram em C. O contrato de confiança (indeterminado/LIMITED) continua inexistente. Custo aceito: cartão parado cadastrado gera aviso permanente e conta em dobro as contas no cartão até ser excluído |
| R-37 | P1 | **Arredondamento prematuro da média diária** (achado M04). A média é normalizada para centavos antes de × D: R$ 100,00 em 30 dias → 3,33 × 30 = **99,90** (o exato é 100,00). O erro é sempre ≤ R$ 0,005 × D por categoria (≤ R$ 0,15 por categoria com D = 30) e pode ir para o lado otimista | Código: `SafeToInvestEngine.essentials` (`Money.normalize(spent.divide(divisor, MC))` e depois `daily.multiply(days)`). Conflita com a decisão de 2026-12-02 no PRD §11 ("média arredondada antes de × D, por auditabilidade") | Otimista em centavos | S7-05 | Aberto |
| R-38 | P1 | **Lacunas de cobertura tratadas como ausência de gasto** (achado H04). A existência de transações em algumas datas é lida como cobertura contínua do período; extrato parcial, lacuna entre importações ou lançamentos manuais esparsos derrubam a média | Código: `SafeToInvestEngine` divide pelo número de dias desde `historyStart`, sem conhecer lacunas | Otimista | S7-05 | Aberto; mitigado parcialmente em 06/12/2026 (piso da estimativa), só para categorias com estimativa informada |
| R-40 | **P0** | **Duas datas de renda (vale + salário) com um único dia de pagamento.** O perfil aceita um só dia, e o motor usa esse dia como horizonte do Saldo Livre, sem considerar entradas no meio do ciclo. Quem informa o dia do **vale** encurta o horizonte: as contas e os gastos entre o vale e o pagamento principal ficam de fora, e o Saldo Livre sai **maior** do que devia. Quem informa o dia do pagamento principal fica no lado seguro (o vale é ignorado e o número sai menor). Achado do fundador em 08/12/2026 | Código: `FinancialProfile.payday` (um só dia); `SafeToInvestEngine` usa `calendar.nextPayday(today, payday)` como fim do horizonte | Otimista se o usuário informar o dia do vale | Mitigação parcial em 08/12/2026: texto de ajuda no cadastro inicial e em Configurações orienta a informar o dia do pagamento principal e somar vale e restante no salário. Correção: backlog ("Várias datas de renda"), a planejar com decisão do fundador | Aberto (mitigação parcial) |

> **Severidade do R-37:** o Codex classificou o achado como MEDIUM. Aqui ele fica como P1, não P0, porque o erro é limitado e calculável (centavos). Ainda assim, entra no G1 por ir para o lado otimista.

## Riscos técnicos e operacionais (Sprint 8)

| ID | Prioridade | Risco | Evidência | Tarefa | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| R-11 | P1 | `/plan/today` pode levar minutos com cache frio, `BRAPI_BATCH_SIZE=1` e Brapi lenta (até 3 tentativas × 5 s por ticker). Incompatível com a meta-hipótese de p95 < 3 s | Doc (S5-04) | S8-03 | Aberto |
| R-12 | P1 | Não há CI: a suíte só roda na máquina local e uma regressão pode chegar ao `main` | Análise: não existe `.github/` | S8-01 | Aberto |
| R-13 | P1 | Não há backup automatizado nem teste de restauração. Quando houver, restaurar um backup antigo **ressuscita usuários que pediram exclusão** (LGPD) | Análise: só o volume `pgdata` | S8-07 | Aberto |
| R-14 | P1 | Login e cadastro sem limite de tentativas (força bruta, enumeração). O login já não revela se o e-mail existe (mesma resposta e hash fictício para igualar o tempo). O **cadastro revela**: 409 "Este e-mail já está cadastrado.", com resposta mais rápida, e, como o cadastro já entra direto na conta, nenhuma mensagem neutra esconderia a diferença entre sucesso e falha | Análise; teste manual de 06/12/2026 | S8-04. Decisão do fundador em 08/12/2026: manter a mensagem clara e conter a enumeração pelo limite de tentativas; a confirmação por e-mail fica fora por ora | Aberto |
| R-15 | P1 | `DELETE /me` sem reautenticação: um token roubado apaga a conta | Doc (backlog `[~]`) | S8-06 | Aberto |
| R-16 | P2 | Sem Content-Security-Policy no Nginx | Doc (S5-04) | S8-05 | Aberto |
| R-17 | P2 | `X-Forwarded-*` aceito sem lista de proxies confiáveis; qualquer limite por IP futuro poderia ser burlado | Doc (S5-04) | S8-04 | Aberto |
| R-18 | P2 | Heap em 70% de 1 GB: sob carga, o cgroup pode matar o processo (OOM kill) | Doc (S5-04) | S8-09 | Aberto |
| R-19 | P2 | Sem monitoramento de disponibilidade nem métricas: incidente só é percebido pelo usuário | Análise | S8-08 | Aberto |
| R-20 | P3 | Validador de JWT com o banco fora e cache frio devolve 500 fora do formato padrão | Doc | S8-08 | Aberto |
| R-21 | P3 | `CashflowService.generations` e a cota de IA podem recriar a entrada de um usuário apagado (vazamento mínimo de memória) | Doc | Backlog | Aberto |
| R-22 | P2 | Status das contas fixas derivado no frontend, espelhando o `BillReconciler`: as duas lógicas podem divergir | Doc (S6-01) | Backlog P2 | Aberto |
| R-23 | P2 | Dependência da Brapi: sem token só 4 tickers têm cotação, e os termos de uso comercial não foram avaliados | Doc (S4-06) | S8-03 + avaliação na S11 | Aberto |

## Riscos de produto, comerciais e regulatórios

| ID | Prioridade | Risco | Evidência | Tarefa | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| R-24 | P1 | O plano por classe ajustado à situação da pessoa, os tickers de "exemplo" e o botão "Já investi" podem ser enquadrados como orientação individualizada ou recomendação de valores mobiliários (Res. CVM 19/20). O aviso educacional sozinho não afasta isso, e **esconder tickers no frontend não basta** (a API continua devolvendo o plano) | Análise (PRD §8.1); sem parecer jurídico | S7-08 (desligar no backend para a exposição externa); parecer antes de qualquer exposição do módulo | Aberto |
| R-25 | P1 | Exposição externa (mesmo com dados fictícios, porque há e-mail e senha) sem inventário de dados pessoais, política de privacidade e de retenção, base legal documentada, canal do titular nem plano de resposta a incidentes (LGPD) | Análise | S8-12, S8-13 (portão G2) | Aberto |
| R-26 | P1 | O problema e a disposição a pagar ainda não foram validados: o produto pode estar resolvendo algo que ninguém sente com intensidade | Análise: nenhum usuário externo até hoje | S10, S11 | Aberto |
| R-27 | P2 | A distância entre o Quick Scan (estimativa) e o cálculo completo pode levar alguém a tratar a estimativa como certeza | Análise | S9-01, S9-04 | Aberto |
| R-28 | P2 | Endpoint anônimo do Quick Scan sujeito a abuso e custo | Análise | S9-04 (depende da S8-04 e do G2) | Aberto |
| R-29 | P2 | Métricas do beta podem coletar mais dados pessoais que o necessário | Análise | D-05, S10-02 | Aberto |

## Riscos de processo

| ID | Prioridade | Risco | Evidência | Mitigação | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| R-30 | P2 | Revisão "independente" feita por um subagente do mesmo modelo que implementou tende aos mesmos pontos cegos | Análise | `AGENTS.md`: declarar o revisor usado; usar outro CLI/modelo (Codex) nos portões quando disponível | Aberto |
| R-39 | P2 | Aprovar um portão pela aprovação documental (planejamento coerente confundido com integridade comprovada) | NO-GO do Codex sobre a RESET-001 | PRD §13: aprovação documental, aprovação da investigação e G1 são distintas | Aberto |
| R-31 | P3 | Documentação divergente do código (ex.: "guia de compra" no PRD §5.1 nunca implementado) | Auditoria de 2026-12-03 | Protocolo de evidência + revisão documental a cada portão | Mitigado (divergência registrada no PRD §0.4) |
| R-32 | P2 | Planejar 5 sprints em ~30 dias por um desenvolvedor com agentes cria pressão para aprovar portões por data | Análise | PRD §13: nenhum portão é aprovado por data | Aberto |
