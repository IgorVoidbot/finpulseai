# Status de Desenvolvimento — FinPulse AI

> Protocolo: ao terminar uma tarefa ou antes de encerrar a sessão, **substitua** a seção "Estado atual" e **acrescente** uma linha no "Histórico". Detalhes em `AGENTS.md`.

## Estado atual

- **Onboarding: o botão final diz "Preencher depois" enquanto faltar uma estimativa (relatório do novato), autorizado pelo fundador em 10/12/2026 ("Pode realizar"). GO técnico; commit na `develop`. Só frontend.**
  - **Defeito:** o último passo dizia que dava para pular, mas o único botão prometia "Ver meu Saldo Livre", e com campo vazio o Saldo Livre sai indeterminado.
  - **Correção:** "Preencher depois" enquanto algum dos 4 campos estiver vazio (só espaço conta como vazio); "Ver meu Saldo Livre" com os 4 preenchidos (0 digitado = não gasto). O texto de apoio não cita o rótulo: "Pode deixar em branco e informar depois, no Início". O envio não mudou.
  - **Testes:**
    - visto falhando antes: "último passo: ...";
    - novo, depois da revisão: 4 campos com "abc" mostram "Ver meu Saldo Livre", a validação barra e nada é gravado;
    - 9 testes existentes tiveram só o seletor do botão trocado, com nota no arquivo: esses fluxos deixam estimativas em branco, o que o revisor conferiu um a um.
  - **Revisão:** subagente `reviewer` (mesmo modelo, independente só de contexto). APROVADO COM RESSALVAS, com 3 menores: texto citando um botão ausente e teste do "abc" (aplicados); placeholder `0,00` parece zero (backlog).
  - **Evidência:** 10/12/2026, America/Sao_Paulo, Linux x86_64, Node 22.22.1. SHA `84487b2` com esta mudança não commitada.
    - `cd frontend && npm test && npm run lint && npm run build` (02:51): 138 testes em 18 arquivos, lint sem aviso, build ok.
    - Backend não tocado; a última execução foi nesta sessão (02:34–02:36): 429 + 112, 0 falha.
    - Limitações: sem CI; sem reteste manual.

- **Início: o plano só aparece quando corresponde ao Saldo Livre exibido (relatório do teste com um novato), autorizado pelo fundador em 10/12/2026 ("Pode realizar"). GO técnico; commit na `develop`. Só frontend.**
  - **Defeito:** depois de cadastrar uma conta fixa, o Início mostrava o Saldo Livre novo (R$ 1.526,27) ao lado do plano antigo (R$ 1.634,34), e o "Já investi esse valor" registraria o plano antigo. As duas consultas eram invalidadas, mas o Início as busca em separado, e o TanStack mantém o plano em cache como sucesso enquanto busca o novo, que é mais lento.
  - **Correção (`DashboardPage`):** o plano, o "Já investi" e o simulador só aparecem quando nenhuma das duas consultas está sendo atualizada **e** o resumo dentro do plano (valor decimal, data e estado) é igual ao Saldo Livre exibido. Nos outros casos:
    - durante a atualização: "Atualizando seu plano…";
    - plano divergente depois de atualizar: mensagem com "Tentar de novo", que refaz as duas buscas;
    - falha do plano: o erro com nova tentativa que já existia;
    - falha do Saldo Livre: o plano explica que depende dele.
    - O Saldo Livre continua aparecendo assim que chega.
  - **Testes:**
    - vistos falhando antes da correção: plano atrasado de propósito e plano divergente (`DashboardPage.test.tsx`);
    - já passavam: falha na atualização;
    - novo, depois da revisão: confirmação aberta quando a atualização começa.
    - O `stubApi` aceita resposta atrasada (Promise), e a fixture nova `planFor` traz o resumo coerente.
  - **Preparo alterado em 2 testes antigos, com as asserções intactas e a justificativa no teste:** usavam um plano calculado sobre R$ 300,00 ao lado de um Saldo Livre de R$ 2.765,90, exatamente a divergência que agora fica bloqueada.
  - **Revisão:** subagente `reviewer` (mesmo modelo, independente só de contexto). APROVADO com 5 menores.
    - Aplicados: fixture `planFor` sem valor incoerente; teste da confirmação aberta; texto quando o Saldo Livre falha.
    - No backlog: o simulador perde o valor ao voltar com dados vencidos; regiões vivas inseridas já preenchidas.
    - Também no backlog: `POST /contributions` não confere o Saldo Livre (S7-06/S7-10).
  - **Evidência:** 10/12/2026, America/Sao_Paulo, Linux x86_64, Node 22.22.1. SHA `74ea3d2` com esta mudança não commitada.
    - `cd frontend && npm test && npm run lint && npm run build`: base às 02:41 (132 testes); final às 02:47, 136 testes em 18 arquivos, lint sem aviso, build ok.
    - Backend não tocado; a última execução foi nesta sessão (02:34–02:36), com o mesmo código: 429 + 112, 0 falha.
    - Limitações: sem CI; sem reteste manual na interface.

- **Saldo Livre indeterminado sem os gastos essenciais (critério I3 do PRD §12.2, parte da S7-10 antecipada), pedido do fundador em 10/12/2026 ("Sim pode fazer"). GO técnico; commit na `develop`. R-36 continua `Aberto` (I3 é só um dos critérios).**
  - **Problema (visto na stack local com um usuário novo):** quem pulava as estimativas no onboarding via "Saldo Livre R$ 1.950,00" de R$ 2.000, porque os essenciais contavam zero; via também 5 avisos empilhados, um plano que aplicava R$ 1.950 e um simulador com "R$ 1.950 por mês". Era o M-15/R-36.
  - **Correção:**
    - motor: `status` (`COMPUTED`/`INDETERMINATE`) e `reasons` (`ESSENTIAL_WITHOUT_DATA` + categoria). No indeterminado, `safeToInvest`, V, B, `safetyMarginBasis` e o total saem nulos, assim como os itens `NO_DATA`; S, F e C continuam com valor. O aviso de déficit sai só quando é certo: F + C + max(piso, p × (F + C)) > S;
    - `GET /plan/today`: no indeterminado, sem plano, aporte simulado, projeção, mercado nem explicação, e sem consultar cotações ou indicadores;
    - painel: nenhum valor de Saldo Livre; "Falta pouco: ainda não dá para calcular com segurança" com o formulário das categorias que faltam (relê o perfil antes do PUT e anuncia o envio por `aria-live`); sem os avisos redundantes (`MISSING_ESTIMATE` e `SHORT_HISTORY`); "O que já sabemos" com os componentes conhecidos; espaço reservado no lugar do plano (sem "Já investi"); simulador num valor genérico (R$ 100,00);
    - onboarding: o passo 3 explica a consequência de pular as estimativas.
  - **Testes vistos falhando antes da correção:**
    - motor: `unknownEssentialMakesTheResultIndeterminate`, `everyUnknownCategoryHasItsOwnReason`, `indeterminateStillWarnsWhenKnownCommitmentsAlreadyExceedTheBalance` e o vermelho deliberado `m15UnknownEssentialsRequireIndeterminateAmount` (habilitado);
    - API: `CashflowIT.unknownEssentialIsIndeterminateUntilItsEstimateIsSaved`, `PlanIT.indeterminateSafeBalanceHasNoPlanAllocationOrProjection` e `PlanIT.computedSafeBalanceKeepsThePlanAndReportsItsStatus`;
    - frontend: 3 testes do `SafeBalanceCard` e 2 do `DashboardPage` (incluindo o teste f, salvar pelo painel e recalcular), mais o da atualização perdida achada na revisão (enviava 900,00 em vez de 1.500,00).
  - **Proteções que já passavam:** zero calculado continua `"0.00"` e `COMPUTED`; estimativa zero informada continua calculável.
  - **Expectativas alteradas, com justificativa no próprio teste:**
    - `zeroBalanceWithoutAnyDataIsSafeZero` → `...IsIndeterminateWithMinimumDeficit`;
    - `firstMonthUsesEstimatesWithCentRounding` (totais → nulos), com o par novo `firstMonthWithEveryEstimateRoundsOnlyTheTotal`, que mantém a conta da D-07 (996,67 / 99,67 / 3.903,66);
    - invariante `assertConsistent` com o ramo indeterminado;
    - caracterização antiga do M-15 removida;
    - preparo `AbstractIntegrityIT.completeProfile` com as 3 categorias restantes em 0: mesmos números e mantém os controles "Saldo Livre determinado" do M-01b/M-03b/M-04b.
  - **Revisão:** subagente `reviewer` (mesmo modelo, independente só de contexto), 2 rodadas.
    - 1ª: APROVADO COM RESSALVAS. Importante: o formulário montava o PUT com o perfil do cache (30 s) e podia devolver uma estimativa velha, aumentando o Saldo Livre. Menores: `PlanIT` sem `$.market` e sem verificar que cotações e indicadores não são chamados; Javadoc duplicado; `return` silencioso com perfil incompleto; envio parcial sem anúncio; documentação.
    - 2ª: APROVADO, com todos os pontos tratados. Os 2 menores opcionais da confirmação (erro de rede cru em inglês; largura do Javadoc) também foram aplicados.
  - **Backlog registrado (TASKS, S7-10):** I1, I2, I4 a I6, L1 a L6, campo `confidence`, 409 de `POST /contributions` com `INSUFFICIENT`, D-04, testes (b), (d) e (e); `ProfileSettings` também grava com o perfil do cache.
  - **Evidência:** 10/12/2026, America/Sao_Paulo, Linux x86_64, JDK 25.0.5.1, Node 22.22.1, Docker 29.9.2. SHA `858e7f7` com esta mudança não commitada.
    - Base antes da mudança (02:16–02:18): backend 424 unidade (8 desabilitados) + 109 integração (14 desabilitados), 0 falha; frontend 126 testes, lint e build ok.
    - `cd backend && ./mvnw verify` (02:34–02:36): 429 unidade (7 desabilitados) + 112 integração (14 desabilitados), 0 falha, 0 erro. Depois disso, no backend, só mudou a quebra de linha de um Javadoc de teste (`BalanceReferenceIT` reexecutado, verde).
    - `cd frontend && npm test && npm run lint && npm run build` (02:37, depois do último ajuste): 132 testes em 18 arquivos, lint sem aviso, build ok.
    - Relatórios em `backend/target/surefire-reports` e `failsafe-reports` (não versionados). Contei só os desta execução: o diretório tem XMLs antigos, de execuções isoladas dos vermelhos.
    - Conferência visual: stack local reconstruída (porta 8090) e print do Início com um usuário novo sem estimativas.
    - Limitações: sem CI; Testcontainers local; sem reteste manual do envio pelo formulário no navegador (coberto por testes de componente).

- **Achado 8 da revisão do Codex: resumo de Transações com as contas indisponíveis, pedido do fundador em 09/12/2026 ("Pode seguir"). GO técnico; commit na `develop`. Só frontend.**
  - **Defeito:** `hasCard = Boolean(accounts.data?.some(...))` tratava "contas não carregadas ou com erro" como "sem cartão", e o pagamento de fatura voltava a contar como entrada e saída.
  - **Correção:**
    - `summarize(items, hasCard: boolean | null)`: com `null` e algum pagamento de fatura na lista, Entradas e Saídas ficam indeterminadas ("—", e "indeterminado" para leitor de tela); sem pagamento de fatura, o resumo continua calculável;
    - contas já carregadas (inclusive em cache depois de uma atualização que falhou) bastam;
    - com erro e sem cache, o aviso curto traz o botão "Tentar de novo" (`refetch`, sem perder busca e filtros).
  - **Testes:**
    - vistos falhando antes da correção: `transactions.test.ts`, com `null` e pagamento de fatura; `TransactionsPage.test.tsx`, contas com 503 e pagamento de fatura;
    - corretos já antes (sem pagamento de fatura): um em cada arquivo;
    - novo, depois da revisão: contas carregando → indeterminado, sem mensagem de erro;
    - nenhuma expectativa existente alterada.
  - **Revisão:** subagente `reviewer` (mesmo modelo, independente só de contexto). APROVADO na 1ª rodada, com menores: cache × `isSuccess`, acessibilidade do "—", aviso e retentativa, teste do carregamento. Todos aplicados, e o APROVADO foi mantido na confirmação. Os 2 menores opcionais da confirmação (foco visível e botão desabilitado durante a nova tentativa) também foram aplicados.
  - **Evidência:** 09/12/2026, America/Sao_Paulo, Linux x86_64, Node 22.22.1. SHA `a0777cc` com esta mudança não commitada.
    - `cd frontend && npm test && npm run lint && npm run build` (12:42): 126 testes em 18 arquivos, lint sem aviso, build ok.
    - Backend não tocado; a última execução foi nesta sessão (12:13–12:15), com o mesmo código do backend: 424 + 109, 0 falha.
    - Limitações: sem CI; sem reteste manual na interface.
  - **Pendências da revisão do Codex:** achado 9 (checklist do G1 sem o R-40) e as ressalvas documentais restantes.

- **Achado 7 da revisão do Codex (R-37/R-04): D-07 adotada pelo fundador em 09/12/2026 (pergunta direta: "Adotar a D-07 já"). GO técnico; commit na `develop`. R-37 `Fechado`.**
  - **Defeito:** a média diária era arredondada antes de × D. Uma estimativa de R$ 100 virava 3,33 × 30 = 99,90, então o piso da estimativa ficava R$ 0,10 abaixo do declarado (lado otimista). A meta da reserva (`PlanService.essentialMonthly`, média × 30) tinha o mesmo erro.
  - **Correção (D-07):**
    - `EssentialItem` ganhou `baseAmount` e `baseDays`;
    - projeção = `normalize(base × D ÷ dias da base)` em DECIMAL128, arredondada só no total;
    - o piso compara as taxas exatas (99,90 ÷ 30 contra 100,00 ÷ 30 empatavam em 3,33);
    - meta da reserva = Σ base × 30 ÷ dias da base;
    - `SafeBalanceCard` mostra "R$ 100,00 em 30 dias → 23 dias (≈ R$ 3,33/dia; base)" e, sem dados, "sem dados: informe uma estimativa no seu perfil", sem fórmula;
    - PRD §0.7 (D-07 decidida) e §11 (linha nova; a de 2026-12-02 riscada), RISKS, MATRIX (M-14 vermelho → verde) e TASKS (S7-05).
  - **Efeito registrado:** a projeção exata às vezes fica abaixo da antiga (ex.: 10,00 em 21 dias → 10,95 em 23, antes 11,04), porque o arredondamento da média às vezes subia. O revisor considerou aceitável sob a D-07: era acaso de arredondamento, não margem, e o piso continua cobrindo a cobertura não comprovada.
  - **Testes vistos falhando antes da correção:**
    - `SafeToInvestEngineTest`: `estimateFloorIsNotRoundedBeforeProjection` (76,59 → 76,67), `estimateFloorComparesExactRatesNotRoundedOnes`, `historyProjectionRoundsOnlyTheTotal` e `partialHistoryProjectionRoundsOnlyTheTotal`;
    - `PlanIT.essentialMonthlyKeepsTheDeclaredEstimateExactly` (99,90 → 100,00);
    - `SafeBalanceCard.test.tsx`: D-07 e "categoria sem dados não mostra uma janela de gasto zero";
    - M-14 habilitado; `CashflowIT` confere `baseAmount` e `baseDays` no JSON.
  - **Expectativas alteradas, com justificativa no próprio teste:**
    - invariante `assertConsistent` (antes `projected == dailyAverage × days`);
    - `firstMonthUsesEstimatesWithCentRounding` (766,59 → 766,67; livre 3.903,75 → 3.903,66);
    - texto do card ("R$ 30,00/dia × 23" → "R$ 900,00 em 30 dias → 23 dias");
    - a caracterização antiga do M-14 foi removida.
  - **Revisão:** subagente `reviewer` (mesmo modelo, independente só de contexto), 2 rodadas.
    - 1ª: APROVADO COM RESSALVAS. Importante: com categoria sem dados, o card mostraria "R$ 0,00 em 30 dias". Menores: status do R-37, separador na MATRIX, PRD:403, CA da S7-05, `CashflowIT` sem os campos novos. Todos tratados.
    - 2ª: APROVADO. Ficou registrado para a S7-10: o total "R$ 0,00" de uma categoria sem dados ainda aparece (M-15/R-36, anterior a esta mudança).
    - Precisão conferida pelo revisor: multiplicação antes da divisão, HALF_EVEN uma vez por categoria, piso válido nos ramos HISTORY e PARTIAL.
  - **Evidência:** 09/12/2026, America/Sao_Paulo, Linux x86_64, JDK 25.0.5.1, Node 22.22.1, Docker 29.9.2. SHA `16e27d6` com esta mudança não commitada.
    - `cd backend && ./mvnw verify` (12:13–12:15): 424 unidade (8 desabilitados) + 109 integração (14 desabilitados), 0 falha, 0 erro;
    - `cd frontend && npm test && npm run lint && npm run build` (12:13): 121 testes, lint sem aviso, build ok.
    - Limitações: sem CI; sem reteste manual na interface.
  - **Commit:** `83bc882`.
  - **Pendências da revisão do Codex:** achados 8 e 9 e as ressalvas documentais restantes. O A-INV aguarda nova revisão por outro modelo.

- **Achado 6 da revisão do Codex (R-03/R-04/R-34/R-38, S7-01): vermelhos deliberados que aceitariam uma correção errada, pedido do fundador em 09/12/2026 ("pode seguir"). GO técnico; commit na `develop`. Só testes e documentação, sem `src/main`.**
  - **M-08** (`StatementIdentityIT`):
    - as variantes USD e "dois STMTRS" partem de uma conta A que já aceitou um extrato BRL próprio (ACCTID 111, 2.000, preparo `accountAWithOwnStatement`), então recusar todo vínculo desconhecido não basta;
    - DTASOF 01/04, posterior ao do controle, para não haver referência repetida (ADR-001);
    - USD: exige 2.000 e nenhum movimento;
    - dois STMTRS: exige nenhum movimento da 222 e, ou "recusado" (2.000, 1 transação), ou "separado" (1.000, 2 transações), em vez de "≠ 5.000";
    - as caracterizações seguem com os mesmos valores (100 e 1.000).
  - **M-10** (`CrossSourceDuplicationIT`): as contagens fixas de linhas (5 e 2) saíram do preparo compartilhado com os vermelhos e ficaram só nas caracterizações, porque uma S7-04 que deduplique na entrada é correta.
  - **M-12** (`CycleIntegrityTest`): além do vermelho da base (≠ HISTORY, S7-05), um novo vermelho `m12UnprovenCoverageRequiresIndeterminateAmount` exige Saldo Livre indeterminado (S7-10), como no M-15. Trocar só o rótulo mantendo 500, 440 e 470 não passa mais.
  - **Documentação:** MATRIX (M-08, M-10, M-12 e pendência da S7-03); TASKS (CA e nota da S7-05; notas da S7-04 e da S7-07 sobre "≥ esperado ou indeterminado com motivo"; nota da S7-02 sobre os `update` diretos de `balance_updated_at`); EVIDENCIA.
  - **Revisão:** subagente `reviewer` (mesmo modelo, independente só de contexto), 2 rodadas.
    - 1ª: APROVADO COM RESSALVAS. Importantes: o ramo "separado" do M-08 dependia de um empate de referência que a ADR-001 resolveria preservando a divergência; o CA da S7-05 ficava sem vermelho próprio. Menores: Javadoc antigo, contagem no ramo "separado", notas no TASKS. Todos tratados. A variante com a 222 primeiro não foi feita, com a concordância do revisor (a variante 1 já cobre).
    - 2ª: APROVADO. Nessa rodada, o revisor não reexecutou a suíte; os números abaixo são os medidos pelo Claude Code.
  - **Evidência:** 09/12/2026, America/Sao_Paulo, Linux x86_64, JDK 25.0.5.1, Docker 29.9.2. SHA `7a3adf3` com esta mudança não commitada.
    - Vermelhos isolados (11:32): M-10 4/2, M-08 8/4, CycleIntegrityTest 20/11 (testes/falhas), todos pela asserção esperada. Detalhes no `docs/integrity/EVIDENCIA.txt`.
    - `cd backend && ./mvnw verify` (11:33–11:34): 421 unidade (9 desabilitados) + 108 integração (14 desabilitados), 0 falha, 0 erro.
    - Frontend não tocado.
    - Limitações: sem CI; Testcontainers local.
  - **Pendências da revisão do Codex:** achados 7 (piso R$ 0,10 abaixo), 8 (resumo de Transações com `GET /accounts` falhando) e 9 (checklist do G1 sem o R-40), mais as ressalvas documentais restantes. O A-INV aguarda nova revisão por outro modelo e a aprovação do fundador.

- **Achado 4 da revisão do Codex (R-02, S7-01/A-INV): M-01b, M-03b e M-04b pareados com o mesmo gasto identificável, sessão de 09/12/2026 ("pode continuar de onde parou"). GO técnico; commit na `develop`. Só testes e documentação, sem `src/main`.**
  - **Pedido do revisor:** separar ordem temporal de inclusão financeira, com um ajuste posterior ao OFX no M-01 e a prova de inclusão do ajuste no controle M-03.
  - **Cenários** (`BalanceReferenceIT`): base comum com confirmação às 18h de 31/03 (1.500), perfil completo e o gasto manual G de 50,00 em 01/04 ("PADARIA EXEMPLO"), que dá 1.450, com o Saldo Livre determinado.
    - **M-01b:** extrato de 31/03 12h (LEDGERBAL 3.210,75). Esperado: exatamente 1.450 e a referência das 18h. Hoje: 3.210,75, e G some. Caracterização e vermelho `@Disabled`, a habilitar na S7-03.
    - **M-03b (controle):** extrato de 01/04 20h que lista G e um boleto de 270 (LEDGERBAL 1.180). Esperado: 1.180, ou 1.450 só com o Saldo Livre bloqueado (posição pendente da ADR-001). Recusa 1.130 (G contado duas vezes) e 1.450 sem bloqueio (otimista em 270). Verde hoje (1.180).
    - **M-04b:** o mesmo extrato sem G (LEDGERBAL 1.230). Mesmo oráculo. Hoje: 1.230, e G some. Caracterização e vermelho, a habilitar na **S7-04**, porque sem o vínculo manual × OFX não se distingue do M-03b.
    - CA da S7-03 e nota da S7-04 atualizados no TASKS.md.
  - **Apoio:** `AbstractIntegrityIT.bankStatementUntil` (DTEND explícito) e `manual()` com descrição.
  - **Documentação:** linhas próprias na MATRIX.md e saída dos vermelhos no EVIDENCIA.txt. Ressalva documental do Codex corrigida: M-02 e M-03 citavam o comando I em vez do I2. A base `beae135` foi esclarecida (o `src/main`; os testes estão em `363f42b`).
  - **Revisão:** subagente `reviewer` (mesmo modelo, independente só de contexto), 2 rodadas.
    - 1ª: REPROVADO. Bloqueador: o vermelho do M-04b aceitava 1.450 sem bloqueio, otimista diante do boleto. Importantes: o controle M-03b recusava a saída pendente da ADR-001; a descrição de G não batia com a linha do banco; o M-04b não podia ser habilitado na S7-03. Menores: texto do M-01b, colunas da MATRIX, ambiente na evidência. Todos corrigidos.
    - 2ª: APROVADO COM RESSALVAS. Importante: o nulo aceito não estava ligado à importação. Corrigido: a base afirma o Saldo Livre determinado antes do extrato. Menor: SHA na MATRIX, tratado no commit seguinte (`f985141`). Registro: o M-03b grava G duas vezes no histórico (backlog da S7-04).
  - **Evidência:** 09/12/2026, America/Sao_Paulo, Linux x86_64, JDK 25.0.5.1, Docker 29.9.2. SHA `12a3cec` com esta mudança não commitada.
    - Vermelhos isolados (comando I2 restrito a `BalanceReferenceIT`, 11:09): 13 testes, 5 falhas, todas vermelhos deliberados pela asserção esperada (2 novos: M-01b esperava 1450.00 e obteve 3210.75; M-04b esperava 1180.00 e obteve 1230.00).
    - `cd backend && ./mvnw verify` (11:09–11:10, versão final): 420 unidade (8 desabilitados) + 108 integração (14 desabilitados), 0 falha, 0 erro. Relatórios em `backend/target/surefire-reports` e `failsafe-reports`.
    - Frontend não tocado; não executado.
    - Limitações: sem CI; Testcontainers local.
  - **A-INV continua aguardando:** os dois pontos do parecer do Codex sobre o M-01 e o M-03 estão tratados, mas a reaprovação cabe a outro revisor (recomenda-se o Codex) e ao fundador. Pendências restantes da revisão do Codex: achados 6 a 9 e as demais ressalvas documentais.

- **Achado 5 da revisão do Codex (R-33, PRD §6.2): entrada decimal só como string JSON, pedido do fundador em 08/12/2026 ("Pode fazer isso"). GO técnico; commit na `develop`. Com este commit, o R-33 fica resolvido tecnicamente.**
  - **Defeito:** `PUT /accounts/{id}/balance` (e toda entrada `BigDecimal`) aceitava número JSON. Um cliente JavaScript que serializa 9007199254740993.00 como número já envia 9007199254740992, e a API gravava esse valor.
  - **Correção** (`JacksonConfig`):
    - deserializador global de `BigDecimal` que só aceita string JSON. Número, `""`, `"null"` e texto inválido → 400; antes, `""` e `"null"` viravam `null`;
    - mantém o limite de tamanho do Jackson (1000 caracteres);
    - os clientes de mercado usam um mapper próprio, porque a Brapi envia cotações como número (comentário em `MarketHttp`);
    - PRD §6.2.1 e §11 atualizados.
  - **Testes vistos falhando antes da correção:**
    - `AccountBalanceConfirmationIT.moneyMustBeAJsonStringNotANumber` (200 em vez de 400): número → 400 sem efeito; string exata → 200; `POST /transactions` numérico → 400;
    - `JacksonConfigTest.rejectsOversizedNumberBeforeConverting`, que falha sem o limite.
    - `JacksonConfigTest` também cobre o contrato completo.
  - **Testes existentes com a ENTRADA alterada, sem nenhuma asserção mudada:**
    - `ProfileIT`, com justificativa no teste: o comentário afirmava "aceita string ou número";
    - `quantity` de número para string em `LogPrivacyIT`, `ContributionIT`, `UserDeletionIT` e `OperationRetryIT`.
  - **Revisão:** subagente `reviewer` (mesmo modelo, independente só de contexto), 2 rodadas.
    - 1ª: APROVADO COM RESSALVAS. Importante: o limite de tamanho tinha sumido (risco de negação de serviço). Menores: contrato de `""` sem teste; mensagem do 400; documentação; asserção no POST; aviso no `MarketHttp`. Tratados; a mensagem do 400 foi para o backlog (P3).
    - 2ª: APROVADO.
  - **Evidência:** 08/12/2026, America/Sao_Paulo, Linux x86_64, JDK 25.0.5.1, Node 22.22.1, Docker 29.9.2. SHA `c6e9d72` com esta mudança não commitada.
    - `cd backend && ./mvnw verify` (12:54–12:55): 420 unidade (8 desabilitados) + 103 integração (12 desabilitados), 0 falha, 0 erro;
    - `cd frontend && npm test && npm run lint && npm run build` (12:55, frontend inalterado): 119 testes, lint sem aviso, build ok.
    - Limitações: sem CI; sem reteste manual.
  - **R-33:** resolvido tecnicamente (S7-12 de volta a `[x]`), com os três defeitos da reabertura corrigidos com teste e revisão. As revisões foram do mesmo modelo: recomenda-se uma revisão por outro modelo (Codex) antes do G1.

- **Achado 3 da revisão do Codex (R-33, RF-I9): renomear o cartão não desfaz mais um ciclo alterado em outra aba, pedido do fundador em 08/12/2026 ("já pode seguir para a próxima pendência"). GO técnico; commit na `develop`.**
  - **Defeito:** em Configurações, renomear um cartão reenviava `closingDay` e `dueDay` carregados quando o formulário abriu, e o `PUT /accounts/{id}` gravava o corpo inteiro. Um vencimento mudado de 12 para 5 em outra aba voltava para 12, o que pode tirar a fatura do horizonte e deixar o Saldo Livre otimista.
  - **Correção:**
    - backend: `UpdateAccountRequest` com campos opcionais, em que o omitido fica como está (nome, se vier, não pode ser em branco; `balance` continua proibido); fora de cartão, os dias dão 422;
    - frontend (`AccountsSettings.tsx`): envia só os campos alterados;
    - depois de um 409, a base de comparação relê só saldo e versão, e nome e ciclo continuam os que o formulário mostrou.
  - **Testes vistos falhando antes da correção:**
    - `AccountBalanceConfirmationIT.renamingACardKeepsACycleChangedInAnotherTab` (400 em vez de 200), que também confere saldo e confirmação intactos e o 404 para outro usuário;
    - `partialMetadataEditStillValidates`;
    - `SettingsPage.test.tsx`: "cartão: renomear não reenvia o ciclo…" e "cartão: depois de um 409, a nova tentativa não reenvia o vencimento…".
    - Nenhuma expectativa existente alterada.
  - **Revisão:** subagente `reviewer` (mesmo modelo, independente só de contexto), 2 rodadas.
    - 1ª: APROVADO COM RESSALVAS. Importante: depois de um 409, o defeito voltava pela base relida; corrigido com teste. Menores: Javadoc do `null` e testes de isolamento e de saldo intacto, tratados.
    - 2ª: APROVADO.
    - Registrados: limite do R-33 (duas abas editando o mesmo campo, a última vence) e evento publicado num PUT sem mudança (backlog P3).
  - **Evidência:** 08/12/2026, America/Sao_Paulo, Linux x86_64, JDK 25.0.5.1, Node 22.22.1, Docker 29.9.2. SHA `8eb34c1` com esta mudança não commitada.
    - `cd backend && ./mvnw verify` (12:23–12:25): 417 unidade (8 desabilitados) + 102 integração (12 desabilitados), 0 falha, 0 erro;
    - `cd frontend && npm test && npm run lint && npm run build` (12:25): 119 testes, lint sem aviso, build ok.
    - Limitações: sem CI; sem reteste manual na interface.
  - **R-33 continua aberto:** falta `balance` aceito como número JSON (achado 5).

- **Achado 1 da revisão do Codex (R-33): o onboarding não sobrescreve mais um lançamento feito em outra aba, pedido do fundador em 08/12/2026 ("Pode seguir"). GO técnico; commit na `develop`.**
  - **Defeito:** o onboarding lia a versão da corrente só no envio final e confirmava, com essa versão, o saldo digitado antes. Um gasto de R$ 100 lançado em outra aba nesse meio-tempo era apagado com HTTP 200. O mesmo acontecia na nova tentativa de um onboarding que falhou depois de criar a corrente.
  - **Correção** (`OnboardingPage.tsx`):
    - a versão da corrente é congelada uma única vez, ao entrar no passo do saldo (`useQuery(['accounts'])`), e revalidações do cache não a trocam;
    - a confirmação usa essa versão: 409 ou 404 voltam ao passo do saldo com uma mensagem por motivo (mudou, encontrada, apagada);
    - se não havia corrente e outra aba criou uma, a pessoa reconfirma, em vez de sobrescrever ou duplicar;
    - numa nova tentativa, o que esta sessão já gravou fica guardado com a versão devolvida: só regrava se o saldo mudou.
  - **Testes** (`OnboardingFlow.test.tsx`, fakeBackend com versão e 409/404):
    - 4 novos, vistos falhando com o código anterior: gasto em outra aba; corrente criada em outra aba; revalidação das contas; corrente apagada;
    - 1 novo para a regressão apontada pela revisão: saldo corrigido numa nova tentativa;
    - 1 expectativa alterada, com justificativa no teste: a nova tentativa esperava 1 PUT de reconfirmação e agora espera 0, com o saldo preservado.
  - **Revisão:** subagente `reviewer` (mesmo modelo, independente só de contexto), 2 rodadas.
    - 1ª: REPROVADO. Bloqueador: a nova tentativa descartava um saldo corrigido. Importante: a versão era congelada de novo a partir do cache, ao voltar e avançar. Menores: corrente apagada deixava a tentativa presa; mensagem enganosa. Todos corrigidos com teste.
    - 2ª: APROVADO.
    - Menores registrados no backlog: preencher o campo com o saldo atual depois do conflito; duplicação de reserva e cartão entre tentativas (anterior a este diff).
  - **Evidência:** 08/12/2026, America/Sao_Paulo, Linux x86_64, Node 22.22.1. SHA `c18317a` com esta mudança não commitada (só frontend).
    - `cd frontend && npm test && npm run lint && npm run build` (11:40): 117 testes em 18 arquivos, lint sem aviso, build ok.
    - O backend não foi tocado; a última execução foi nesta sessão, às 11:09, com o mesmo código do backend de `c18317a`: 417 + 100, 0 falha.
    - Limitações: sem CI; sem reteste manual na interface; o fakeBackend imita o contrato da S7-12, e o 409 real está coberto pelo `AccountBalanceConfirmationIT`.
  - **R-33 continua aberto:** faltam o vencimento do cartão restaurado ao renomear (achado 3) e `balance` aceito como número JSON (achado 5).

- **Achado 2 da revisão do Codex (R-36): conta fixa no cartão só sai de C com uma compra que a comprove, pedido do fundador em 08/12/2026 ("Pode prosseguir"). GO técnico; afrouxamento aceito pelo fundador em 08/12/2026 ("Sim, aceito").**
  - **Defeito:** qualquer compra recente em cada cartão desligava a proteção, e a conta no cartão saía de C. Exemplo: R$ 1.000, margem zero e assinatura de R$ 100 → livre 900; com uma compra de R$ 1 sem relação → 999.
  - **Correção** (`BillReconciler.pendingOnCard`, `CardInvoiceCalculator.invoiceDueFor`, `SafeToInvestEngine`):
    - a cobrança do mês, no dia de vencimento da conta, entra em C se cai numa fatura que vence no ciclo, pelo ciclo de algum cartão cadastrado (com vários cartões, vale o vencimento mais cedo), com o vencimento da fatura e sem marcar como vencida;
    - ela sai de C só com uma compra num cartão cadastrado, com palavra-chave, valor ±5% e data em [cobrança − 20, hoje], e na **mesma fatura** daquele cartão;
    - sem cartão cadastrado, segue o vencimento da própria conta;
    - o aviso `CARD_WITHOUT_RECENT_DATA` só fala das contas no cartão quando alguma entrou em C;
    - PRD §4.1 (linha de C) e §11 atualizados.
  - **Testes vistos falhando antes da correção:**
    - `SafeToInvestEngineTest`: `unrelatedCardPurchaseDoesNotRemoveCardBill` (o par do Codex), `futureCardChargeInAnInvoiceDueBeforePaydayIsACommitment`, `cardChargeWhoseInvoiceIsOutsideTheCycleIsNotACommitment`, `purchaseInAnotherInvoiceDoesNotProveTheChargeInThisCycle` e `cardWarningMentionsCardBillsOnlyWhenTheyAreInC`;
    - `BillReconcilerTest`: `purchaseOnAnUnknownCardDoesNotProveTheCharge`.
    - Bordas novas: vários cartões, virada de ano, uma compra só comprova uma cobrança, `invoiceDueFor` (dia do fechamento, virada de ano, fechamento 31 em fevereiro bissexto).
  - **Expectativas existentes alteradas, com justificativa no próprio teste:**
    - `SafeToInvestEngineTest.onlyPurchasesInTheLast30DaysCountAsCardData` exigia C = 0 depois de uma compra qualquer (o próprio defeito);
    - `BillReconcilerTest.billsChargedOnCardAreIgnored` foi substituído, porque contas no cartão eram sempre ignoradas.
  - **Afrouxamento deliberado:** uma cobrança cuja fatura vence fora do ciclo deixa de entrar em C, mesmo com o cartão sem dados (antes contava pelo vencimento da própria conta). É coerente com F e com o R-07, mas reduz a mitigação de 06/12.
  - **Revisão:** subagente `reviewer` (mesmo modelo, independente só de contexto), 2 rodadas.
    - 1ª: REPROVADO. Bloqueador: a compra de outra fatura (a cobrança do mês seguinte) comprovava a deste ciclo, e o livre subia para 1.000. Corrigido com teste visto falhando. Também corrigidos: texto do aviso, bordas sem teste, comentários, chave React duplicada no `SafeBalanceCard` com vários cartões e comentário do `billStatus.ts`.
    - 2ª: APROVADO COM RESSALVAS. A única ressalva é o aceite do fundador para o afrouxamento. A ordem dos avisos foi conferida e não quebra nada.
  - **Evidência:**
    - 08/12/2026, America/Sao_Paulo, Linux x86_64, JDK 25.0.5.1, Node 22.22.1, Docker 29.9.2. Relatórios em `backend/target/surefire-reports` e `backend/target/failsafe-reports`, contados só pelos XMLs desta execução (há XMLs antigos de execuções dos vermelhos no diretório).
    - Antes, SHA `f75056d`, árvore limpa: `cd backend && ./mvnw verify` (10:59–11:01), 406 unidade (8 desabilitados) + 100 integração (12 desabilitados), 0 falha, 0 erro.
    - Depois, `f75056d` com esta mudança não commitada:
      - `./mvnw verify` (11:09–11:10): 417 unidade (8 desabilitados) + 100 integração (12 desabilitados), 0 falha, 0 erro;
      - `cd frontend && npm test && npm run lint && npm run build` (11:08): 112 testes, lint sem aviso, build ok.
    - Limitações: sem CI; sem reteste manual na interface.
  - **Aceite do fundador** (08/12/2026): a cobrança cuja fatura vence fora do ciclo deixa de entrar em C. **R-36 continua aberto:** o contrato de confiança é a S7-10.
  - **Branch:** por decisão do fundador em 08/12/2026, o trabalho segue na branch `develop`; a `main` só recebe as mudanças quando os testes estiverem completos.

- **Revisão independente por outro modelo (Codex CLI) dos 16 commits não enviados (`beebdd0` a `e283353`), 08/12/2026. Veredito do conjunto: REPROVADO.** Revisor: Codex CLI (outro modelo). Registro feito pelo Claude Code. A revisão foi colada pelo fundador e não foi reexecutada aqui.
  - **Pareceres:**
    - A-INV/S7-01 REPROVADO: faltam o ajuste posterior ao OFX no M-01 e a prova de inclusão do ajuste no controle M-03;
    - ADR-001 APROVADO COM RESSALVAS: a resposta de inclusão precisa referenciar a confirmação vista, e a versão precisa corresponder ao saldo visto;
    - S7-12 REPROVADO;
    - conjunto dos commits REPROVADO.
  - **Defeitos confirmados pelo revisor** (ordem de gravidade):
    1. CRÍTICO, R-33: o onboarding lê `version` só no envio final e confirma o saldo digitado antes com ela. Um gasto de R$ 100 em outra aba é apagado com HTTP 200. O mesmo acontece no retry do onboarding. O teste `OnboardingFlow.test.tsx` aceita qualquer PUT em `/accounts/`.
    2. CRÍTICO, R-36: com cada cartão tendo uma compra recente qualquer, o motor desliga `includeCardBills`, e a conta fixa no cartão sai de C. Exemplo: R$ 1.000, assinatura de R$ 100 no cartão, nenhuma compra → livre R$ 900; com uma compra de R$ 1 → livre R$ 999 (`SafeToInvestEngine.java:117`; `SafeToInvestEngineTest.java:445` exige a retirada).
    3. ALTO, R-33/RF-I9: renomear o cartão reenvia `dueDay` e restaura um vencimento alterado em outra aba (`AccountsSettings.tsx:70`, `AccountService.java:54`).
    4. ALTO, R-02: M-01 e M-03 não separam ordenação temporal de inclusão financeira. Faltam controles pareados com o mesmo gasto identificável.
    5. ALTO, PRD §6.2: `PUT /accounts/{id}/balance` aceita `balance` como número JSON (`AccountDtos.java:56`).
    6. MÉDIO, R-03/R-04/R-34/R-38: vermelhos deliberados que aceitariam uma correção errada (M-08 USD e arquivo múltiplo, contagens fixas no M-10, rótulo HISTORY no M-12).
    7. MÉDIO, R-04/R-37: o piso fica R$ 0,10 abaixo da estimativa (100 ÷ 30 arredondado antes de multiplicar; D-07).
    8. MÉDIO: com `GET /accounts` falhando, o resumo de Transações volta a contar o pagamento de fatura como entrada e saída (`TransactionsPage.tsx:53`).
    9. MÉDIO, R-40: o checklist do G1 (S7-11) não cita o R-40, e perfis existentes com o dia do vale não são tratados.
  - **Suspeita para a S7-02:** uma resposta de inclusão dada sobre a confirmação A pode ser reaproveitada sobre a confirmação B (R-01/R-02, ADR-001).
  - **Ressalvas documentais:** a matriz aponta `beae135` em vez de `363f42b`; M-02/M-03 citam o comando I em vez do I2; a D-08 aparece como não decidida no PRD §0.7 e como adotada no §11; a ordem de migrations do TASKS.md põe a S7-02 antes da V3, que já existe.
  - **Conferência pelo Claude Code:** os achados 1 e 2 foram conferidos por leitura do código (`OnboardingPage.submit` e `SafeToInvestEngine`, `cardBillsUncovered`) e procedem. Os demais ainda não foram conferidos.
  - **Evidência do revisor** (relato, não executada nesta sessão): 08/12/2026, HEAD `e283353`, árvore limpa, JDK 25.0.5.1, Node 22.22.1, Docker 29.9.2, PostgreSQL 17.12.
    - `./mvnw verify`: 406 unidade (8 desabilitados) + 100 integração (12 desabilitados), 0 falha;
    - frontend: 112/112, lint e build ok;
    - em `363f42b`: 396 + 94 verdes;
    - vermelhos ativados: 27 falhas em `363f42b`, 24 no HEAD (as 3 de M-07 passaram a passar).
  - **Efeito nos documentos:** R-33 reaberto no `RISKS.md`; S7-12 volta a `[~]`; S7-01 continua `[~]`, com o A-INV reprovado.
  - **Próximo passo:** o fundador escolhe a ordem de correção (proposta: achados 1 e 2, depois 3 e 5, e então 4 e 6 com o complemento do A-INV) e decide D-01, D-08 e D-09 antes da S7-02. Não enviar os commits antes disso.

- **Vale + salário (R-40), pedido do fundador em 08/12/2026 ("Pode fazer o item 1 e registrar o 2"). GO técnico; commit por tarefa.**
  - **Achado:** o perfil aceita um só dia de pagamento, e o motor usa esse dia como fim do horizonte. Informar o dia do vale deixa de fora as obrigações até o pagamento principal, e o Saldo Livre sai otimista. Registrado como **R-40 (P0)**.
  - **Item 1, mitigação parcial:** texto de ajuda nos campos "Dia do pagamento" e "Salário líquido mensal", no cadastro inicial (`OnboardingPage.tsx`) e em Configurações (`ProfileSettings.tsx`): informar o dia do pagamento principal e somar o vale e o restante no salário.
  - **Item 2:** registrado no backlog (`P1`, "Várias datas de renda"), com CA mínimo; precisa de decisão de produto.
  - **Testes vistos falhando antes da correção:** `OnboardingPage.test.tsx` e `SettingsPage.test.tsx` ("orienta quem recebe vale…", via `toHaveAccessibleDescription`). Nenhuma expectativa existente alterada.
  - **Revisão:** não feita; a mudança é só de texto de ajuda, sem lógica.
  - **Evidência:** 08/12/2026, America/Sao_Paulo, Linux x86_64, Node 22.22.1. SHA `fb5d99a` com esta mudança não commitada. `cd frontend && npm test && npm run lint && npm run build` (02:29): 112 testes em 18 arquivos, lint sem aviso, build ok. Backend não foi tocado; a última execução é a desta sessão às 01:24 (406 + 100, 0 falha). Limitações: sem CI. O frontend da stack local (127.0.0.1:8090) foi reconstruído e o texto novo foi conferido no bundle servido.
  - **R-40 continua aberto:** o texto depende de a pessoa lê-lo, e o P0 bloqueia o beta até a correção.

- **9º erro do teste manual: compose publicava o frontend em 0.0.0.0 por padrão, pedido pelo fundador em 08/12/2026 ("Sim"). GO técnico; commit por tarefa.**
  - **Defeito:** `docker-compose.yml` usava `${FRONTEND_BIND:-0.0.0.0}`. O app em HTTP puro, com login, senha e token, ficava acessível pela rede, e o Docker publica portas por fora do ufw.
  - **Correção:**
    - o padrão passa a ser `127.0.0.1` no compose e no `.env.example`;
    - README com a mesma regra nos três lugares ("`0.0.0.0` só de propósito, numa rede confiável ou atrás de TLS");
    - nota de atualização para `.env` antigos, que ainda trazem `FRONTEND_BIND=0.0.0.0` e prevalecem sobre o padrão;
    - proxy TLS em outro host usa o IP da interface privada.
  - **Teste:** `docker compose config --format json` antes mostrava `host_ip` 0.0.0.0 (pelo diff); depois mostra `127.0.0.1` por padrão e `0.0.0.0` só com `FRONTEND_BIND=0.0.0.0`. Postgres continua em 127.0.0.1 e o backend sem porta publicada. Sem suíte: nenhum código de aplicação alterado.
  - **Revisão:** subagente `reviewer` (mesmo modelo, independente só de contexto) APROVADO COM RESSALVAS. Todas foram tratadas: caminho de atualização do `.env`, redação única nos três arquivos, proxy em outro host e comentário do topo do compose. Registro fora do escopo: `spring-boot:run` escuta em todas as interfaces, mas lá o ufw vale, porque não é uma porta do Docker.
  - **Evidência:** 08/12/2026, America/Sao_Paulo, Linux x86_64, Docker 29.9.2. SHA `cc11e0b` com esta mudança não commitada. Limitações: sem subir a stack com o novo padrão (verificado pela configuração resolvida); o `.env` local não define `FRONTEND_BIND`, então já usa o novo padrão.

- **8º erro do teste manual: e-mail duplicado revela cadastro. Tratado só na documentação por decisão do fundador em 08/12/2026; nenhum código alterado.**
  - **Análise:**
    - o login já não revela (mesma resposta e hash fictício para igualar o tempo, `AuthService.login`);
    - o cadastro responde 409 "Este e-mail já está cadastrado." sem gerar hash, ou seja, mais rápido;
    - como o cadastro já devolve o token, sucesso e falha sempre se distinguem, e uma mensagem neutra não fecharia o vazamento.
    - A correção completa seria a confirmação por e-mail (provedor SMTP, dependência nova, migration).
  - **Decisão do fundador:** manter a mensagem clara e conter a enumeração pelo limite de tentativas da S8-04. Foram atualizados o R-14 no `RISKS.md` e o CA da S8-04 no `TASKS.md`, que agora cobre o `POST /auth/register`.
  - **Status:** resolvido só documentalmente. O R-14 continua aberto (AGENTS.md, "Tipos de aprovação").
  - Sem suíte nem revisão: a mudança é só documental.

- **7º erro do teste manual: valores cortados no celular, pedido pelo fundador em 08/12/2026 ("pode seguir"). GO técnico; commit por tarefa.**
  - **Defeito**, reproduzido no Chrome headless a 360 px com valores grandes, só na tela de Transações:
    - o resumo em 3 colunas truncava Entradas e Saídas ("R$ 38.…");
    - nas linhas, o seletor de categoria e o valor espremiam a descrição até 8 px de largura, com uma letra por linha.
    - Início, Contas fixas e Configurações não tinham nada cortado.
  - **Correção** (`TransactionsPage.tsx`, só classes):
    - no celular, o resumo vira uma lista de linhas "rótulo … valor", sem `truncate`; de `sm` em diante continua em 3 colunas;
    - na linha de lançamento, a descrição ocupa a linha inteira no celular, com o seletor e o valor abaixo;
    - o valor passa de `w-28` para `min-w-28 shrink-0`.
  - **Teste:** layout não é mensurável no jsdom. A reprodução foi uma varredura por CDP que lista elementos de texto cortados (`scrollWidth > clientWidth` com overflow ou reticências) ou fora da tela.
    - Antes: 6 ocorrências em `/transacoes` a 360 px.
    - Depois: nenhuma em `/`, `/transacoes`, `/contas-fixas` e `/configuracoes`, a 320, 360, 390 e 1280 px.
    - As capturas foram conferidas visualmente e ficaram no scratchpad efêmero.
    - Nenhuma expectativa de teste alterada.
  - **Revisão:** não feita; a mudança é só de layout (classes CSS).
  - **Evidência:**
    - 08/12/2026, America/Sao_Paulo, Linux x86_64, Node 22.22.1, Docker 29.9.2, Chrome headless. SHA `7de3f5c` com esta mudança não commitada.
    - `cd frontend && npm test && npm run lint && npm run build` (02:10): 110 testes em 18 arquivos, lint sem aviso, build ok.
    - Stack local em 127.0.0.1:8090 com o LLM desligado e um usuário fictício, excluído no fim via `DELETE /me` (204). A stack foi derrubada.
    - Backend não foi tocado; a última execução é a desta sessão às 01:24 em `4e37bb4` (406 + 100, 0 falha).
    - Limitações: sem CI; sem aparelho real (só emulação de viewport); o teste automatizado de layout não fica na suíte.

- **6º erro do teste manual: eixo do gráfico do simulador com rótulos repetidos, pedido pelo fundador em 08/12/2026 ("pode seguir"). GO técnico; commit por tarefa.**
  - **Defeito:** o eixo Y do `CompoundSimulatorChart` usava `Math.round(v / 1000) + " mil"`. Com aportes pequenos, as marcas 0, 500, 1.000, 1.500 e 2.000 apareciam como "0 mil, 1 mil, 1 mil, 2 mil, 2 mil".
  - **Correção:** novo `formatAxisValue` em `lib/format.ts`, com notação compacta pt-BR de até 2 casas ("500", "1,5 mil", "1,25 mi"). É só o rótulo do eixo: barras, tooltip e tabela continuam com as strings do backend.
  - **Testes vistos falhando antes da correção:** em `format.test.ts`, o formatador antigo foi extraído sem mudar o comportamento, e três testes falharam: passos de 500 e 250 (3 e 2 rótulos distintos em vez de 5) e "500" saindo como "1 mil". Nenhuma expectativa existente alterada.
  - **Revisão:** não feita. A mudança é só o rótulo do eixo do gráfico, sem tocar motores, dinheiro calculado, segurança, migrations ou IA.
  - **Evidência:**
    - 08/12/2026, America/Sao_Paulo, Linux x86_64, Node 22.22.1. SHA `37536e2` com esta mudança não commitada (só frontend).
    - `cd frontend && npm test && npm run lint && npm run build` (02:04): 110 testes em 18 arquivos, lint sem aviso, build ok.
    - Backend não foi tocado; a última execução é a desta sessão às 01:24 em `4e37bb4` (406 + 100, 0 falha).
    - Limitações: sem CI; sem reteste manual na interface (o gráfico não foi conferido visualmente).

- **5º erro do teste manual: pagamento de fatura contado como entrada e como saída no resumo de Transações, pedido pelo fundador em 08/12/2026 ("pode seguir"). GO técnico; commit por tarefa.**
  - **Defeito:** o resumo da página (Entradas, Saídas) somava a saída do pagamento na corrente, a entrada do pagamento no cartão e as compras do cartão. Um pagamento de R$ 1.000 inflava as duas colunas em R$ 1.000.
  - **Correção** (`lib/transactions.ts`, `TransactionsPage.tsx`): com um cartão cadastrado, `CREDIT_CARD_PAYMENT` fica fora de Entradas e Saídas, como já faz o `CardInvoiceCalculator`, e um aviso diz quantos pagamentos ficaram de fora. Sem cartão cadastrado, o pagamento é o único registro do gasto e continua como saída. A soma continua em centavos BigInt. O Saldo Livre não muda.
  - **Testes vistos falhando antes da correção:** `transactions.test.ts` (novo; entradas 5500.00 em vez de 4500.00) e `TransactionsPage.test.tsx` ("com cartão cadastrado…"). Também foram adicionados os casos sem cartão e do filtro só com pagamentos. Nenhuma expectativa existente alterada.
  - **Revisão:** subagente `reviewer` (mesmo modelo, independente só de contexto). 1ª rodada APROVADO COM RESSALVAS: o aviso afirmava algo falso para quem não tem cartão (corrigido com o critério `hasCard` e teste); plural; teste do filtro. 2ª rodada APROVADO: teste que podia ficar instável e concordância do texto, os dois corrigidos. `TRANSFER` e cartão sem extrato importado foram para o backlog (P3).
  - **Evidência:**
    - 08/12/2026, America/Sao_Paulo, Linux x86_64, JDK 25.0.5.1, Node 22.22.1, Docker 29.9.2. SHA `15f6c61` com esta mudança não commitada (só frontend).
    - `cd frontend && npm test && npm run lint && npm run build` (01:41): 103 testes em 18 arquivos, lint sem aviso, build ok.
    - Backend não foi tocado; a última execução é a desta sessão às 01:24 em `4e37bb4` (406 + 100, 0 falha).
    - Limitações: sem CI; sem reteste manual na interface.

- **4º erro do teste manual: data de confirmação do saldo em UTC, pedido pelo fundador em 08/12/2026 ("pode seguir para o próximo erro"). GO técnico; commit por tarefa.**
  - **Defeito:** em Configurações, "Atualizado em" usava `balanceUpdatedAt.slice(0, 10)`, ou seja, o dia em UTC. Uma confirmação entre 21h e meia-noite em Brasília aparecia com a data do dia seguinte.
  - **Correção:** `AccountsSettings.tsx` passa a usar `brazilDayOf` (`lib/today.ts`), o mesmo critério do `QuickEntryForm` e do backend (`atZone(TimeConfig.BRAZIL)`). Nenhum outro ponto do frontend corta instantes por texto (conferido com grep).
  - **Teste visto falhando antes da correção:** `SettingsPage.test.tsx`, "confirmação às 22h30 de 06/12 em Brasília (01h30 UTC de 07/12) mostra 06/12". O caso de controle (00h30 de 07/12 → 07/12) passa antes e depois. Nenhuma expectativa existente alterada.
  - **Revisão:** não feita, porque a mudança é só de exibição de data, sem tocar motores, dinheiro, segurança, migrations ou IA (critério do `CLAUDE.md`).
  - **Evidência:**
    - 08/12/2026, America/Sao_Paulo, Linux x86_64, JDK 25.0.5.1, Node 22.22.1, Docker 29.9.2. SHA `4e37bb4`; o backend rodou com a árvore limpa, e o frontend com esta mudança não commitada.
    - `cd backend && ./mvnw verify` (01:24–01:27): 406 unidade (8 desabilitados) + 100 integração (12 desabilitados), 0 falha, 0 erro. Log em `/tmp/claude-1000/s/178972550149/scratchpad/verify-before.log` (efêmero).
    - `cd frontend && npm test && npm run lint && npm run build` (01:25): 97 testes em 17 arquivos, lint sem aviso, build ok.
    - Limitações: sem CI; sem reteste manual na interface.

- **R-36, mitigação parcial ("cartão sem dados"), 3º erro do teste manual, pedida pelo fundador em 06/12/2026 ("pode seguir para o próximo erro"). GO técnico; commit por tarefa.**
  - **Defeito:** um cartão sem lançamentos aparecia como "Faturas do cartão: −R$ 0,00", e a conta fixa no cartão (streaming, R$ 39,90) sumia do cálculo, porque o `BillReconciler` supõe que ela já está na fatura.
  - **Correção provisória**, no espírito do piso do R-04, até a S7-10 (critério L5) e sujeita à D-04:
    - um cartão sem compras em [hoje − 29, hoje] gera o aviso `CARD_WITHOUT_RECENT_DATA`;
    - havendo contas fixas no cartão, elas entram em C, sempre pendentes, nunca vencidas nem quitadas por saída da corrente;
    - conta fixa no cartão sem nenhum cartão cadastrado gera `CARD_BILL_WITHOUT_CARD` e também entra em C;
    - a linha de faturas mostra "sem dados recentes" no lugar de R$ 0,00;
    - Contas fixas mostra "Pendente" quando o motor conta a conta;
    - o explicador ganhou os dois templates, sem número.
  - **Custos aceitos:**
    - pode contar em dobro uma conta que esteja num cartão com dados quando outro cartão está sem dados (lado seguro);
    - um cartão parado cadastrado gera aviso permanente até ser excluído (registrado no R-36 e na S7-10).
  - **Testes vistos falhando antes da correção:**
    - 7 testes novos no `SafeToInvestEngineTest`;
    - 1 em `billStatus.test.ts` e 2 em `SafeBalanceCard.test.tsx`.
    - Nenhuma expectativa existente alterada.
  - **Revisão:** subagente `reviewer` (mesmo modelo, independente só de contexto) APROVADO COM RESSALVAS. Corrigidas com teste: aviso falso de conta vencida; estorno contado como compra; quitação pela corrente; rótulo sem cartão; status da tela de contas. Registradas: cartão parado (R-36 e S7-10); datas futuras não contam como cobertura (lado seguro).
  - **Evidência:**
    - 06/12/2026, America/Sao_Paulo, Linux x86_64, JDK 25.0.5.1, Node 22.22.1, Docker 29.9.2. SHA `a21bb0d` com esta mudança não commitada.
    - `cd backend && ./mvnw verify` (22:08–22:09): 406 unidade (8 desabilitados) + 100 integração (12 desabilitados), 0 falha, 0 erro. Log em `/tmp/finpulse-r36-final.log`.
    - `cd frontend && npm test && npm run lint && npm run build` (22:09): 95 testes em 17 arquivos, lint sem aviso, build ok.
  - **Reteste manual** com usuário fictício novo (corrente R$ 4.000, cartão sem lançamentos, streaming R$ 39,90 e academia R$ 99,00 no cartão):
    - C = R$ 138,90, faturas "sem dados recentes", aviso do cartão;
    - Saldo Livre conferido à mão;
    - Contas fixas mostra "Pendente".
    - A stack foi derrubada. Limitações: sem CI; automação por CDP.
  - **R-36 continua aberto:** o contrato de confiança, com indeterminado e LIMITED, é a S7-10.

- **S7-12 (R-33), 2º erro do teste manual, autorizada pelo fundador em 06/12/2026 ("pode seguir com ele"). GO técnico; commit autorizado pelo fundador em 06/12/2026.** Defeito, reproduzido na tela: com o formulário de edição aberto (R$ 3.280) e um gasto de R$ 200 lançado em outra aba, salvar só o nome restaurava R$ 3.280 e apagava o gasto. **D-08 adotada como proposta na ADR-001:** comandos separados + versão.
  - Backend:
    - `PUT /accounts/{id}` altera só nome e ciclo do cartão. Um `balance` no corpo dá **400** (`@Null`, em vez de ser ignorado: ignorar mostraria "salvo" sem gravar o saldo declarado).
    - Novo `PUT /accounts/{id}/balance {balance, expectedVersion}` sob `FOR UPDATE`; responde **409** se a versão mudou.
    - Migration nova `V3__account_version.sql` e `@Version` em `Account`; `version` exposta no DTO.
  - Frontend:
    - Configurações confirma o saldo só se ele mudou, comparando strings decimais, sem `Number`.
    - Em 409 relê a versão, mantém o valor digitado e mostra o saldo registrado.
    - Falha parcial recarrega os dados.
    - "Salvar" sem mudança diz "Nada foi alterado."
    - Novo botão "Confirmar este saldo" para confirmar o mesmo valor.
    - O onboarding usa a confirmação com a versão lida.
  - **Testes vistos falhando antes da correção:**
    - `AccountBalanceConfirmationIT` (8 casos, incluindo o ciclo do cartão e o 400 do cliente antigo);
    - os vermelhos do R-33 da S7-01, agora habilitados: `BalanceReferenceIT.renamePreservesConfirmation`, `m07StaleTabRenameDoesNotLoseConcurrentExpense` e `MetadataTemporalIntegrityTest.m07MetadataEditDoesNotRequireBalance`;
    - 7 testes novos em `SettingsPage.test.tsx`, que falham com o componente antigo e com as duas versões reprovadas em revisão.
  - **Expectativas de testes existentes alteradas, com justificativa no próprio teste:**
    - `AccountIT.updatesOwnAccount`: a validação de 2 casas e a normalização 321,9 → 321,90 passaram para a confirmação.
    - `AccountIT.isolatesAccountsBetweenUsers`: o corpo vai sem saldo, e foi acrescentado o 404 no `/balance`.
    - `CashflowIT.cacheIsInvalidatedOnWrites`: o saldo é confirmado pelo comando novo; o valor esperado, 6000,00, não mudou.
    - Caracterizações da S7-01 que afirmavam o comportamento antigo:
      - `m07CharacterizesStaleTabRenameRestoringOldBalance` saiu da suíte. O resultado anterior (saldo de volta a 1.500, gasto perdido) segue registrado na MATRIX (M-07) e no EVIDENCIA.txt, o que atende o CA "caracterização continua registrada".
      - O contrato antigo foi trocado por `m07UpdateRejectsBalanceAndAccountHasMappedVersionField`.
  - **Revisão:** subagente `reviewer` (mesmo modelo, independente só de contexto, R-30).
    - 1ª rodada REPROVADO. Achados: `Number()` na comparação de dinheiro, formulário preso após 409, falta de confirmação do mesmo valor, `balance` ignorado em silêncio, CA do cartão sem teste.
    - 2ª rodada APROVADO COM RESSALVAS: 409 seguido de "Salvar" dava sucesso sem gravar; falha parcial sem invalidar o cache; rótulo do botão; metadados relidos no 409.
    - Todos os achados foram corrigidos com teste. `m07MetadataEditDoesNotRequireBalance` ficou redundante com o teste do contrato; foi mantido por ser o vermelho planejado da S7-01.
    - No commit, os trechos do R-04 e da S7-12 em `CashflowIT` e `OnboardingPage.tsx` foram separados em commits distintos.
  - **Evidência:**
    - 06/12/2026, America/Sao_Paulo, Linux x86_64, JDK 25.0.5.1, Node 22.22.1, Docker 29.9.2.
    - SHA `beae135`; a árvore tem S7-01, R-04 e S7-12 não commitados.
    - `cd backend && ./mvnw verify` (21:43–21:44): 400 unidade (8 desabilitados) + 100 integração (12 desabilitados), 0 falha, 0 erro. Log em `/tmp/finpulse-r33-final.log`; relatórios em `backend/target/surefire-reports` e `failsafe-reports`.
    - `cd frontend && npm test && npm run lint && npm run build` (21:48): 92 testes em 17 arquivos, lint sem aviso, build ok.
  - **Reteste manual** (stack em 127.0.0.1:8090, LLM desligado, migration V3 aplicada sobre o banco local existente):
    - renomear com aba velha preservou o gasto (R$ 3.080);
    - confirmar com aba velha deu 409 com saldo intacto, e salvar de novo sem redigitar gravou o valor declarado com a versão relida;
    - "Confirmar este saldo" e "Nada foi alterado." funcionaram;
    - PUT antigo com saldo deu 400 sem alterar nada.
    - A stack foi derrubada depois.
    - Limitações: sem CI; automação por CDP; capturas no scratchpad efêmero.

- **Correção do 1º erro do teste manual (R-04/R-38), mitigação parcial, pedida pelo fundador em 06/12/2026.** No teste manual pela interface, o CSV de um cartão com uma única compra de 10/11 abriu 27 dias de "histórico". Os essenciais caíram de R$ 1.749,90 (estimativa) para R$ 407,10, e o Saldo Livre subiu de R$ 0,00 para R$ 981,33. Correção em `SafeToInvestEngine.essentials`: com histórico, a média diária da categoria nunca fica abaixo da estimativa declarada ÷ 30 (basis `ESTIMATE`), e o aviso de histórico parcial informa isso. Registrada no PRD §4.1 e §11. **R-04 e R-38 continuam abertos:** categorias sem estimativa seguem expostas (M-12), e a S7-05 decide se mantém o piso.
  - Teste de regressão `SafeToInvestEngineTest.sparsePartialHistoryNeverProjectsBelowDeclaredEstimate`: sem a correção falhou com 6,11 em vez de 30,00, o mesmo valor visto na tela. `fullHistoryBelowEstimateAlsoUsesEstimate` falhou com 46,00 em vez de 230,00. Também foram adicionados `historyAboveEstimateKeepsHistory` e `refundsThatCancelSpendingStillRespectEstimateFloor`.
  - **Expectativa de teste existente alterada, com justificativa:** `CashflowIT.cacheIsInvalidatedOnWrites` afirmava `PARTIAL_HISTORY` para o mercado depois de uma padaria de R$ 10 há 20 dias. Isso era o próprio R-04 (0,50/dia no lugar de 30,00/dia). O teste passa a afirmar `ESTIMATE` e 30,00. A invalidação do cache continua provada pela troca do aviso `SHORT_HISTORY` → `PARTIAL_HISTORY`.
  - Frontend: os textos de ajuda do onboarding e de Configurações passam a dizer que a estimativa vale como piso.
  - **Revisão:** subagente `reviewer` (mesmo modelo, independente só de contexto) APROVADO COM RESSALVAS. Tratadas: registro no PRD, RISKS e TASKS; aviso enganoso; teste de estorno. Registrado na S7-05: aviso no ramo HISTORY; viés de arredondamento herdado (R-37).
  - **Evidência:** 06/12/2026, America/Sao_Paulo, Linux x86_64, JDK 25.0.5.1, Node 22.22.1, Docker 29.9.2. SHA `beae135`, com a árvore da S7-01 e esta correção não commitadas. `cd backend && ./mvnw verify` (21:25–21:27): 400 unidade (9 desabilitados) + 94 integração (14 desabilitados), 0 falha, 0 erro; log em `/tmp/finpulse-r04-final.log`. `cd frontend && npm test && npm run lint && npm run build` (21:19): 86 testes em 17 arquivos, lint sem aviso, build ok.
  - **Reteste manual:** stack local em 127.0.0.1:8090 com LLM desligado, novo usuário fictício, mesmo cenário. Essenciais R$ 1.749,90 com "sua estimativa" em cada item, Saldo Livre R$ 1.154,25 conferido à mão. A stack foi derrubada depois. Limitações: sem CI; teste manual feito por automação do navegador (CDP), com capturas no scratchpad efêmero.
  - **Outros achados do teste manual, ainda sem tratamento:**
    - ~~data de confirmação em Configurações usa o dia UTC~~ (corrigido em 08/12/2026, ver acima);
    - ~~resumo de Transações conta o pagamento de fatura como entrada e como saída~~ (corrigido em 08/12/2026, ver acima);
    - ~~eixo do gráfico com rótulos repetidos~~ (corrigido em 08/12/2026, ver acima);
    - ~~mobile com valores cortados~~ (corrigido em 08/12/2026, ver acima);
    - ~~e-mail duplicado revela cadastro~~ (decisão de 08/12/2026: tratar na S8-04; R-14 aberto);
    - ~~compose expõe a 8090 em 0.0.0.0 por padrão~~ (corrigido em 08/12/2026, ver acima).

### Estado anterior (S7-01, mesmo dia)

- **S7-01: A-INV com GO técnico, aguardando a aprovação do fundador.** A investigação foi aberta com autorização em 06/12/2026. Ela não fecha nenhum risco: todos continuam abertos. A [matriz](docs/integrity/MATRIX.md) cobre M-01 a M-15 com as colunas obrigatórias. Cada P0 tem um vermelho deliberado (R-02, R-03, R-04, R-07, R-33, R-34, R-35 e R-36); o R-01 está caracterizado como ambiguidade (M-05, D-01). A [ADR-001](docs/adr/ADR-001-modelo-temporal-do-saldo.md) propõe, para aprovação, confirmação com referência, trilha de ajustes, comandos separados e versão. D-01, D-08 e D-09 seguem para decisão.
- **Complemento desta sessão (Claude Code):** novos ITs de efeito persistido, sobre uma base comum (`AbstractIntegrityIT`, relógio de 02/04/2026 12:00 em São Paulo):
  - R-03 / M-10 (`CrossSourceDuplicationIT`): F = 7,00 em vez de 13,50 (CSV × OFX no cartão) e 12,00 em vez de 16,00 (manual × OFX na corrente). Com uma só fonte, os controles dão os valores corretos.
  - R-34 / M-08 (`StatementIdentityIT`): o extrato da conta 222 grava 9.999 na conta A; um extrato em USD grava 100; um arquivo com dois extratos é mesclado; um extrato sem ACCTID grava saldo e movimento.
  - R-35 / M-09 (`OperationRetryIT`): o reenvio com a mesma `Idempotency-Key` repete o efeito. No lançamento, 1.700 e duas transações. No aporte, corrente 1.160, reserva 200, 4 ITUB4 e dois aportes.
  - M-01, M-04 e M-07 com duas abas (`BalanceReferenceIT`): extrato das 12h sobrescreve a confirmação das 18h; o gasto de 50 some; a aba velha restaura 1.500.
  - M-13 (`ObligationWindowIT`): a fatura vencida há mais de 150 dias sai como F = 0,00. O controle dentro da janela também dá 0,00, então o teste mede o efeito combinado com o corte em `cycleStart`.
  - Nenhuma linha em `src/main`, nenhuma migration, nenhuma expectativa de teste commitado alterada.
- **Revisão:** subagente `reviewer` (mesmo modelo; independente só de contexto, R-30), **APROVADO COM RESSALVAS**, A-INV GO técnico condicionado ao registro desta evidência (ressalva 1, feita aqui). Corrigido: o M-04 não exige mais `balanceUpdated=true`; controle do M-13 dentro da janela; a atribuição do M-02 na matriz; a localização dos logs; comentários sobre status livre. Registrado na matriz para a S7-03, S7-04 e S7-07: vínculo do ACCTID pressuposto no M-08 (depende da D-09); vermelho da variante 3 mais fraco que o RF-I10; valor exato nos vermelhos do M-10 e do M-13. **Limitação:** portão revisado só pelo mesmo modelo; recomenda-se uma revisão por outro CLI (Codex) antes da aprovação.
- **Evidência desta sessão:** 06/12/2026, America/Sao_Paulo, Linux x86_64, JDK 25.0.5.1, Docker 29.9.2, Testcontainers local. SHA `beae135`.

| Execução | Árvore | Comando | Resultado | Hora |
| :--- | :--- | :--- | :--- | :--- |
| Base | Mudanças da investigação anterior não commitadas | `cd backend && ./mvnw verify` | 396 unidade (9 desabilitados) + 69 integração (2 desabilitados), 0 falha, 0 erro | 20:46–20:47 |
| I2 (vermelhos ativados) | Com o complemento | comando I2 da [matriz](docs/integrity/MATRIX.md) | 28 testes: 14 verdes, 14 falhas deliberadas, todas por asserção; 0 erro | 20:59–21:00 |
| Regressão final | Com o complemento | `cd backend && ./mvnw verify` | 396 unidade (387 aprovados, 9 desabilitados) + 94 integração (80 aprovados, 14 desabilitados), 0 falha, 0 erro, nenhum ignorado por outro motivo. Controles da S6-03: BalanceAdjustmentRuleTest 2/2, ManualBalanceIT 9/9, ImportIT 7/7 | 21:00–21:01 |

  Logs (não versionados): `/tmp/finpulse-s701-complemento-i2.log` e `/tmp/finpulse-s701-complemento-final.log`. Relatórios em `backend/target/surefire-reports` e `backend/target/failsafe-reports`. [Saídas selecionadas](docs/integrity/EVIDENCIA.txt). Limitações: sem CI, sem frontend (não foi tocado), sem teste manual, sem dados reais.
- **Próximo passo:** aprovação do A-INV e da ADR-001 pelo fundador (de preferência depois de uma revisão do Codex), decisões D-01, D-08 e D-09, commit da S7-01 e depois S7-02 ∥ S7-12.

### Relato da sessão Codex de 06/12/2026 (20:24–20:30), substituído pelo complemento acima

- A-INV NO-GO pelo revisor Mencius (mesmo modelo): R-03, R-34 e R-35 sem efeito persistido; parciais em M-01, M-04, M-07 e M-13. Implementação por Codex com os subagentes Avicenna e Fermat. Regressão reportada: 396 + 69, 0 falha.

### Estado reportado em beae135

- **Estágio estratégico:** MVP avançado, em transição para confiabilidade operacional e validação de produto (PRD §0).
- **A-DOC:** parecer documental APROVADO COM RESSALVA do subagente revisor Copernicus (mesmo modelo, contexto independente). Confrontou o diff de PRD e TASKS com os dois achados de 1e06513. Ressalva tratada: L2 abrange estimativas fornecidas pelo painel ou no cadastro. A S7-10 cobre recuperação por categoria e recálculo. A S7-08 cobre o 404 com a flag desligada antes da exposição externa.
- **GO para a correção do teste de cache.** O cenário usa salário no dia 5 e vencimento no dia 15. Há uma única ocorrência no ciclo, mesmo com antecipação bancária. Preservadas as expectativas de total de 100,00 e nome Internet após a criação da conta. O vencimento no dia do salário tem cobertura dedicada em BillReconcilerTest. Próxima tarefa planejada: S7-01, mediante autorização de abertura da Sprint 7.
- **Revisão independente:** subagente Huygens, mesmo modelo e contexto independente, APROVADO por inspeção do diff. A limitação preexistente de outro teste (horizonte de 32 dias) está no backlog.
- **Evidência de 06/12/2026, 14:45–14:47 (America/Sao_Paulo):** Linux x86_64, JDK 25.0.5.1, Docker 29.9.2, Testcontainers local. Em `303d6dc`, árvore limpa no início, `cd backend && ./mvnw verify > /tmp/finpulse-cache-before.log 2>&1`: 362 unitários aprovados, 66 integrações com uma falha (100,00 esperados e 200,00 obtidos), zero erros ou ignorados. No mesmo SHA com CashflowIT modificado, `cd backend && ./mvnw verify > /tmp/finpulse-cache-after.log 2>&1`: 362 unitários e 66 integrações aprovados, zero falhas, erros ou ignorados. Relatórios em `backend/target/surefire-reports` e `backend/target/failsafe-reports`. Verificação auxiliar local `java -cp backend/target/classes /tmp/FinpulseCacheCalendar.java`: uma única ocorrência em cada uma das 36.525 datas de 2000 a 2099. Sem teste manual ou frontend, mudança restrita ao cenário de teste e à documentação.

### Estado reportado em 303d6dc

- **NO-GO técnico:** suíte de referência vermelha. Regularizar o cenário temporal de CashflowIT em tarefa própria. Sprint 7 aguarda autorização do fundador.
- **Evidência da sessão:** base `1e06513`, árvore com alterações documentais não commitadas. 2026-12-06 14:40–14:42 (America/Sao_Paulo), Linux x86_64, JDK 25.0.5.1 e Testcontainers local. `cd backend && ./mvnw verify > /tmp/finpulse-adoc-revisao.log 2>&1`: 362 unitários aprovados, 66 integrações com uma falha, zero erros ou ignorados. Relatórios em `backend/target/surefire-reports` e `backend/target/failsafe-reports`. `java -cp backend/target/classes /tmp/FinPulseCicloAdoc.java` reproduziu no motor, com hoje fixado em 06/12/2026, salário no dia 5 e recorrência de 100 no dia 5, os vencimentos de 05/12 e 05/01 dentro do intervalo inclusivo 04/12–05/01. O teste espera apenas um. Reprodução local temporária, sem teste manual ou execução do frontend. Nenhum risco financeiro encerrado.

### Parecer histórico de 1e06513

- **A-DOC da RESET-002 — NO-GO**, revisão independente por Codex CLI em 2026-12-06. A Sprint 7 aguarda nova aprovação documental e autorização própria.
- **Bloqueador de planejamento:** o PRD §13.1 exige todo o contrato do §12.2 no G1, inclusive o 404 de aportes com a flag desligada. A S7-08 implementa a flag e está explicitamente fora do G1. Explicitar quais testes pertencem à S7-10/G1 e quais dependem da S7-08 antes do beta.
- **Lacuna da proposta 1:** o teste de essenciais ausentes exige motivo e ausência de valor. Não exige que a pessoa possa informar a estimativa da categoria indicada e obter o recálculo. Registrar esse caminho de recuperação nos critérios da proposta.
- **Evidência:** `e56c00b`, árvore limpa na avaliação; Linux x86_64, JDK 25.0.5.1, Testcontainers local; 2026-12-06 14:36–14:38 (America/Sao_Paulo). `git diff --stat beebdd0..e56c00b` mostrou seis documentos; `cd backend && ./mvnw verify > /tmp/finpulse-adoc-verify2.log 2>&1` terminou com código 1. Unidade: 362, todas aprovadas. Integração: 66, uma falha, zero erros ou ignorados. Em `CashflowIT.cacheIsInvalidatedOnWrites:99`, a conta recorrente de 100,00 gerou total de 200,00 no cenário do teste. A causa ainda precisa de reprodução com relógio controlado. Relatórios em `backend/target/surefire-reports` e `backend/target/failsafe-reports`. A tentativa inicial em sandbox falhou no lock do Maven; a execução contabilizada teve acesso ao cache e ao Docker. Escopo de revisão documental, sem suíte frontend ou teste manual nesta sessão.

### Evidência histórica da RESET-002

| Campo | Valor |
| :--- | :--- |
| SHA | `beebdd0` (branch `main`), com mudanças não commitadas **só** em arquivos `.md` |
| Comandos | `cd backend && ./mvnw -q verify`; `cd frontend && npm test`, `npm run lint`, `npm run build` |
| Resultado | backend 362 de unidade + 66 de integração, 0 falha, 0 erro, 0 ignorado (EXIT=0); frontend 86 testes em 17 arquivos, lint sem aviso, build OK |
| Data | 2026-12-03, das 12:36 às 12:37 (America/Sao_Paulo) |
| Ambiente | Linux, JDK 25.0.5.1, Node 22.22.1, Docker 29.9.2 (Testcontainers local) |
| Relatórios | `backend/target/surefire-reports`, `backend/target/failsafe-reports` (não versionados); log em scratchpad local |
| Limitações | sem CI; sem teste manual; nenhum teste de reprodução dos defeitos existe ainda (é a S7-01); defeitos confirmados só por leitura de código |

### Impedimentos e decisões reportados na RESET-002
- **A-DOC:** nova revisão independente (Codex) desta documentação.
- **Autorização do fundador** para a S7-01.
- **Decisões:** D-01, D-04, D-07, D-08 e D-09 bloqueiam tarefas do G1; D-02 (escopo de investimento no beta), D-05, D-06 e D-10 bloqueiam a Sprint 8 ou o beta; D-03 está adiada (PRD §0.7).
- **Achado novo da investigação documental:** `Account` grava `Instant.now()` direto e ignora o `Clock` injetável (tratado na S7-01 por teste e na S7-02 por código).
- **Riscos P0 abertos (nenhum corrigido tecnicamente):** R-01, R-02, R-03, R-04, R-07, R-33, R-34, R-35, R-36.
- **Revisão desta sessão:** subagente `reviewer` (mesmo modelo; independente só de contexto, R-30) → **APROVADO COM RESSALVAS**, sem bloqueador. Ele conferiu no código as afirmações de R-03, R-33, R-34, R-35, R-36 e R-37. Os 9 pontos importantes e os 10 menores foram aplicados:
  - contrato de `POST /contributions` (404 com a flag desligada × 409 com INSUFFICIENT);
  - RF-I7b fora do G1;
  - caminho crítico S7-02 → S7-13;
  - S7-08 "fora do G1, no caminho crítico do beta";
  - exceção da E-07 para as escritas de saldo do aporte;
  - rebaixamento da E-02 registrado no §11;
  - termo C do §4.1 corrigido;
  - mecanismo do R-07 corrigido (`cycleStart`, `ABSORBER_LOOKBACK_DAYS = 40`, contas fixas sem ocorrência persistida) e ocorrências persistidas na S7-07;
  - ordem das migrations;
  - relógio de teste e `balance_updated_at` via JDBC na S7-01;
  - menores: E-01, §13.2, S9-05, §8.1, D-02 global, R-08 no G1, tempo verbal, README, ordem do §0.7.
  - **Isso não substitui a A-DOC:** a revisão decisiva é a nova revisão do Codex.
- **`.env` local** com `APP_AI_EXPLAINER_ENABLED=true` (não alterado; o padrão versionado é `false`).

### Notas da RESET-002 (2026-12-03): matriz de resolução dos 14 achados do Codex

**Legenda.** *Documental*: RESOLVIDO DOCUMENTALMENTE = incorporado a requisito, tarefa e critério de aceitação. *Técnico*: **ABERTO** em todos os casos, porque nenhuma linha de código foi alterada (E-10). O texto original do relatório do Codex não estava disponível nesta sessão; a coluna "Evidência original" usa o resumo do achado recebido do fundador.

| ID | Sev. | Problema | Evidência original | Verificação nesta sessão | Documentos | Tarefa | Critério de aceitação (resumo) | Documental | Técnico |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| C01 | CRITICAL | Editar a conta sobrescreve o saldo | `AccountsSettings.tsx`, `AccountService.java` | **Confirmado.** `AccountService.update` sempre chama `updateBalance` (valor + `balanceUpdatedAt=now`); `UpdateAccountRequest.balance` é `@NotNull`; a tela reenvia `value ?? account.balance` carregado quando o formulário abriu; o onboarding também usa o `PUT` | RISKS (R-33), PRD (RF-I9, D-08), TASKS | S7-01 (M-07, ADR), S7-12 | Nome e metadados não mudam saldo nem data de confirmação; versão velha não sobrescreve; duas abas sem perda; teste do comportamento anterior | RESOLVIDO DOCUMENTALMENTE | ABERTO |
| C02 | CRITICAL | OFX sem identidade nem moeda | Importação OFX | **Confirmado.** `OfxStatementParser` não lê `BANKID`/`ACCTID`/`ACCTTYPE`/`CURDEF`; junta os `STMTTRN` de todos os extratos do arquivo; usa o primeiro `LEDGERBAL`; `maybeUpdateBalance` decide só pela data | RISKS (R-34), PRD (RF-I10, D-09), TASKS | S7-01 (M-08), S7-03 | A ≠ B não altera; moeda incompatível não atualiza; vários extratos tratados; vínculo desconhecido resolvido com segurança; transações com identidade | RESOLVIDO DOCUMENTALMENTE | ABERTO |
| C03 | CRITICAL | INSUFFICIENT só escondia o plano; zero representando desconhecido | Contrato do motor de confiança | **Confirmado.** O motor sempre devolve `safeToInvest`, e o `max(0, …)` não distingue zero calculado de desconhecido | RISKS (R-36), PRD §12.2 (estados, critérios I1–I6/L1–L6, contrato por canal), AGENTS (invariante "desconhecido não é zero") | S7-10 | `null` + `INDETERMINATE`; nenhuma moeda na tela; testes de API e frontend (a) a (e) | RESOLVIDO DOCUMENTALMENTE | ABERTO |
| H01 | HIGH | S7-01 sem matriz verificável | Plano da S7-01 | Procedente: a S7-01 anterior não tinha estado inicial, relógio nem resultado esperado/observado | TASKS (S7-01 reescrita, M-01 a M-15, tipos de teste), PRD §13.1 (A-INV), AGENTS (exceção da investigação) | S7-01 | Matriz completa; cada P0 reproduzido; S6-03 preservada; A-INV ≠ G1 | RESOLVIDO DOCUMENTALMENTE | ABERTO (investigação não executada) |
| H02 | HIGH | Modelo temporal tratado como decidido | E-02 da RESET-001 | Procedente | PRD (E-02 revisada, §12.3), TASKS (S7-01) | S7-01, S7-02 | ADR com as distinções e casos do §12.3; partidas dobradas não autorizadas | RESOLVIDO DOCUMENTALMENTE | ABERTO |
| H03 | HIGH | Idempotência e deduplicação | Plano da Sprint 7 | **Confirmado:** não há `Idempotency-Key`; o manual usa `MANUAL:<uuid aleatório>`; `ContributionService.confirm` não tem chave. **Ampliado:** pagamento e estorno de cartão duplicados são otimistas, por isso o R-03 subiu para P0 | RISKS (R-35, R-03→P0), PRD (RF-I4, RF-I11), TASKS (S7-13, S7-04) | S7-13, S7-04 | Reenvio não repete efeito; compras idênticas preservadas; efeitos em saldo, carteira, histórico e faturas | RESOLVIDO DOCUMENTALMENTE | ABERTO |
| H04 | HIGH | Cobertura e obrigações vencidas | S7-05, S7-07 | **Confirmado** e precisado: contas fixas não têm ocorrência persistida e são geradas só a partir de `cycleStart`; faturas antes de `cycleStart − 40 dias` (`ABSORBER_LOOKBACK_DAYS`) são ignoradas; transações e pagamentos com mais de 150 dias (`TRANSACTION_WINDOW_DAYS`) não são carregados | RISKS (R-07 ampliado, R-38), PRD (RF-I5, RF-I6, critérios L2/L4), TASKS | S7-05, S7-07 | Cobertura por conta, fonte e intervalo; lacunas explícitas; obrigações não somem pela janela; parcial, dispensa e mudanças regradas; incerteza → confiança | RESOLVIDO DOCUMENTALMENTE | ABERTO |
| H05 | HIGH | Núcleo acoplado ao módulo de investimento | G1 dependia da S7-08 | Procedente | PRD (§0.2, §0.4, E-07, E-09, §12.4, D-02/D-03), TASKS (módulo separado), RISKS (R-24), README | S7-08 (fora do G1; antes do beta) | Flag no backend com comportamento em API, frontend, explicações e aportes; teste "nenhum ticker" | RESOLVIDO DOCUMENTALMENTE | ABERTO |
| H06 | HIGH | Segurança e privacidade do beta | G2 incompleto | Procedente | PRD (E-08, §12.5, D-10), TASKS (S8-05, S8-07, S8-12, S8-13), RISKS (R-13, R-25) | S8-05, S8-07, S8-12, S8-13, S8-11 | HTTP direto bloqueado; inventário, retenção e exclusão; restauração sem ressuscitar excluídos e validada além de contagem de linhas; incidentes | RESOLVIDO DOCUMENTALMENTE | ABERTO |
| M01 | MEDIUM | Quick Scan implementado sem validação | Sprint 9, E-06 | Procedente | PRD (E-06 revisada), TASKS (Sprint 9 reorganizada) | S9-01 a S9-04 | Protótipo com dados fictícios → sessões → decisão → implementação condicionada | RESOLVIDO DOCUMENTALMENTE | N/A (não é defeito de código) |
| M02 | MEDIUM | Validação comercial sem rigor | Sprint 10 | Procedente | PRD §12.6, TASKS (S10-03 a S10-06) | S10-02 a S10-06 | Denominador, janela e conclusão admissível por medida; fictício ≠ utilidade recorrente; intenção ≠ receita; pausa por incidente | RESOLVIDO DOCUMENTALMENTE | N/A |
| M03 | MEDIUM | Comunicação acima da capacidade | README, PRD | **Confirmado.** O README da RESET-001 prometia "até o próximo salário **e depois dele**"; o PRD §1 tratava hipóteses como fatos; o §4.1 dizia que o usuário pode ajustar as categorias (não pode); o README dizia que o `LogPrivacyIT` "garante" | README, PRD (§0.1 horizonte, §1, §4.1, §0.4) | — | Horizonte = até o próximo salário estimado; hipóteses rotuladas; "implementado" ≠ "conformidade" | RESOLVIDO DOCUMENTALMENTE | N/A |
| M04 | MEDIUM | Arredondamento prematuro da média | `SafeToInvestEngine` | **Confirmado:** `daily = normalize(spent ÷ divisor)` e depois × D, ou seja, R$ 100/30 × 30 = 99,90. Conflita com a decisão de 2026-12-02 (PRD §11), agora em revisão (D-07). Classificado como P1 (erro limitado a ≤ R$ 0,005 × D por categoria), mas dentro do G1 | RISKS (R-37), PRD (RF-I12, D-07, §11), TASKS (S7-05, M-14) | S7-05 | R$ 100,00 → R$ 100,00; `DECIMAL128` até a fronteira; exibição auditável | RESOLVIDO DOCUMENTALMENTE | ABERTO |
| L01 | LOW | Referências internas e evidência sem rastreabilidade | Documentos | Verificado por script: todos os `§`, `R-`, `S-`, `D-`/`E-` citados existem. Corrigido: `§6.2.4` agora tem notação definida; "R-01 a R-08" virou lista explícita; §4.4 cita o `ExplainablePlan` real; §10 ganhou `/plan/simulation` | PRD (notação), AGENTS (formato de evidência), PROGRESS (evidência com SHA) | — | Toda evidência com SHA, comando, resultado, data, ambiente, relatório e limitações; relatos antigos marcados como históricos | RESOLVIDO DOCUMENTALMENTE | N/A |

**Discordâncias:** nenhuma sobre o mérito. Uma divergência de **severidade**: o M04 fica como P1 (não P0), porque o erro tem limite calculável. Ele continua obrigatório no G1. O C01, o C02, o C03 e o H03 viraram P0, como pedido.

**Mudanças documentais desta missão:** PRD 3.1; `RISKS.md` (R-33 a R-39; R-03 e R-07 revistos); `TASKS.md` (Sprints 7 a 11 replanejadas; S7-12, S7-13, S8-12 e S8-13 novas; módulo de investimento separado); `AGENTS.md` (formato de evidência, tipos de aprovação, invariante "desconhecido não é zero", limites); `README.md` (horizonte e hipóteses). Nenhum arquivo de código, teste, migration, configuração ou dependência foi alterado.

### Notas do reset estratégico (2026-12-03, FINPULSE-STRATEGIC-RESET-001). Reprovado (NO-GO) pelo Codex; corrigido pela RESET-002 acima
- **Escopo da sessão:** só documentação e planejamento. Nenhum arquivo em `backend/` ou `frontend/` foi alterado; nenhuma dependência instalada; nenhum schema, segredo ou configuração de produção tocado; sem push nem deploy.
- **Auditoria: estado documentado × efetivo**
  - Contagem de testes confirmada por execução (ver acima). Árvore limpa no início, em `e78860c`.
  - Migrations: V1 e V2. Pacotes conferem com o PRD §9.2 (mais `portfolio/` e `shared/text`, `shared/event`, que o §9.2 não lista).
  - **Divergência:** o PRD §5.1 lista um "guia de compra passo a passo" que não existe no código. Registrado no PRD §0.4 e no backlog (P3).
  - **Divergência:** não existe CI (`.github/` ausente) apesar de o `origin` existir. Vira a S8-01.
  - **Defeitos confirmados por leitura de código (ainda sem teste que os reproduza):**
    - R-02 é mais amplo do que o backlog dizia. `ImportService.maybeUpdateBalance` compara só datas, e `Account.applyDelta` não move `balanceUpdatedAt`; por isso um OFX com `DTASOF` ≥ data da confirmação, mas gerado **antes** de deltas posteriores, os apaga (manual ou aporte), não só o do aporte. Além disso, `Account.updateBalance` grava `Instant.now()`, não o `DTASOF` (caminho b do R-02, apontado pela revisão).
    - R-04 (novo): `CashflowService` usa `findEarliestOccurredOn(userId)` como início do histórico.
    - R-07 (novo): `BillReconciler.pending` e `CardInvoiceCalculator` só consideram vencimentos a partir de `cycleStart`, então contas fixas e faturas vencidas em ciclos anteriores somem.
    - R-01 foi reclassificado como **ambiguidade de modelo** (a regra inclusiva da S6-03 foi escolhida de propósito; a regra oposta erra no sentido contrário).
  - **Atenção:** o `.env` local está com `APP_AI_EXPLAINER_ENABLED=true`. Não foi alterado (restrição desta sessão). O padrão versionado é `false`; desligar em qualquer ambiente de beta (E-03).
- **Decisões** (PRD §0.6 e §11): E-01 integridade antes de funcionalidades; E-02 referência temporal + registro de ajustes em vez de partidas dobradas (a confirmar na ADR-001); E-03 LLM desligado no beta; E-04 beta começa com dados fictícios; E-05 nada externo sem autorização; E-06 o Quick Scan reutiliza o motor puro, sem persistir nada.
- **Revisão independente:** subagente `reviewer` (mesmo modelo; independente só de contexto) → **APROVADO COM RESSALVAS**, sem bloqueador. Todos os 7 pontos importantes e os 5 menores foram aplicados: referência R-12→R-24 no PRD §8.1; lista de P0 no E-01; caminho (b) do R-02; R-07 confirmado também para faturas (`CardInvoiceCalculator`); R-01 como ambiguidade, com o teste de regressão movido para a S7-02; S7-06 com a V4 própria e sem bloquear várias reservas legítimas; dependências da S10-04; circularidade da D-04; "dedup por conta"; convenção de `@Disabled`; nota sobre o `.env`.
- **Documentos:** PRD 3.0 (§0 estratégia, §8.1 regulatório, §12 confiabilidade e Financial Confidence Engine, §13 portões G1 a G4, mapa de fonte de verdade); TASKS (prioridade atual, DoD com evidência e revisão, Sprints 7 a 11 com dependências e critérios de aceitação, backlog com destino de cada item, as 61 linhas originais preservadas e conferidas por script); `RISKS.md` novo (R-01 a R-32, P0 a P3); AGENTS (protocolo de 15 passos, GO/NO-GO, limites); CLAUDE (aponta para o protocolo); README (posicionamento, implementado × planejado). `STRATEGY.md` e `ROADMAP.md` **não** foram criados, para evitar duplicação.

### Notas da Sprint 6
- **S6-03 (lançamento manual atualiza o saldo):**
  - **Regra:** `POST /transactions` em conta **corrente ou reserva** ajusta `accounts.balance` na mesma transação do banco (gasto subtrai, entrada soma). Cartão de crédito (vai para a fatura) e investimento não mudam saldo. Importações não mudaram: OFX sobrescreve com o LEDGERBAL e CSV não altera saldo. Não há endpoint de edição de valor nem exclusão de transação (só `PATCH` de categoria), então não existe estorno a fazer.
  - **`balance_updated_at` = última confirmação do saldo** (valor informado ou OFX). O ajuste é um delta (`Account.applyDelta`) e **não** move essa data. Um lançamento com data anterior ao dia (Brasília) da confirmação já está contido no saldo informado e não ajusta (evita contagem dupla); o mesmo dia ajusta (regra inclusiva, ver backlog). O formulário avisa nos dois casos e também no cartão.
  - **Concorrência:** `createManual` trava a conta com `SELECT ... FOR UPDATE` (`findOwnedForUpdate`). Sem o lock, 12 lançamentos simultâneos perdiam 10 (997,00 em vez de 982,00).
  - **Correções pedidas pela revisão** (a primeira passada reprovou):
    1. O aporte lia as contas sem lock e gravava o valor absoluto, apagando um lançamento manual concorrente. Agora `ContributionService.confirm` faz `findAllOwnedForUpdate` (todas as contas do usuário, ordem por id, sem deadlock) como **primeira** leitura das contas. Se a entidade já estiver no contexto de persistência, o Hibernate devolve a instância em memória sem reler o saldo, mesmo com `FOR UPDATE`. Teste paralelo aporte × manual: 980,00 sem o lock, 908,00 com ele.
    2. O aporte usava `updateBalance` e movia a data de confirmação, o que fazia um gasto manual anterior ao aporte ser ignorado. Agora usa delta. O limite de `NUMERIC(19,2)` fica dentro de `applyDelta` (422, com rollback da transação).
    3. `@Transactional(readOnly = true)` estava no método errado; `lockOwned` agora exige transação (`MANDATORY`).
    - Segunda revisão: **aprovado**. Aplicados os menores: o OFX (`ImportService`) e o `PUT /accounts/{id}` também travam a conta. Sem isso, um OFX podia decidir com um `balanceUpdatedAt` velho, e o UPDATE de linha inteira desfazia ajustes concorrentes. Para o backlog: reserva duplicada em aportes simultâneos e deadlock raro de `DELETE /me` × aporte.
  - **Frontend:** `invalidateFinancialData` inclui `simulation` (lista em `FINANCIAL_QUERY_KEYS`). O Início reflete o lançamento sem F5; mensagem "Saldo da conta atualizado" quando há ajuste.
  - **Testes:** `ManualBalanceIT` (9: entrada/saída mudando conta, Saldo Livre e plano com cache aquecido; reserva sim, cartão e investimento não; data anterior; concorrência; aporte × manual; aporte não confirma; limite; isolamento), `BalanceAdjustmentRuleTest` (fronteira de fuso), `ImportIT` (CSV não muda saldo; OFX do dia continua sobrescrevendo após um manual), `DashboardPage.test` (invalidação explícita das 5 chaves; aviso de data anterior). Cada defesa principal foi conferida removendo-a.
- **S6-02 (loop no onboarding, 100% frontend):**
  - **Causa:** o `OnboardingGate` lê `['profile']` do cache. No fim do onboarding, `invalidateQueries()` só refaz queries **ativas**, e a do perfil não tem observador nessa tela: fica só marcada como velha. Ao navegar para `/`, o guarda recebia na hora o perfil antigo (`onboardingComplete: false`, `isSuccess`) e redirecionava de volta antes de o refetch terminar. No segundo envio o cache já estava certo, por isso "funcionava".
  - **Correção em 3 camadas:**
    1. `OnboardingPage`: antes do `navigate`, grava no cache o perfil devolvido pelo `PUT` e a lista de contas relida (`setQueryData`), e remove `safe-balance`, `plan`, `simulation`, `transactions` e `bills` (calculados sem perfil; o Início busca do zero). Se o servidor responder `onboardingComplete: false`, mostra erro em vez de navegar.
    2. `OnboardingGate`: só redireciona para o onboarding com um "incompleto" confirmado. Se o dado do cache estiver sendo revalidado (`isFetching`), mostra o carregamento e espera.
    3. Trava síncrona (`useRef`) contra envio duplo: o `saving` só desabilita o botão na próxima renderização, e o `submit` do form (Enter) ignora botão desabilitado. A idempotência de falha parcial já existia (relista as contas e atualiza a corrente em vez de criar) e agora tem teste.
  - **Testes (`OnboardingFlow.test.tsx`, com `AppRoutes` real e backend falso com estado):** usuário novo envia uma vez (com submit duplo) → Início, continua lá após revalidações, 1 `PUT /profile` e exatamente 1 corrente + 1 reserva; falha no `POST` da reserva → nova tentativa atualiza a corrente (1 `PUT`) sem duplicar; guarda com cache "incompleto" + revalidação pendente não redireciona. Cada teste foi conferido removendo a defesa correspondente (falha sem ela). O teste ponta a ponta reproduzia o bug antes da correção.
- **S6-01 (100% frontend, nenhum endpoint alterado):**
  - **Tema:** fundo `#060913` com grade de 48 px e dois brilhos fixos (esmeralda e ciano/índigo); cartões de vidro (`GLASS` em `ui/Card.tsx`); navbar de vidro com pílula ativa luminosa; barra de abas inferior no celular (4 itens) e "Sair" no topo. Fontes **empacotadas** via `@fontsource-variable` (Plus Jakarta Sans e JetBrains Mono): nada de Google Fonts, funciona offline e não chama terceiros. `.tabular` = mono + `tabular-nums`. Texto informativo nunca abaixo de `slate-400` (AA). Animações `animate-rise`/`shimmer` desligadas com `prefers-reduced-motion`.
  - **Bug do slider:** o teto era fixo em R$ 2.000 e o valor inicial era cortado nele, enquanto o gráfico mostrava a projeção do aporte real (ex.: 4.464,08). Agora `sliderMax = max(2000, ceil(valor/100)*100)` (`lib/slider.ts`) e, até o usuário mexer, o rótulo e a consulta usam a string exata do plano. Trilho com preenchimento em gradiente (`.fp-range` + `--fill`).
  - **Início:** `max-w-6xl`; Saldo Livre e plano lado a lado, simulador em largura total. Ações rápidas (Lançar / Importar extrato). Barra segmentada por classe no plano (Renda Fixa, Ações/ETFs, FIIs, Liquidez = reserva + sobra), "Entenda o plano" com moldura índigo, bloco "Sobra das cotas inteiras". Recharts escuro com gradientes e legenda própria na mesma ordem das barras. A coluna "Parado" da tabela virou "Renda fixa real" (`fixedIncome.netReal`). Ações em 3 colunas com alerta âmbar discreto. Aviso "Conta vencida" é link para `/contas-fixas`. Plural "1 dia"/"N dias"; chevron `>` fechado e `v` aberto.
  - **Contas fixas:** CRUD em `/api/v1/bills`. O backend não devolve status por conta, então `lib/billStatus.ts` deriva: Vencida/Pendente da lista `bills` do Saldo Livre; Paga = ocorrência no ciclo (dia limitado ao fim do mês, como o `BillReconciler`) que já não está pendente; também "Próximo ciclo", "No cartão" e "Inativa". Toda mutação invalida `bills`, `safe-balance` e `plan`.
  - **Configurações:** perfil (o PUT é total: campos não exibidos, como margem e aporte mínimo, são reenviados como estão; alocação em % inteiro → fração em texto, sem float), contas (GET/POST/PUT) e zona de perigo (`DELETE /me` só com EXCLUIR digitado; após o 204, `logout` limpa sessão e cache e vai para `/entrar`).
  - **Transações:** busca sem acento no texto (no front, sobre até 200 itens, pois o backend não busca por texto), filtro por conta, resumo (quantidade, entradas e saídas visíveis somadas em centavos com `BigInt`, sem float), marcador "Gasto essencial" e toast.
  - **Correção no `Modal`:** o efeito de foco dependia de `onClose`; com o pai recriando a função a cada tecla, o foco pulava para o botão Fechar. Agora usa ref e foca o primeiro campo.
  - **Testes novos:** slider dinâmico (4.464,08 → teto 4.500, sem requisição até mexer), `sliderMax`, `billStatus` (fevereiro, virada de ano), `BillsPage` (status, criar, editar, excluir), `SettingsPage` (EXCLUIR, sessão limpa, erro mantém a sessão; perfil completo), Transações (busca, conta, resumo, toast), link do aviso e barra segmentada.
  - **Conferência visual:** capturas com Chrome headless da stack local (8090) com um usuário temporário, excluído no fim via `DELETE /me`. O estouro horizontal no celular (item da grade sem `min-w-0`) foi pego e corrigido assim.

### Notas da Sprint 5
- **S5-04 (empacotamento):**
  - **`backend/Dockerfile`:** `eclipse-temurin:25-jdk-alpine` → `25-jre-alpine`. As dependências ficam numa camada própria (`dependency:go-offline` com cache BuildKit do `~/.m2`). Build com `-Dmaven.test.skip=true` e `src/test` fora do contexto (os testes exigem Docker). Camadas extraídas com `-Djarmode=tools extract --layers`. Usuário `finpulse` sem root. `JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=70.0 -XX:+ExitOnOutOfMemoryError`. `HEALTHCHECK` via `wget` em `/actuator/health` (exige `"status":"UP"`).
  - **`frontend/Dockerfile`:** `node:22-alpine` (`npm ci` com cache, `COPY` só de `index.html`, `tsconfig.json`, `vite.config.ts` e `src/`) → `nginxinc/nginx-unprivileged:1.29-alpine` (uid 101, porta 8080). `ARG VITE_API_BASE_URL=/api/v1`; o `client.ts` usa `import.meta.env.VITE_API_BASE_URL || '/api/v1'`.
  - **Nginx (`frontend/nginx/`):**
    - SPA com `try_files` e `absolute_redirect off`.
    - `/api/` → backend com `proxy_read_timeout 30s`; a exceção é `= /api/v1/plan/today`, com 120 s (ver backlog).
    - `resolver 127.0.0.11` + `proxy_pass` por variável: recriar só o backend não deixa o proxy em 502 (testado).
    - Headers de segurança em snippet incluído nas locations com `add_header`. O `/api/` não herda nada e usa os headers do Spring Security.
    - Log sem query string, sem user-agent e com o IP truncado (/24 ou /48).
  - **CORS atrás do proxy (bug pego no smoke test):** o browser manda `Origin: http://host:PORTA`. Sem `X-Forwarded-Port`, o RemoteIpValve (`SERVER_FORWARD_HEADERS_STRATEGY=native`) assume 80, a origem calculada difere e o Spring devolve **403 em todo POST**. Agora o Nginx repassa a porta (extraída do `Host` por `map`) e o protocolo (preserva o `X-Forwarded-Proto` de um proxy TLS anterior). Testados: localhost:18080, atrás de "HTTPS" simulado e origem estranha (continua 403).
  - **docker-compose.yml:**
    - Postgres 17 com `terse` e volume `pgdata`, exposto só em `127.0.0.1:POSTGRES_PORT`.
    - Backend sem porta publicada; frontend em `${FRONTEND_BIND:-0.0.0.0}:${FRONTEND_PORT:-8080}`.
    - `depends_on: condition: service_healthy` em cadeia.
    - Limites de memória: 512M / 1G / 128M. Logs `json-file` com 3 × 10 MB.
    - O `container_name` fixo saiu: o contêiner de dev é recriado com nome novo, mas o volume `financas_pgdata` é o mesmo.
    - `JWT_SECRET` sem `:?`, para `up -d postgres` funcionar sem ele (o backend recusa vazio/curto).
    - `BRAPI_BATCH_SIZE` passou a ter padrão 1 também no `application.yml`.
  - **Smoke test:** feito com env dummy via `--env-file` (o `.env` real não é carregado), projeto `finpulse-smoke`, portas 18080/15432 e override apontando BCB/Brapi/LLM para `127.0.0.1:9`. Verificado:
    - os 3 serviços `healthy`; SPA e deep link;
    - cadastro → login → perfil → conta → import CSV → Saldo Livre → `DELETE /me` → token antigo 401;
    - logs dos 3 serviços sem e-mail, token, query string ou valores, e zero chamada externa;
    - `terse` comprovado (o e-mail não aparece no log do servidor numa violação de unicidade);
    - heap de ≈ 718 MiB.
    - No fim, `down -v --rmi local`.
  - **Revisão (reviewer):** aprovado com ressalvas. Aplicado:
    - resolver dinâmico, `FRONTEND_BIND` e TLS obrigatório no README, timeout de 120 s no plano;
    - `absolute_redirect off`, IP truncado e rotação de logs, `BRAPI_BATCH_SIZE` alinhado, `JWT_SECRET` sem `:?`;
    - `COPY` seletivo e notas de dev no README (senha do volume, `DB_PASSWORD` = `POSTGRES_PASSWORD`).
    - Mantido por pedido explícito: `MaxRAMPercentage=70` (risco anotado no backlog).
    - No backlog: prazo total das cotações, CSP e confiança nos `X-Forwarded-*`.
- **S5-03 (exclusão LGPD):** `DELETE /api/v1/me` → 204 (`user/MeController` + `UserDeletionService`). É um `delete from User` só, em transação: todas as FKs para `users` têm `ON DELETE CASCADE` e apagam perfil, contas, transações, lotes, contas fixas, regras, posições, aportes e itens. `asset_catalog` e `market_snapshots` não são tocadas. Publica `UserDeleted`, tratado **após o commit** por:
  - `ActiveUsers`: tira o usuário do cache de existência (Caffeine, 10 min).
  - `CashflowService`: remove o cache e a geração. O `compute` não regrava o cache se a geração sumiu durante a leitura.
  - `ExplanationService`: remove a cota diária. O cache de explicações é anônimo (hash do plano) e expira pelo TTL (PRD §11).
- **Revogação do JWT:** o `jwtDecoder` valida assinatura, emissor e `exp` primeiro e depois exige que o `sub` exista (`ActiveUsers`, no máximo 1 consulta por usuário a cada 10 min). O token de um usuário apagado responde 401 na hora; `sub` inválido também. Com o banco fora do ar a exceção sobe e vira 500 (falha fechada; não vira 401, para o frontend não deslogar todos). Está no backlog.
- **Logs sem PII:**
  - **Vazamento real corrigido:** o Hibernate 7 logava o `DETAIL` do PostgreSQL (`Key (email)=(...)`, `Failing row contains (...)`) nas categorias `org.hibernate.orm.jdbc.error`/`warn` (não é mais `SqlExceptionHelper`). As duas estão `OFF`. SQL, bind, Security e Web estão fixos em INFO; `show-sql: false`.
  - **`GlobalExceptionHandler`:** `DataIntegrityViolationException` → 409 genérico; `AuthenticationException` → 401; `AccessDeniedException` → 403; catch-all `Exception` → 500 com `errorId` na resposta e no log (só tipos e o primeiro frame `com.finpulse`, nunca `getMessage()`). Os erros do Spring MVC continuam nos handlers da classe-mãe; `ErrorStatusIT` trava os status 404/405/400/415. A classe-mãe já trata `HttpMessageNotWritableException`, por isso não há handler próprio para ela (um handler duplicado quebra o contexto por ambiguidade).
  - **`toString()` mascarado:** `RegisterRequest`, `LoginRequest`, `TokenResponse`, `JwtProperties` e `MarketProperties.Brapi`. Entidades não sobrescrevem `toString()` (padrão `Classe@hash`) e nenhum log recebe record com dado financeiro.
  - **docker-compose:** o Postgres sobe com `log_error_verbosity=terse` (obrigatório em qualquer ambiente; está no README).
- **Testes:**
  - `UserDeletionIT`: usuário novo e completo; descobre as tabelas com `user_id` pelo `information_schema` e trava, via `pg_constraint`, que toda FK para `users` é CASCADE (migration futura sem cascata quebra o teste); tabelas globais intactas; os 2 tokens do usuário dão 401 em 12 endpoints; o mesmo e-mail pode se recadastrar como usuário novo; isolamento A×B, inclusive o cache de B (provado alterando o saldo de B direto no banco).
  - `LogPrivacyIT`: captura o logger raiz nos fluxos felizes e de erro com valores sentinela. Validado: com `org.hibernate.orm.jdbc.error` religado, o teste falha acusando o e-mail.
  - Também: `GlobalExceptionHandlerTest`, `SecretsToStringTest` e casos novos em `CashflowServiceTest` e `ExplanationServiceLlmTest`.
- **Revisão (reviewer):** aprovado, sem bloqueador. Aplicado: `error_description` em ASCII (a RFC 6750 descarta o texto com acento), testes dos handlers 401/403 e `ErrorStatusIT`. Os itens menores restantes foram para o backlog.
- **S5-02 (LLM opcional):** `spring-ai-openai` 2.1.0 **sem o starter**. O `OpenAiChatModel` é montado à mão (`SpringAiLlmClient`) só quando `APP_AI_EXPLAINER_ENABLED=true` **e** `AI_API_KEY` não está vazia. Base URL e chave são sempre explícitas, então o SDK não cai em `OPENAI_*` do ambiente. Parâmetros: `temperature=0.2` (validado ≤ 0,2), `max_tokens=450`, timeout de 6 s, `maxRetries=0`, `response_format=json_object`. O system prompt é fixo (`explain/llm_system_prompt.txt`, aproveita o cache de contexto da DeepSeek). O user prompt é um JSON com o `ExplainablePlan` anônimo e o texto-base do template para o mesmo plano (PRD §4.4: o texto é derivado só do plano, sem PII). A resposta esperada é `{"why":[],"items":[],"risks":[]}`, e os títulos dos blocos continuam vindo do template.
- **Fluxo (`ExplanationService`):** template sempre → cache Caffeine (chave = SHA-256 de versão do prompt + modelo + plano; aprovada fica 24h, rejeitada 1h) → disjuntor (2 min após TIMEOUT/NETWORK_ERROR/HTTP_ERROR) → cota diária por usuário (10, descontada só em cache miss) → chamada → parser → guardrail. Toda falha volta **silenciosamente** ao template e loga `explain source=TEMPLATE fallback=<MOTIVO> latencyMs=` (sem conteúdo nem PII). Motivos em `FallbackReason`: CACHED_REJECTION, QUOTA_EXCEEDED, CIRCUIT_OPEN, TIMEOUT, HTTP_ERROR, NETWORK_ERROR, TRUNCATED (`finish_reason=length`), INVALID_JSON, GUARDRAIL_EMPTY, GUARDRAIL_LENGTH, GUARDRAIL_NUMBER, GUARDRAIL_TICKER, GUARDRAIL_PHRASE, UNEXPECTED_ERROR (loga só a classe). `explanation.source` (TEMPLATE | LLM) sai na resposta.
- **Transação:** `PlanService.today` faz as leituras num `TransactionTemplate` só de leitura e chama a explicação **fora** dela, para que uma API lenta não segure conexão do pool.
- **`OutputGuardrail`:**
  - **Números autorizados:** plano ∪ texto-base, comparados por valor (`R$ 85` = `R$ 85,00`; `25,0%` = `25%`; milhar) e por tipo. Com `R$` ou "reais" só vale valor monetário autorizado, com `%` só percentual autorizado, e o número solto vale contra qualquer um.
  - **Normalização:** NFKC e espaços Unicode (U+00A0/U+202F) viram espaço comum.
  - **Rejeições de número:** multiplicadores ("3 mil", "milhões"), frações/datas e ordinais.
  - **Rejeições de rentabilidade:** projeção mesmo com número autorizado ("25% ao ano", "Selic de 15%", "rende 25%").
  - **Rejeições de ticker:** fora do plano (B3, qualquer caixa), códigos com hífen, "Tesouro X" pelo nome e qualquer sigla em MAIÚSCULAS de 3 a 6 letras fora de uma lista de siglas (CDI, IPCA, FII, ETF...).
  - **Frases proibidas:** `explain/forbidden_phrases.txt`, sem acento, respeitando limite de palavra.
  - **Estrutura:** bloco vazio ou longo demais (6 parágrafos, 1.000 caracteres por bloco, 2.400 no total).
  - **Aviso educacional:** não é checado, porque fica fixo em `disclaimer` (desvio consciente do item 4 de `agents/ai-explainer-engineer.md`).
  - **Teste anti-falso-positivo:** o template de todo plano gerado pelo alocador real passa no guardrail.
- **Testes offline:** `ExplanationServiceLlmTest` usa WireMock (OpenAI-compatible falso) com o cliente Spring AI real e cobre sucesso, contrato da requisição (`temperature`, `max_tokens`, `json_object`, system antes do user, sem userId no prompt, Bearer), cache hit para outro usuário, cota excedida, virada do dia, timeout (500 ms, 1 chamada), 5xx/429/401 sem retry, disjuntor, TRUNCATED e cada motivo de rejeição. O perfil `test` e o `@SpringBootTest(properties=...)` dos ITs forçam `enabled=false` e chave vazia, então nem o `.env` importado nem variáveis de ambiente ligam o LLM nos ITs (verificado no log).
- **Atenção:** `./mvnw spring-boot:test-run` **não** usa o perfil `test`. Se o `.env` ligar a flag, ele chama a API real (é o modo de testar manualmente). `logging.level.org.springframework.ai=INFO`, porque em DEBUG o Spring AI loga o prompt. Limitações conhecidas estão no backlog (cota/cache em memória, nomes de empresas e números por extenso, negações rejeitadas). Corrida no cache: duas requisições simultâneas do mesmo plano podem chamar o LLM duas vezes (baixo impacto).
- **S5-01:** pacote `explain/`. `ExplainablePlan` é o snapshot **anônimo** do plano: valores, regras, itens do catálogo curado e **só os códigos** dos avisos (as mensagens citam nomes de contas/cartões). Não leva userId. É a entrada única da explicação e será o payload do LLM e a chave do cache na S5-02. `TemplateExplainer` (Java puro) escolhe os textos de `resources/explain/templates_pt_BR.properties` (UTF-8, placeholders `{nome}`; chave ausente ou placeholder sem valor lança exceção) e devolve `Explanation{blocks:[WHY, ITEMS, RISKS], source:TEMPLATE}`. `TextFormat` formata `R$ 1.234,56` e percentuais (1 casa, HALF_EVEN, só exibição) sobre a string decimal. `ExplanationService` é o ponto de extensão da S5-02 e recebe o userId só para a cota. O aviso educacional **não** está na explicação: fica fixo em `PlanResponse.disclaimer`, então nenhuma reescrita consegue removê-lo.
- **Testes:** snapshots em `src/test/resources/explain/snapshots/` (regravar com `./mvnw test -Dsnapshots.update=true` e revisar o diff). `TemplateExplainerAllocatorTest` monta os planos com o `RiskFirstAllocator` **real**: R1 completa exatamente, R1 com sobra abaixo do mínimo, R1+R2, R3 por redução de quantidade, R3+R4 com setor no teto, classe sem cotação e R5. Há também testes de cobertura (toda regra, aviso e classe tem template), de ausência de frases proibidas nos templates e de "todo ticker aparece como exemplo".
- **Revisão (reviewer) aplicada:** R4 com `accumulatingFor` vazio significa que a classe não tinha cotação (texto próprio). R4 junto com R3 usa um texto neutro, porque o ativo citado pode ter sido pulado pelo teto. O texto do R3 virou "evitou ou reduziu" e fala do teto **da renda variável**. R0 com Saldo Livre zero tem texto próprio. Item de renda variável sem cota lança exceção em vez de exibir um texto falso. O texto do FII não sugere renda garantida. O card não repete a frase do R0 quando há explicação.
- **Frontend:** `PlanExplanation` mostra os 3 blocos como `<details>` (o primeiro aberto) na seção "Entenda o plano" do `InvestmentPlanCard`. `explanation: null` esconde a seção.
- **Para a S5-02 (atenção):** os templates têm números próprios ("5 anos", "30 dias", "1 cota"). O guardrail precisa aceitar os números do plano **e** os números dos textos dos templates enviados, senão toda reescrita cai no fallback. Os percentuais aparecem com até 1 casa (`TextFormat.percent`).

### Notas da Sprint 4
- **S4-06:** `/transacoes` com lista paginada (`keepPreviousData`), filtro por categoria e correção de categoria inline (select por linha; a opção "aplicar a todas do mesmo estabelecimento" envia `learnRule` e o feedback mostra a regra criada e quantas transações mudaram). Modais acessíveis (`Modal`: foco inicial, Esc, folha inferior no celular): **lançamento rápido** (gasto/entrada, valor canônico via `parseMoneyInput`, data de hoje no fuso de Brasília via `todayInBrazil`) e **importação CSV/OFX** (resumo importadas/duplicadas/sem categoria/saldo atualizado; erro do backend com a linha). Toda escrita chama `invalidateFinancialData` (transações, contas, Saldo Livre, plano).\n- **Teste real de ponta a ponta (sem mocks):** `spring-boot:test-run` na porta 8081 (a 8080 tem um contêiner Docker do usuário, que não foi tocado) + Vite com `VITE_BACKEND_URL`. BCB real OK: Selic 13,75%, CDI 13,65%, IPCA 12m 4,63%. **Bug achado e corrigido:** sem token a Brapi recusa o lote inteiro (401 MISSING_TOKEN); agora o lote é refeito ticker a ticker e o motivo vai para o log. Com dados reais a conservação fechou exata (7.870,00). **Sem `BRAPI_TOKEN` só PETR4/MGLU3/VALE3/ITUB4 têm cotação.**
- **S4-05:** slider de R$ 10 a R$ 2.000 (passo 10) → `useDebouncedValue` (350 ms) → `GET /plan/simulation` (endpoint leve) com `placeholderData: keepPreviousData` (o resultado anterior fica na tela, só com opacidade reduzida) e `initialData` = projeção do plano (sem requisição inicial). Gráfico de barras (parado, poupança, renda fixa líquida, ações base) com tooltip em strings formatadas; o `Number()` serve só à geometria. Tabela textual acessível + faixa de ações (pessimista/base/otimista) em reais, com destaque vermelho quando o cenário de queda vale menos que o investido em dinheiro de hoje. **Backend:** cenário pessimista mudou de 0% para **−3% real a.a.** (PRD §11). Recharts é carregado com `React.lazy` (chunk separado; o bundle principal tem 333 kB).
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
| 2026-12-02 | Claude Code (Opus 5.5) | Checagens pré-S4, S4-01 a S4-06, teste real ponta a ponta, correção na Brapi | backend 205 + 46 · frontend 59 |
| 2026-12-02 | Claude Code (Opus 5.5) | S5-01 TemplateExplainer + revisão | backend 256 + 46 · frontend 63 |
| 2026-12-02 | Claude Code (Opus 5.5) | S5-02 LlmExplainer + OutputGuardrail + revisão | backend 352 + 46 (offline) · frontend 63 |
| 2026-12-03 | Claude Code (Opus 5.5) | S5-03 DELETE /me + revogação de JWT + auditoria de logs (LGPD) + revisão | backend 360 + 56 (offline) · frontend 63 |
| 2026-12-03 | Claude Code (Opus 5.5) | S5-04 Docker (multi-stage, compose, Nginx), .env.example e README finais + smoke test + revisão. **MVP concluído** | backend 360 + 56 · frontend 63 · smoke OK |
| 2026-12-03 | Claude Code (Opus 5.5) | S6-01 FinPulse Obsidian (tema, slider, Contas fixas, Configurações, Transações) | frontend 81 + lint + build · backend inalterado |
| 2026-12-03 | Claude Code (Opus 5.5) | S6-02 Loop no onboarding (cache do guarda, revalidação, envio duplo) + teste ponta a ponta | frontend 84 + lint + build · backend inalterado |
| 2026-12-03 | Claude Code (Opus 5.5) | S6-03 Lançamento manual ajusta saldo (lock, delta), aporte com lock + delta, invalidação no frontend + 2 revisões | backend 362 + 66 (offline) · frontend 86 |
| 2026-12-03 | Claude Code (Opus 5.5) | FINPULSE-STRATEGIC-RESET-001: auditoria, PRD 3.0, Sprints 7 a 11, RISKS.md, protocolo de agentes. Só documentação | backend 362 + 66 · frontend 86 + lint + build (executados na sessão) · código inalterado |
| 2026-12-03 | Claude Code (Opus 5.5) | FINPULSE-STRATEGIC-RESET-002: revisão corretiva dos 14 achados do Codex (NO-GO sobre `beebdd0`). Só documentação | executados em `beebdd0` às 12:36: backend 362 + 66 · frontend 86 + lint + build · código inalterado · aguardando nova revisão independente |
| 2026-12-06 | Codex CLI | A-DOC sobre e56c00b | NO-GO documental; conflito G1/S7-08 e falha na suíte de referência registrados no estado atual |
| 2026-12-06 | Codex e subagente Copernicus | Correção documental da A-DOC e revisão independente | Dois achados atendidos e ressalva L2 tratada; suíte backend com uma falha reproduzida |
| 2026-12-06 | Codex e subagente revisor Huygens | Estabilização do teste de cache pré-Sprint 7 | GO; suíte backend 362 + 66 aprovada |
| 2026-12-06 | Codex com subagentes, revisor Mencius | S7-01 parcial | A-INV NO-GO; matriz, evidência isolada, ADR proposta e lacunas no estado atual |
| 2026-12-06 | Claude Code; revisor subagente `reviewer` (mesmo modelo) | S7-01: complemento de efeitos persistidos (R-03, R-34, R-35, M-01, M-04, M-07, M-13) | A-INV GO técnico com ressalvas registradas; suíte 396 + 94 verde; aguarda aprovação do fundador |
| 2026-12-06 | Claude Code; revisor subagente `reviewer` (mesmo modelo) | Teste manual E2E + correção do R-04 (piso da estimativa, mitigação parcial) | APROVADO COM RESSALVAS tratadas; suíte 400 + 94 e frontend 86 verdes; R-04/R-38 seguem abertos |
| 2026-12-06 | Claude Code; revisor subagente `reviewer` (mesmo modelo), 2 rodadas | S7-12 (R-33): D-08, PUT só de metadados + confirmação com versão (V3) | REPROVADO → APROVADO COM RESSALVAS, todas corrigidas; suíte 400 + 100 e frontend 92 verdes; reteste na UI ok; GO, commit autorizado |
| 2026-12-06 | Claude Code; revisor subagente `reviewer` (mesmo modelo) | R-36: mitigação para cartão sem dados recentes (L5 provisório) | APROVADO COM RESSALVAS, corrigidas ou registradas; suíte 406 + 100 e frontend 95 verdes; reteste na UI ok; R-36 segue aberto |
| 2026-12-08 | Claude Code; sem revisão (só exibição de data) | 4º erro do teste manual: "Atualizado em" no fuso de Brasília | GO; suíte 406 + 100 e frontend 97 verdes; sem reteste na UI |
| 2026-12-08 | Claude Code; revisor subagente `reviewer` (mesmo modelo), 2 rodadas | 5º erro do teste manual: pagamento de fatura fora de Entradas e Saídas | APROVADO COM RESSALVAS → APROVADO; frontend 103 verdes; backend inalterado; sem reteste na UI |
| 2026-12-08 | Claude Code; sem revisão (só rótulo de eixo) | 6º erro do teste manual: eixo do simulador sem rótulos repetidos | GO; frontend 110 verdes; backend inalterado; sem reteste na UI |
| 2026-12-08 | Claude Code; sem revisão (só layout) | 7º erro do teste manual: Transações sem valores cortados no celular | GO; frontend 110 verdes; varredura CDP a 320/360/390/1280 px sem cortes |
| 2026-12-08 | Claude Code; decisão do fundador | 8º erro do teste manual: e-mail duplicado revela cadastro | Só documental: R-14 detalhado e CA da S8-04 cobre o cadastro; R-14 segue aberto |
| 2026-12-08 | Claude Code; revisor subagente `reviewer` (mesmo modelo) | 9º erro do teste manual: compose publica o frontend só em 127.0.0.1 por padrão | APROVADO COM RESSALVAS, todas tratadas; verificado por `docker compose config` |
| 2026-12-08 | Claude Code; sem revisão (só texto) | R-40: orientação para quem recebe vale + registro no backlog | GO; frontend 112 verdes; R-40 (P0) aberto com mitigação parcial |
| 2026-12-08 | Codex CLI (outro modelo); registro pelo Claude Code | Revisão independente dos 16 commits não enviados (A-INV, ADR-001, S7-12) | REPROVADO: 2 críticos (onboarding apaga gasto; conta fixa no cartão sai de C), 3 altos, 4 médios; R-33 reaberto; ADR-001 aprovada com ressalvas |
| 2026-12-08 | Claude Code; revisor subagente `reviewer` (mesmo modelo), 2 rodadas | Achado 2 do Codex (R-36): conta fixa no cartão só sai de C com compra na mesma fatura | REPROVADO → APROVADO COM RESSALVAS; afrouxamento aceito pelo fundador; suíte 417 + 100 e frontend 112 verdes |
| 2026-12-08 | Claude Code; revisor subagente `reviewer` (mesmo modelo), 2 rodadas | Achado 1 do Codex (R-33): onboarding confirma o saldo com a versão vista | REPROVADO → APROVADO; frontend 117 verdes; R-33 segue aberto (achados 3 e 5) |
| 2026-12-08 | Claude Code; revisor subagente `reviewer` (mesmo modelo), 2 rodadas | Achado 3 do Codex (R-33): edição de conta envia só os campos alterados | APROVADO COM RESSALVAS → APROVADO; suíte 417 + 102 e frontend 119 verdes; R-33 segue aberto (achado 5) |
| 2026-12-08 | Claude Code; revisor subagente `reviewer` (mesmo modelo), 2 rodadas | Achado 5 do Codex (R-33): entrada decimal só como string JSON | APROVADO COM RESSALVAS → APROVADO; suíte 420 + 103 e frontend 119 verdes; R-33 resolvido tecnicamente |
| 2026-12-09 | Claude Code; revisor subagente `reviewer` (mesmo modelo), 2 rodadas | Achado 4 do Codex (R-02, S7-01): M-01b, M-03b e M-04b pareados com o mesmo gasto | REPROVADO → APROVADO COM RESSALVAS, tratadas; suíte 420 + 108 verde; 2 vermelhos novos deliberados; A-INV aguarda nova revisão |
| 2026-12-09 | Claude Code; revisor subagente `reviewer` (mesmo modelo), 2 rodadas | Achado 6 do Codex (S7-01): vermelhos do M-08, M-10 e M-12 sem aceitar correção errada | APROVADO COM RESSALVAS → APROVADO; suíte 421 + 108 verde |
| 2026-12-09 | Claude Code; revisor subagente `reviewer` (mesmo modelo), 2 rodadas; decisão do fundador (D-07) | Achado 7 do Codex (R-37): projeção dos essenciais arredondada só no total | APROVADO COM RESSALVAS → APROVADO; suíte 424 + 109 e frontend 121 verdes; R-37 Fechado |
| 2026-12-09 | Claude Code; revisor subagente `reviewer` (mesmo modelo) | Achado 8 do Codex: resumo de Transações indeterminado sem a lista de contas | APROVADO (menores aplicados); frontend 126 verdes; backend inalterado |
| 2026-12-10 | Claude Code; revisor subagente `reviewer` (mesmo modelo), 2 rodadas; pedido do fundador | S7-10 parcial (I3): Saldo Livre indeterminado sem os gastos essenciais; painel pede as estimativas | APROVADO COM RESSALVAS → APROVADO; suíte 429 + 112 e frontend 132 verdes; R-36 segue Aberto |
| 2026-12-10 | Claude Code; revisor subagente `reviewer` (mesmo modelo); pedido do fundador | Início: plano só aparece quando corresponde ao Saldo Livre exibido (relatório do novato) | APROVADO (3 menores aplicados, 3 no backlog); frontend 136 verdes; backend inalterado |
| 2026-12-10 | Claude Code; revisor subagente `reviewer` (mesmo modelo); pedido do fundador | Onboarding: "Preencher depois" enquanto faltar estimativa (relatório do novato) | APROVADO COM RESSALVAS (2 aplicadas, 1 no backlog); frontend 138 verdes |
