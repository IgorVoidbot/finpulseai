# RISKS — FinPulse AI

Registro único de riscos (fonte de verdade definida no `PRD.md`, "Fonte de verdade"). Criado em 2026-12-03 no reset estratégico FINPULSE-STRATEGIC-RESET-001.

**Como manter:** ao corrigir um risco, mude o status para `Mitigado` ou `Fechado`, aponte o commit da tarefa e **não apague a linha**. Risco novo recebe o próximo ID livre. A tarefa que trata o risco fica no `TASKS.md` e cita o ID.

## Escala de prioridade

| Prioridade | Critério |
| :--- | :--- |
| **P0** | Pode exibir um número financeiro **otimista e errado** ou criar, duplicar ou apagar valor indevidamente. Bloqueia qualquer beta, mesmo com dados fictícios usados como se fossem reais |
| **P1** | Bloqueia o beta com dados reais, a exposição pública ou a exploração comercial |
| **P2** | Degrada qualidade, operação ou confiança; tratar antes de escalar |
| **P3** | Impacto baixo; tratar quando conveniente |

**Evidência:** `Código` = confirmado lendo o código nesta data (falta teste que reproduza); `Teste` = reproduzido por teste; `Doc` = registrado em sessão anterior, não reverificado; `Análise` = julgamento sem medição.

## Riscos técnicos: integridade financeira (Sprint 7)

| ID | Prioridade | Risco | Evidência | Efeito no número | Tarefa | Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| R-01 | **P0** | **Ambiguidade de modelo**, não um defeito com resposta certa hoje. Um lançamento manual no mesmo dia da confirmação do saldo sempre ajusta (regra inclusiva, escolhida na S6-03). Se o saldo informado já o continha, conta duas vezes, e uma **entrada** contada duas vezes infla o saldo. A regra oposta erraria no sentido contrário (gasto às 20h após confirmação às 18h não seria descontado). Só se resolve com hora no lançamento e/ou a D-01 | Código: `TransactionService.adjustsBalance` compara só a data (`!occurredOn.isBefore(confirmedOn)`); `occurredOn` não tem hora | Otimista (entrada) ou pessimista (gasto) | S7-02 | Aberto |
| R-02 | **P0** | (a) Um OFX com `DTASOF` na data da última confirmação (ou depois dela), mas gerado antes de ajustes manuais ou de aportes, sobrescreve o saldo e **apaga esses ajustes**. É mais amplo do que o item do backlog, que citava só o aporte. (b) Ao aceitar um OFX, a confirmação é gravada como `Instant.now()`, não como o `DTASOF`. Por isso um gasto manual entre o `DTASOF` e a importação nunca é descontado, e um OFX mais novo que o extrato anterior, mas datado antes do dia da importação anterior, é recusado | Código: `ImportService.maybeUpdateBalance` compara só a data (`DTASOF` vira `LocalDate` em `OfxStatementParser`); os deltas não movem `balanceUpdatedAt` (`Account.applyDelta`); `Account.updateBalance` grava `Instant.now()` | Otimista (gasto ou aporte apagado/ignorado) ou pessimista (entrada apagada); saldo velho em (b) | S7-03 | Aberto |
| R-03 | P1 | O mesmo gasto lançado à mão e importado depois por CSV/OFX (ou importado pelas duas vias) vira duas transações. O saldo não muda, mas o histórico por categoria conta em dobro | Doc + Código: dedup por `(account_id, dedup_key)` e chave diferente por fonte (`MANUAL:<uuid>`, FITID, hash) | Pessimista (médias de essenciais maiores) | S7-04 | Aberto |
| R-04 | **P0** | A cobertura do histórico é medida pela transação **mais antiga do usuário**, em qualquer conta e fonte. Um único lançamento antigo faz o motor dividir 30 dias de dados esparsos por 30 e subestimar os gastos essenciais | Código: `CashflowService` usa `findEarliestOccurredOn(userId)` como `historyStart`; `SafeToInvestEngine.essentials` | Otimista | S7-05 | Aberto |
| R-05 | P2 | Dois primeiros aportes simultâneos sem conta de reserva podem criar duas reservas | Doc (revisão da S6-03) + Código: `ContributionService` cria a RESERVE se não existir, sem restrição única | Neutro (a soma das reservas se mantém) | S7-06 | Aberto |
| R-06 | P2 | `DELETE /me` concorrente com um aporte pode dar deadlock (o cascade trava as contas em outra ordem). O Postgres aborta uma das transações e o usuário recebe um 500 | Doc (revisão da S6-03) | Nenhum (há rollback) | S7-06 | Aberto |
| R-07 | **P0** | Conta fixa ou fatura vencida num ciclo **anterior** e nunca paga some de C/F na virada do ciclo, porque só entram vencimentos a partir de `cycleStart` | Código: `BillReconciler.pending` (`!due.isBefore(cycleStart)`) e `CardInvoiceCalculator` (`if (d.due.isBefore(cycleStart) ...) continue;`); as faturas anteriores só absorvem pagamentos | Otimista | S7-07 | Aberto (reproduzir com teste na S7-01) |
| R-08 | P1 | O saldo é um número mutável sem trilha: não dá para explicar como chegou ao valor atual nem detectar divergência | Código: `accounts.balance` sem tabela de ajustes | Indetectável | S7-02 | Aberto |
| R-09 | P1 | O primeiro aporte em renda variável pode ir inteiro para um único ativo (o teto setorial é regra de convergência) | Doc + PRD §4.2 R3 | Concentração (produto/regulatório) | S7-08 (D-02, D-03) | Aberto |
| R-10 | P2 (P1 se o LLM for ligado) | O `OutputGuardrail` é léxico: não detecta nomes de empresas, números por extenso nem paráfrases de promessa | Doc (S5-02) | Texto enganoso, nunca número de motor | E-03 (LLM desligado); S7-09 | Mitigado no padrão versionado (`application.yml`, compose, `.env.example`). O `.env` local de desenvolvimento está com o LLM **ligado**: desligar em qualquer ambiente de beta |

## Riscos técnicos e operacionais (Sprint 8)

| ID | Prioridade | Risco | Evidência | Tarefa | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| R-11 | P1 | `/plan/today` pode levar minutos com cache frio, `BRAPI_BATCH_SIZE=1` e Brapi lenta (até 3 tentativas × 5 s por ticker). Incompatível com a meta-hipótese de p95 < 3 s | Doc (S5-04) | S8-03 | Aberto |
| R-12 | P1 | Não há CI: a suíte só roda na máquina local e uma regressão pode chegar ao `main` | Análise: não existe `.github/` | S8-01 | Aberto |
| R-13 | P1 | Não há backup automatizado nem teste de restauração | Análise: só o volume `pgdata` | S8-07 | Aberto |
| R-14 | P1 | Login e cadastro sem limite de tentativas (força bruta, enumeração) | Análise | S8-04 | Aberto |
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
| R-24 | P1 | Exibir tickers específicos como "exemplo", com base na situação da pessoa, pode ser enquadrado como recomendação de valores mobiliários (Res. CVM 19/20). O aviso educacional sozinho não afasta isso | Análise (PRD §8.1); sem parecer jurídico | D-02, S7-08; parecer antes do uso comercial | Aberto |
| R-25 | P1 | Uso de dados financeiros reais de terceiros sem política de privacidade, termo de consentimento, base legal documentada nem canal do titular (LGPD) | Análise | S10-01 (antes da fase com dados reais) | Aberto |
| R-26 | P1 | O problema e a disposição a pagar ainda não foram validados: o produto pode estar resolvendo algo que ninguém sente com intensidade | Análise: nenhum usuário externo até hoje | S10, S11 | Aberto |
| R-27 | P2 | A distância entre o Quick Scan (estimativa) e o cálculo completo pode levar alguém a tratar a estimativa como certeza | Análise | S9-01 (critério de aceitação) | Aberto |
| R-28 | P2 | Endpoint anônimo do Quick Scan sujeito a abuso e custo | Análise | S9-02 (depende da S8-04) | Aberto |
| R-29 | P2 | Métricas do beta podem coletar mais dados pessoais que o necessário | Análise | D-05, S10-02 | Aberto |

## Riscos de processo

| ID | Prioridade | Risco | Evidência | Mitigação | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| R-30 | P2 | Revisão "independente" feita por um subagente do mesmo modelo que implementou tende aos mesmos pontos cegos | Análise | `AGENTS.md`: declarar o revisor usado; usar outro CLI/modelo (Codex) nos portões quando disponível | Aberto |
| R-31 | P3 | Documentação divergente do código (ex.: "guia de compra" no PRD §5.1 nunca implementado) | Auditoria de 2026-12-03 | Protocolo de evidência + revisão documental a cada portão | Mitigado (divergência registrada no PRD §0.4) |
| R-32 | P2 | Planejar 5 sprints em ~30 dias por um desenvolvedor com agentes cria pressão para aprovar portões por data | Análise | PRD §13: nenhum portão é aprovado por data | Aberto |
