# PRD — FinPulse AI

**Inteligência de fluxo de caixa pessoal: quanto posso guardar hoje sem comprometer o que vem pela frente?**

| Campo | Valor |
| :--- | :--- |
| Versão do documento | 3.1 (revisão corretiva FINPULSE-STRATEGIC-RESET-002, 2026-12-03, após o NO-GO do Codex sobre a 3.0 do commit `beebdd0`). A v2.0 (2026-12-02) segue válida nos §1 a §11, exceto onde o §0, o §11 e o §12 dizem o contrário |
| Estágio | **MVP avançado, em transição para confiabilidade operacional e validação de produto** (§0.5) |
| Natureza do projeto | Produto em desenvolvimento, ainda **sem validação de mercado**. Uso comercial depende dos portões do §13 e de avaliação jurídica (§8) |
| Documentos irmãos | `TASKS.md` (checklist executável) · `PROGRESS.md` (log de handoff) · `RISKS.md` (registro de riscos) · `AGENTS.md` (regras e protocolo para agentes) · `agents/` (papéis especializados) |

### Fonte de verdade por tipo de informação

| Informação | Fonte única | Os outros documentos apenas apontam para ela |
| :--- | :--- | :--- |
| Missão, posicionamento, escopo, princípios, especificação dos motores, requisitos, portões de fase, decisões | `PRD.md` | README resume; AGENTS cita |
| Tarefas, prioridades, dependências, critérios de aceitação por tarefa | `TASKS.md` | — |
| Onde a última sessão parou, evidências executadas, histórico | `PROGRESS.md` | — |
| Riscos (técnicos, operacionais, comerciais, regulatórios) e sua classificação | `RISKS.md` | TASKS referencia o ID do risco (`R-xx`) |
| Como os agentes trabalham, protocolo e critérios de GO/NO-GO | `AGENTS.md` (+ `agents/*.md` por papel) | CLAUDE.md só importa o AGENTS.md |
| Como rodar, configurar e usar | `README.md` | — |

Não existe `STRATEGY.md` nem `ROADMAP.md`. A estratégia está no §0 e os portões no §13, para que não haja duas versões da mesma decisão.

**Notação.** `§6.2.4` = item 4 da lista do §6.2 (o mesmo vale para `§6.2.1` etc.). `R-xx` = risco no `RISKS.md`; `S{n}-{nn}` = tarefa no `TASKS.md`; `E-xx` = decisão tomada (§0.6); `D-xx` = decisão pendente (§0.7); `RF-xx` = requisito (§12); `G1`–`G4`, `A-DOC` e `A-INV` = portões (§13).

> **Para agentes (Claude Code, Codex CLI ou outro):** este documento descreve **o quê** e **por quê**, e muda pouco. O **estado** do trabalho fica em `TASKS.md` e `PROGRESS.md`. Não edite este PRD para marcar progresso. Só altere o PRD quando uma decisão de produto mudar, e registre a mudança no §11 (Registro de Decisões).

---

## 0. Direção estratégica (reset de 2026-12-03)

### 0.1 Missão

Transformar dados financeiros pessoais em decisões compreensíveis, confiáveis e fundamentadas, para que a pessoa conheça sua **capacidade real de poupar**, organize seus recursos e planeje o futuro.

O problema fundamental é a **incerteza financeira**. A pergunta central do produto é:

> **Quanto dinheiro posso guardar hoje sem comprometer minhas necessidades financeiras futuras?**

Toda funcionalidade precisa contribuir, direta ou indiretamente, para responder a essa pergunta. Uma proposta que não contribui não entra no `TASKS.md`.

**O que o produto responde hoje (horizonte real).** O Saldo Livre Real cobre só o período **até o próximo salário estimado** (dia do salário do perfil, antecipado pelo calendário bancário nacional), sob as premissas do §4.1: compromissos cadastrados ou importados, médias de essenciais e margem. Ele **não** cobre necessidades depois desse horizonte (meses seguintes, despesas anuais, metas) nem compromissos que o sistema desconhece. A pergunta da missão é a direção; a cobertura de horizontes maiores é o Nível 3 (§0.3), ainda não implementado.

### 0.2 Posicionamento

O FinPulse AI **não** é: gerenciador de despesas, calculadora de investimentos, chatbot financeiro, plataforma de recomendação de ações nem cópia de app bancário. A visão de longo prazo é um **sistema operacional de inteligência financeira pessoal**, independente de qualquer instituição.

Consequência prática para o produto atual:

- **Núcleo:** o Saldo Livre Real (§4.1) e a confiabilidade dos dados que o alimentam. É a resposta à pergunta central.
- **Secundário:** o Alocador (§4.2) e o Simulador (§4.3). Eles mostram *o que fazer* com a sobra, mas só têm valor se o número da sobra for confiável. **Existência técnica não é autorização de exposição:** o módulo de orientação de investimento (plano por classe ajustado à pessoa, tickers de exemplo, confirmação de aportes) continua no código, mas fica **desligado no backend** em qualquer exposição externa até haver parecer jurídico (E-09, §12.4, §8.1).
- **Auxiliar:** a explicação por IA (§4.4). Ela só comunica. Durante o beta, fica desligada por padrão (§0.6).

### 0.3 Cinco níveis de evolução

| Nível | Tema | Conteúdo | Estado em 2026-12-03 |
| :--- | :--- | :--- | :--- |
| 1 | Infraestrutura de dados financeiros | Ingestão, conciliação, integridade monetária, rastreabilidade, segurança e privacidade | **Parcial.** Ingestão CSV/OFX, dedup por conta entre importações, `BigDecimal`, isolamento e LGPD existem. Faltam origem e momento de referência do saldo, histórico de ajustes e conciliação entre fontes (Sprint 7) |
| 2 | Inteligência de fluxo de caixa | Saldo Livre Real, compromissos futuros, margem, qualidade dos dados, riscos | **Parcial.** Motor implementado e testado. Falta medir a confiabilidade da entrada (Financial Confidence Engine, Sprint 7) |
| 3 | Planejamento financeiro | Metas, reserva, cenários, planejamento educacional, consequências das decisões | **Inicial.** Reserva (R1) e simulador existem. Metas não existem |
| 4 | Inteligência preditiva | Antecipação de dificuldades, padrões, projeção de fluxo, alertas, cenários probabilísticos | **Visão futura.** Não autorizado |
| 5 | Automação financeira | Open Finance, instituições, automação assistida, execução por parceiro autorizado, escala | **Visão futura.** Não autorizado |

Os níveis 4 e 5 são direção, não autorização de implementação. Um nível só recebe tarefas quando o anterior passar no portão correspondente (§13).

### 0.4 Escopo

**Implementado (MVP, Sprints 1 a 6; presente no código e coberto pela suíte executada em 2026-12-03, sem teste manual nesta data).** "Implementado" quer dizer que existe e tem testes automatizados; **não** quer dizer integridade nem conformidade comprovadas (ver os riscos P0 abertos no `RISKS.md`): Saldo Livre Real; Alocador Risco-Primeiro (R0 a R5); Simulador de microaportes; importação CSV/OFX com dedup e categorização por regras com aprendizado; lançamento manual com ajuste de saldo; contas fixas; cotações e indicadores (BCB, Brapi) com fallback; explicação por templates e LLM opcional com guardrail; JWT com revogação na exclusão; `DELETE /me`; frontend responsivo; Docker Compose.

**Não implementado, apesar de constar no §5.1 da v2.0:** "guia de compra passo a passo". O que existe é o plano por classe com exemplos e o botão "Já investi". Fica registrado como divergência, não como entrega.

**Escopo atual (Sprints 7 a 11):** integridade financeira e confiança nos dados → segurança e prontidão para exposição externa → validação da experiência (primeiro um protótipo, depois, se houver evidência, a implementação) → beta privado com cerca de 20 pessoas → decisão estratégica por evidência. Detalhes em `TASKS.md`; portões no §13.

**Escopo do beta externo (§12.4):** fluxo de caixa, conciliação, Saldo Livre Real com estado de confiança, educação financeira genérica e simulações **não personalizadas**. O módulo de orientação de investimento fica fora.

**Escopo congelado** (possibilidades futuras, **sem compromisso** de implementação): aplicativo móvel nativo; integração Open Finance; execução automática de investimentos; integração direta com corretoras; agentes financeiros autônomos; machine learning preditivo; microsserviços; infraestrutura distribuída complexa (Kubernetes, mensageria, Redis); campanhas de anúncios pagos; expansão internacional. Os itens de longo prazo do §5.2 continuam valendo como lista de ideias, sujeitos a este congelamento. Descongelar exige decisão do fundador registrada no §11, apoiada em evidência do beta (§13, portão G4).

### 0.5 Princípios de engenharia (complementam as invariantes do §6.2)

1. **Determinismo financeiro.** Todo valor financeiro vem de algoritmo determinístico, auditável, reproduzível e testado. Um LLM não calcula valores oficiais, não altera saldos, não define taxas, não escolhe ativos, não modifica resultados dos motores e não executa operações. A IA é só camada de comunicação.
2. **Integridade monetária.** `BigDecimal` no backend, `NUMERIC` no banco e string decimal na API. Escritas atômicas, controle de concorrência (lock ou restrição no banco), idempotência onde houver repetição possível e isolamento entre usuários. Nenhuma operação pode criar, duplicar ou apagar valor financeiro indevidamente.
3. **Falha segura.** Diante de incerteza crítica, é preferível dizer "não há dados suficientes para um cálculo confiável" a exibir um número aparentemente preciso, porém errado. Na dúvida, o erro deve ir para o lado conservador (menos Saldo Livre, nunca mais).
4. **Simplicidade arquitetural.** Monólito modular enquanto atender. Microsserviços, Kubernetes, Redis, mensageria ou dependência nova só entram com necessidade demonstrada por medição, registrada no §11.
5. **Evidência antes de afirmação.** Nada é "concluído" sem implementação verificável, testes relevantes executados, revisão, evidência de funcionamento e critérios de aceitação atendidos. Números de documentação não substituem execução (ver protocolo no `AGENTS.md`).
6. **Hipótese não é fato.** Metas de custo, latência, retenção e conversão deste documento são **hipóteses de validação**. Só viram fato depois de medidas, com o método registrado.

### 0.6 Decisões estratégicas desta revisão

| ID | Decisão | Justificativa |
| :--- | :--- | :--- |
| E-01 | A Sprint 7 (integridade) vem antes de qualquer funcionalidade nova | A leitura do código confirmou defeitos que podem deixar o Saldo Livre **otimista** ou exibi-lo sem base (`RISKS.md` R-02, R-03, R-04, R-07, R-33, R-34, R-35 e R-36) e uma ambiguidade de modelo com o mesmo efeito em alguns cenários (R-01). *(Lista atualizada na RESET-002.)* Um número otimista e errado é o pior resultado possível para a pergunta central |
| E-02 | *(Revisada na RESET-002.)* Referência temporal + registro de ajustes é a **hipótese arquitetural preferencial**, **não** uma decisão aprovada. A ADR-001 (S7-01) compara as alternativas com os critérios do §12.3, e a escolha só vale depois de aprovada. Um livro-razão completo de partidas dobradas **não** está autorizado | A versão anterior tratava a hipótese como decidida antes da análise |
| E-03 | LLM de explicação **desligado** no beta (`APP_AI_EXPLAINER_ENABLED=false`) | É a menor solução para as limitações semânticas do `OutputGuardrail` (R-10): remove o risco em vez de ampliar regex. Religar exige o portão do §13 e a tarefa S7-09 |
| E-04 | Beta começa com dados **fictícios**; dados reais só depois da rodada 1, com G1, G2 e G3 aprovados e autorização explícita do fundador (§13.2; ajustado na RESET-002) | Segurança, privacidade e integridade ainda não foram aprovadas para dados reais de terceiros |
| E-05 | Nada de deploy público, push remoto ou dado real de terceiros sem autorização explícita do fundador | Ações externas e difíceis de reverter |
| E-06 | *(Revisada na RESET-002.)* O Quick Scan é validado primeiro como roteiro ou protótipo com dados fictícios. Só com evidência de que as pessoas entendem o valor ele ganha especificação de implementação. Se for implementado, compartilha com o motor **só a matemática realmente comum** (ex.: calendário bancário, margem), sem forçar quatro respostas agregadas a caber no contrato do `SafeToInvestEngine`. Nada é persistido | A versão anterior obrigava uma adaptação artificial e pulava a validação |
| E-07 | O G1 (integridade) não depende de nenhuma funcionalidade do módulo de investimento: seleção de ativos, tickers, teto por ativo, corretora ou aprovação comercial. **Exceção:** a integridade das escritas de saldo que o código atual de aporte já faz (idempotência do R-35 e os ajustes na corrente e na reserva) faz parte do G1, porque esse código existe e altera saldos | O núcleo (Saldo Livre) precisa ser confiável por si; acoplar os dois atrasaria o núcleo por uma decisão jurídica |
| E-08 | O G2 é obrigatório para **qualquer** exposição externa, inclusive com dados financeiros fictícios | Cadastro já coleta e-mail e senha (dados pessoais), e a infraestrutura exposta é a mesma |
| E-09 | Na exposição externa, a orientação de investimento é desligada **no backend** (flag com o comportamento do §12.4), não só escondida no frontend | Esconder na interface deixa a API devolvendo o plano (R-24) |
| E-10 | Um defeito só é "resolvido tecnicamente" com commit, teste de regressão que falha sem a correção e revisão. Entrar no planejamento é "resolvido documentalmente" | Evita confundir aprovação documental com integridade (R-39) |

### 0.7 Decisões pendentes do fundador

| ID | Pergunta | Proposta do arquiteto | Bloqueia |
| :--- | :--- | :--- | :--- |
| D-01 | Lançamento no mesmo dia da confirmação do saldo: ajusta ou não? | Guardar data **e hora** da confirmação e do lançamento manual (o formulário envia o instante) e, quando ambíguo, perguntar no formulário (`adjustBalance`). Detalhar na ADR da S7-01 | S7-02 |
| D-02 | *(Revisada na RESET-002.)* Escopo do módulo de investimento no beta | Flag **global** por ambiente: desligada no ambiente do beta (E-09); o fundador usa o módulo só num ambiente local separado. Decide também se a simulação genérica fica disponível | S7-08, S10 |
| D-03 | Teto por ativo no primeiro aporte de renda variável (R-09) | Adiada: pertence ao módulo de investimento, que está fora do G1 e do beta. Reavaliar só depois do parecer jurídico | Nada no caminho crítico |
| D-04 | Limiares do Financial Confidence Engine (ex.: idade máxima do saldo) | A S7-10 propõe os valores numéricos dos critérios do §12.2 como heurísticas iniciais, sem percentual de confiança; a tarefa só fecha depois da decisão | Fechamento da S7-10 |
| D-05 | Métricas do beta: qual identificador pseudônimo e qual retenção dos eventos | Contadores agregados + ID pseudônimo (hash com sal do servidor) apenas para retenção D7, apagados no fim do beta | S10-02 |
| D-06 | Hospedagem do beta (provedor, região) dentro de ~R$ 100/mês | VPS única de 2 a 4 GB com Docker Compose e TLS (Caddy). Escolha concreta na S8 | S8-10 |
| D-07 | Precisão e exibição da média de essenciais (R-37), revendo a decisão de 2026-12-02 do §11 | Projeção = `normalize(gasto × D ÷ divisor)` em `DECIMAL128`, com arredondamento só no total; exibir a fórmula com os inteiros e o total (ex.: "R$ 100,00 em 30 dias → R$ 100,00 nos próximos 30 dias") e a média diária como "≈ R$ 3,33/dia", só informativa | **Decidida pelo fundador em 09/12/2026: proposta adotada** (achado 7 do Codex; ver §11). Implementada fora da S7-05 |
| D-08 | Atualização de conta (R-33): separar metadados de confirmação de saldo, ou controle otimista de versão, ou os dois | Avaliar na ADR-001 (S7-01). Não está decidido | S7-12 |
| D-09 | OFX cujo vínculo com a conta é desconhecido ou ambíguo (R-34): o que a interface pede | Proposta inicial: no primeiro uso, a pessoa confirma o vínculo do `ACCTID` com a conta; depois disso, divergência bloqueia | S7-03 |
| D-10 | Responsável por incidentes e critério de comunicação aos participantes | Fundador como responsável; comunicação a quem foi afetado em até 72 h (o prazo é uma proposta a validar juridicamente) | S8-13 |

---

## 1. Problema

> **Hipóteses de produto (RESET-002), não fatos.** Esta seção descreve o problema como **hipótese**. A faixa de valores, os motivos, o perfil "assalariado" e qualquer potencial comercial ou disposição a pagar ainda não foram medidos. Eles serão testados na Sprint 10 (§12.6).

Hipótese: pessoas assalariadas costumam terminar a semana ou o mês com pequenas sobras (hipótese: R$ 50 a R$ 300), mas não investem por três motivos (hipóteses):

1. **Insegurança de fluxo de caixa:** medo de investir hoje e faltar dinheiro para a fatura, as contas ou o mercado antes do próximo salário.
2. **Paralisia por complexidade:** "economês", desconhecimento de risco, liquidez e diversificação.
3. **Armadilhas comportamentais:** comprar o ativo "barato" pelo preço da cota, concentrar tudo em um setor e investir em renda variável antes de ter reserva de emergência.

## 2. Solução

Uma aplicação que calcula todo dia o **Saldo Livre Real** (*Safe-to-Invest*): quanto do saldo pode sair da conta **sem comprometer** faturas, contas fixas e gastos essenciais até o próximo salário. Em seguida, transforma essa sobra em um **plano de microaporte educacional**, que prioriza a reserva de emergência, respeita a diversificação e é explicado em linguagem simples.

**Princípio central:** todo número exibido ao usuário vem de um **motor determinístico, testado e auditável**. Texto gerado por IA apenas *explica* números já calculados e nunca os produz.

---

## 3. Núcleo Intelectual (`[INOVAÇÃO]`)

Os módulos abaixo são o diferencial do projeto. **Não simplifique a lógica deles para CRUD genérico.** Toda mudança neles exige testes de borda (§6, invariante 4).

| # | Módulo | Pacote | Resumo |
| :--- | :--- | :--- | :--- |
| 1 | Motor de Saldo Livre Real | `com.finpulse.engine.cashflow` | Projeta compromissos e gastos essenciais até o próximo salário e calcula a sobra segura. |
| 2 | Alocador Risco-Primeiro | `com.finpulse.engine.allocation` | Reserva antes de renda variável; diversificação no nível da **carteira**; respeita o que cabe no aporte. |
| 3 | Simulador Honesto de Microaportes | `com.finpulse.engine.projection` | Projeção líquida de IR, nominal e real, com **faixa** de cenários para renda variável. |
| 4 | Ponte Determinística → Linguagem | `com.finpulse.explain` | Explicação por templates; LLM opcional com validação pós-geração. |

---

## 4. Especificação dos Motores

### 4.1 Motor de Saldo Livre Real (*Safe-to-Invest*)

$$
\text{SafeToInvest} = \max\Big(0,\; S - \big(F + C + V + B\big)\Big)
$$

| Símbolo | Definição | Regras de cálculo |
| :--- | :--- | :--- |
| $S$ | Saldo disponível nas contas do tipo `CHECKING` | **Não** inclui contas `RESERVE` nem `INVESTMENT`. A reserva de emergência fica modelada separadamente para nunca ser "liberada" por engano. |
| $F$ | Faturas de cartão que **vencem até o próximo salário (inclusive)** | Inclui a fatura fechada e não paga e a fatura aberta **se** o vencimento dela cair antes do salário. Faturas com vencimento depois do salário não entram (pertencem ao próximo ciclo). |
| $C$ | Contas fixas pendentes no ciclo | Contas `recurring_bills` ativas com vencimento em $[\text{início do ciclo}, \text{próximo salário}]$ e ainda não reconciliadas como pagas no ciclo; as vencidas no ciclo atual entram com aviso (§11). Vencidas em ciclos anteriores **não** entram hoje (defeito R-07). Contas com `payment_method = CREDIT_CARD` entram pela **fatura em que caem**: a cobrança do mês conta se essa fatura vence no ciclo e não há, na mesma fatura, compra no cartão que a comprove (§11, 08/12/2026). |
| $V$ | Gastos variáveis essenciais projetados | $V = \sum_{k \in \text{essenciais}} \bar{g}_k \times D$. Categorias essenciais padrão: `GROCERIES`, `MEALS`, `TRANSPORT`, `HEALTH`. *(Previsto, não implementado: o usuário ainda não pode ajustar o conjunto; item P3 do backlog.)* Cobertura e precisão em revisão (R-04, R-37, R-38; §12). |
| $\bar{g}_k$ | Média diária da categoria $k$ | Soma dos gastos da categoria nos últimos 30 dias dividida por 30, **independente do meio de pagamento**. Se houver menos de 14 dias de histórico, usa a estimativa do onboarding; entre 14 e 30 dias, divide pelo número de dias com histórico. **Mitigação até a S7-05 (R-04/R-38):** quando a pessoa informou estimativa para a categoria, a média do histórico (de cobertura ainda não comprovada) nunca fica abaixo da estimativa ÷ 30 (§11). |
| $D$ | Dias restantes | Dias corridos de hoje (exclusivo) até o próximo salário (inclusive). Se o dia do salário cair em fim de semana ou feriado bancário nacional, considera a data **antecipada** para o último dia útil anterior. Trata virada de mês e de ano e meses curtos (dia 31 → último dia do mês). |
| $B$ | Margem de segurança | $B = \max(B_{\min},\; p \times (F + C + V))$. Padrões: $B_{\min}$ = R$ 50,00 e $p$ = 10%. Os dois são configuráveis. A margem é proporcional ao **risco** (compromissos), não ao saldo. |

**Nota de projeto (conservadorismo deliberado):** projetar consumo em $V$ independentemente do meio de pagamento pode superestimar a saída quando parte do consumo futuro vai para um cartão que vence depois do salário. É intencional: errar para o lado seguro é a proposta do produto.

**Saída:** `SafeBalanceBreakdown` com $S$, cada dedução (com os itens que a compõem), $D$, a data efetiva do salário e o valor final. Também carrega um campo `warnings` (ex.: "histórico curto, usando estimativa", "compromissos excedem o saldo em R$ X").

### 4.2 Alocador Risco-Primeiro

Entrada: `SafeToInvest`, perfil (gasto essencial mensal, meta de reserva), saldo da reserva, carteira atual e catálogo de ativos com cotações.

| Regra | Condição | Ação |
| :--- | :--- | :--- |
| **R0 Valor mínimo** | `SafeToInvest < valorMinimoAporte` (padrão R$ 10) | Nenhum plano. Mensagem educativa ("guardar para o próximo"). |
| **R1 Trava de reserva** | `reserva < metaReserva`, onde `metaReserva = gastoEssencialMensal × mesesReserva` (padrão 3 meses, configurável de 3 a 12) | 100% em **renda fixa de liquidez diária** (classe `RESERVE_LIQUID`). O aporte não ultrapassa o que falta para a meta. Se houver excedente, ele segue para R2. |
| **R2 Diversificação de carteira** | Reserva completa | Distribui o valor por **classe** conforme a alocação-alvo do perfil (padrão: 60% renda fixa, 25% ações/ETF amplo, 15% FII). Dentro de renda variável, escolhe os setores **mais abaixo do alvo** na carteira consolidada. |
| **R3 Teto setorial** | Sempre, na carteira consolidada | Regra de **convergência**: (a) nunca compra setor que já esteja no teto (padrão 25% da renda variável); (b) prioriza o setor de menor participação; (c) quando houver ao menos ⌈1/teto⌉ setores após a compra (teto matematicamente atingível), reduz a quantidade para o setor não passar do teto. Carteira jovem (< 4 setores) não consegue cumprir 25%, então converge comprando sempre o setor menos representado. |
| **R4 Cabe no bolso** | Ativo de renda variável com cota (mercado fracionário) | A quantidade é **inteira**: `floor(valorAlocado / precoUnitario)`. Se não comprar nem 1 unidade, o valor volta para renda fixa de liquidez com a etiqueta `ACCUMULATING_FOR=<ticker>`. |
| **R5 Simplicidade** | Sempre | No máximo 3 ativos distintos por aporte. O resto vai para renda fixa de liquidez. |

Invariantes do alocador (cobertas por teste de propriedade com 3.000 cenários aleatórios):
- `soma(itens) + sobra == SafeToInvest`, exatamente em centavos. **Regra de resíduo:** o rateio por classe é truncado para centavos (`ROUND_DOWN`); renda variável custa exatamente `quantidade × preço`; todo resíduo (centavos do truncamento e troco das cotas) vai para a sobra em liquidez diária.
- Se `reserva + aporte ≤ meta`, nada além da reserva é comprado.
- Teto setorial conforme R3 (a), (b) e (c).
- Quantidades inteiras ≥ 1; nenhum ticker fora do `asset_catalog`; no máximo N ativos por aporte.
- R2 rebalanceia **só com aportes**: cada classe recebe proporcionalmente ao seu déficit em relação ao alvo da carteira após o aporte.
- A escolha dentro da classe é por setor menos representado → prioridade curada → ticker. **Nunca pelo preço.**

### 4.3 Simulador Honesto de Microaportes

- Horizontes de 12, 36 e 60 meses, com aporte recorrente mensal informado pelo usuário (slider).
- **Renda fixa:** CDI anual da série SGS do BCB × percentual do CDI do produto. Mostra o valor **líquido de IR** pela tabela regressiva (22,5% / 20% / 17,5% / 15%), aplicada **por aporte**, já que cada aporte tem sua própria idade.
- **Renda variável:** **três cenários** (pessimista / base / otimista) com taxas reais configuráveis. Nunca uma linha única. Exibe aviso de que não há garantia de retorno.
- **Comparativos:** dinheiro parado na conta corrente (0%) e poupança (regra vigente: 70% da Selic quando Selic ≤ 8,5%, senão 0,5% a.m. + TR, com TR = 0 como simplificação documentada).
- **Nominal vs. real:** deflaciona pela expectativa de IPCA configurável (padrão 4% a.a.).
- Toda a matemática é feita em `BigDecimal`. A taxa mensal equivalente é calculada como $(1+i_a)^{1/12}-1$ via `BigDecimal` com `MathContext.DECIMAL128` (ver invariante 1).

### 4.4 Ponte Determinística → Linguagem

1. **MVP: templates determinísticos.** Cada regra disparada pelo alocador (R0 a R5) tem um texto-modelo em português simples, preenchido com variáveis do plano. São 3 blocos: *Por que este plano?*, *O que cada item faz na prática?*, *Riscos e liquidez*.
2. **Opcional (atrás de *feature flag*): reescrita por LLM.** O LLM recebe **apenas** o plano serializado e anonimizado (no código, `ExplainablePlan`), junto com os textos dos templates, e devolve uma versão mais fluida. O validador pós-LLM (`OutputGuardrail`) rejeita a resposta e usa o template quando:
   - aparece ticker fora do plano;
   - aparece número (valor, %, prazo) que não exista no plano;
   - aparecem frases proibidas (promessa de retorno, "garantido", "sem risco", recomendação de venda etc.).
3. A IA nunca escolhe ativos, nunca calcula nada e nunca recebe dados pessoais identificáveis (§7).

---

## 5. Escopo

### 5.1 MVP (v1.0): Sprints 1 a 5

| Dimensão | Entrega |
| :--- | :--- |
| Ingestão | Importação de `CSV` (layout configurável) e `OFX` + lançamento manual |
| Categorização | Regras por palavra-chave + **aprendizado com correções do usuário** (regra por estabelecimento). Sem LLM no MVP. |
| Saldo Livre Real | Motor completo do §4.1 |
| Mercado | Selic, CDI e IPCA (BCB SGS) + cotações (Brapi) com cache em memória (Caffeine) e *fallback* |
| Alocação | Motor completo do §4.2 com catálogo curado de ativos líquidos |
| Projeção | Motor completo do §4.3 |
| Explicação | Templates (§4.4.1). LLM opcional na Sprint 5. |
| Execução | "Guia de compra" passo a passo + confirmação manual do aporte. **Entregue só a confirmação manual ("Já investi")**; o guia não foi implementado (ver §0.4) |
| Frontend | React mobile-first: onboarding, cartão de saldo livre, plano, simulador, importação |

### 5.2 Visão de longo prazo (v2+, sem compromisso de sprint)

Ficam fora do MVP. Cada item é um projeto à parte e só entra no `TASKS.md` depois de uma revisão deste PRD. **Sujeitos ao congelamento do §0.4** desde 2026-12-03.

- Livro-razão de partidas dobradas imutável com idempotência.
- Open Finance via agregador (Pluggy/Belvo), com custo e contrato.
- Previsão de séries temporais e alertas proativos de estouro.
- Preço médio por lote, eventos corporativos e controle de isenção mensal.
- Análise *look-through* de ETFs e FIIs.
- Copiloto RAG sobre documentos da CVM com citação de fonte.
- Notificações (push/WhatsApp).
- Integração com corretora (exige parceiro regulado, ver §8).

---

## 6. Stack e Invariantes

### 6.1 Stack

| Camada | Tecnologia |
| :--- | :--- |
| Backend | Java 25 (LTS), Spring Boot 4.2, Spring Web MVC, Spring Security (JWT via OAuth2 Resource Server, HS256), Spring Data JPA, Flyway, Bean Validation |
| Banco | PostgreSQL 17 |
| Cache | Caffeine (em memória). Redis só se houver mais de uma instância (v2). |
| Integrações | API SGS do BCB (Selic 432, CDI 12, IPCA 433), Brapi (cotações B3). LLM opcional via Spring AI (provedor configurável). |
| Frontend | React 19, TypeScript (strict), Vite, Tailwind CSS, Recharts, Lucide, TanStack Query |
| Qualidade | JUnit 5, AssertJ, Mockito, Testcontainers (PostgreSQL), Vitest + Testing Library |
| Infra | Docker Compose |

Decisões de stack: **sem Lombok** (usar `record` e código explícito, compatível com qualquer JDK novo). **Sem Redis no MVP** (uma instância só, Caffeine basta).

### 6.2 Invariantes (violação = tarefa não concluída)

1. **Precisão monetária.** É proibido usar `float`, `double`, `Float`, `Double` ou `number` de ponto flutuante para cálculo de dinheiro, percentuais ou quantidades.
   - Java: `BigDecimal`. Valores monetários **persistidos e exibidos** usam escala 2 com `RoundingMode.HALF_EVEN`. Cálculos **intermediários** (taxas, médias, potências) usam `MathContext.DECIMAL128` e só arredondam na fronteira (persistência/DTO). Utilitário único: `com.finpulse.shared.money.Money`.
   - PostgreSQL: `NUMERIC(19,2)` para dinheiro, `NUMERIC(12,8)` para taxas e percentuais, `NUMERIC(19,8)` para quantidades.
   - API JSON: valores monetários trafegam como **string decimal** (`"1234.56"`). Na entrada, todo decimal (dinheiro, percentuais e quantidades) só é aceito como string JSON: número JSON, string vazia ou texto inválido → 400 (§11, 08/12/2026). O frontend nunca faz aritmética monetária em ponto flutuante: exibe o que o backend calculou. O slider do simulador envia o valor ao backend.
2. **IA nunca produz números nem escolhe ativos** (§4.4). Toda saída de LLM passa pelo `OutputGuardrail`.
3. **Migrations versionadas.** Schema só muda via Flyway em `backend/src/main/resources/db/migration/V{N}__{descricao}.sql`. Uma migration aplicada nunca é editada: corrige-se com uma nova. `spring.jpa.hibernate.ddl-auto=validate` sempre.
4. **Testes nos motores.** Nenhuma tarefa de `engine/*` é concluída sem testes cobrindo no mínimo: saldo zero, compromissos maiores que o saldo, virada de mês e de ano, salário em fim de semana ou feriado, histórico curto ou vazio e valores com centavos que forçam arredondamento.
5. **Isolamento por usuário.** Toda consulta a dados financeiros filtra pelo `userId` do token. Existe teste de integração provando que o usuário A não lê dados do usuário B.
6. **Build verde.** Nenhuma sessão termina com `./mvnw verify` ou `npm test` falhando.
7. **Segredos.** Nada de credencial no repositório. Configuração via variáveis de ambiente, com `.env.example` documentado.

---

## 7. Segurança e Privacidade (LGPD)

- Senhas com BCrypt (custo ≥ 10). JWT com expiração curta (padrão 60 min) e segredo de no mínimo 256 bits vindo do ambiente.
- Descrições de transação são dados pessoais. **Nunca** são enviadas a serviços externos no MVP. Na v2, se um LLM categorizar, envia apenas a descrição normalizada e sem identificadores (CPF, nomes de pessoas em PIX, números de conta), por meio de um `PiiScrubber` testado.
- Logs nunca registram valores, descrições ou tokens. Registram IDs e contagens.
- Arquivos importados são processados em memória e descartados. Só as transações normalizadas são persistidas.
- Endpoint de exclusão de conta que apaga todos os dados do usuário (LGPD, art. 18).

## 8. Posicionamento Regulatório (CVM)

Indicar **valores mobiliários específicos** a uma pessoa, com base na situação financeira dela, é atividade regulada (Resolução CVM 19, consultoria, e Resolução CVM 20, análise). Por isso:

- **Modo padrão: educacional.** O plano é apresentado por **classe de ativo** ("renda fixa com liquidez diária", "ETF amplo de ações brasileiras", "FII de tijolo"). Os tickers do catálogo aparecem como **exemplos ilustrativos** da classe, com aviso visível: *"Conteúdo educacional. Não é recomendação de investimento. Avalie com um profissional certificado."*
- O produto **não executa ordens**, **não custodia recursos** e **não promete rentabilidade**.
- Transformar isso em produto comercial exige parceria com consultoria ou corretora registrada. Esse é o pré-requisito do item "integração com corretora" da v2.

### 8.1 Atualização de 2026-12-03: o aviso não basta

Um aviso educacional **não** afasta, por si só, um possível enquadramento regulatório. O que conta é o que o produto faz. Distinção usada para avaliar cada funcionalidade:

| Atividade | Exemplo no FinPulse | Leitura preliminar (não é parecer jurídico) |
| :--- | :--- | :--- |
| Educação financeira | Explicar reserva, liquidez, IR regressivo | Baixo risco |
| Planejamento financeiro | Saldo Livre, contas, metas | Baixo risco regulatório CVM; risco LGPD (dados pessoais) |
| Simulação de investimentos | Simulador por classe com cenários | Baixo a moderado (sem promessa de retorno) |
| Orientação individualizada | Plano por classe baseado na situação da pessoa | **Incerto.** Exige avaliação |
| Recomendação de valores mobiliários | Ticker específico sugerido para a pessoa, mesmo como "exemplo" | **Risco alto** (Res. CVM 19/20) |
| Execução de operações | Ordem em corretora | Fora de escopo (congelado) |

Regras até haver parecer jurídico especializado:
- Não declarar conformidade jurídica ou regulatória em nenhum material.
- Exploração comercial de funcionalidade da linha "incerto" ou "risco alto" exige parecer antes (risco R-24 no `RISKS.md`).
- Medida de redução de risco: desligar **no backend** todo o módulo de orientação de investimento (plano personalizado, tickers, aportes) em qualquer exposição externa (E-09, §12.4). Esconder tickers na interface não basta.

## 9. Arquitetura

### 9.1 Fluxo principal

```text
[React SPA]
   │  POST /api/v1/imports (CSV/OFX)      POST /api/v1/transactions (manual)
   ▼
[ingestion] ─► parser ─► normalização ─► dedup ─► [categorization: regras + aprendizado]
   │
   ▼
[PostgreSQL]
   │
   │  GET /api/v1/plan/today
   ▼
 1. engine.cashflow    → SafeBalanceBreakdown
 2. market (Caffeine)  → Selic/CDI/IPCA + cotações
 3. engine.allocation  → RecommendationPlan
 4. engine.projection  → ProjectionResult
 5. explain            → Explanation (templates; LLM opcional + guardrail)
```

Os motores (`engine.*`) são **Java puro**: sem Spring, sem JPA, sem I/O. Recebem *snapshots* imutáveis (records) e devolvem records. Serviços de aplicação montam os snapshots a partir dos repositórios. Isso torna os motores triviais de testar e impossíveis de acoplar ao banco.

### 9.2 Estrutura do monorepo

```text
finpulse-ai/
├── PRD.md  TASKS.md  PROGRESS.md  AGENTS.md  CLAUDE.md  README.md
├── agents/                       # Papéis especializados (também em .claude/agents)
├── docker-compose.yml  .env.example
├── backend/
│   ├── pom.xml  mvnw
│   └── src/main/java/com/finpulse/
│       ├── shared/               # money/, time/ (calendário bancário), error/
│       ├── config/               # Security, JWT, Cache, HTTP clients
│       ├── user/                 # Usuário, perfil financeiro, auth
│       ├── account/              # Contas (CHECKING, RESERVE, CREDIT_CARD, INVESTMENT)
│       ├── transaction/          # Transações, lançamento manual
│       ├── ingestion/            # Parsers CSV/OFX, deduplicação
│       ├── categorization/       # Regras e aprendizado
│       ├── bill/                 # Contas fixas recorrentes
│       ├── market/               # Clientes BCB/Brapi + cache
│       ├── engine/
│       │   ├── cashflow/         # [INOVAÇÃO 1]
│       │   ├── allocation/       # [INOVAÇÃO 2]
│       │   └── projection/       # [INOVAÇÃO 3]
│       ├── explain/              # [INOVAÇÃO 4]
│       └── plan/                 # Orquestra o plano diário (application service + controller)
└── frontend/
    └── src/{api,components,pages,hooks,lib}
```

Organização **por funcionalidade** (*package-by-feature*): cada pacote contém a entidade, o repositório, o serviço, o controller e os DTOs daquela funcionalidade.

## 10. Contratos de API (resumo)

Prefixo `/api/v1`. Erros no formato RFC 9457 (`application/problem+json`).

| Método | Rota | Descrição |
| :--- | :--- | :--- |
| POST | `/auth/register` · `/auth/login` | Cadastro e login → `{ accessToken, expiresIn }` |
| GET/PUT | `/profile` | Perfil financeiro (dia do salário, salário líquido, estimativas de gasto, meta de reserva, parâmetros de margem) |
| GET/POST/PUT | `/accounts` | Contas do usuário (cartão inclui dia de fechamento e de vencimento) |
| POST | `/imports` | `multipart/form-data` (`file`, `accountId`, `format`) → resumo `{ imported, duplicates, uncategorized }` |
| GET/POST | `/transactions` | Listagem paginada com filtros; lançamento manual |
| PATCH | `/transactions/{id}/category` | Corrige a categoria e, opcionalmente, cria uma regra para o estabelecimento |
| GET/POST/PUT/DELETE | `/bills` | Contas fixas recorrentes |
| GET | `/cashflow/safe-balance` | `SafeBalanceBreakdown` |
| GET | `/plan/today` | Saldo livre + plano + projeção + explicação |
| GET | `/plan/simulation` | Só a simulação, para o slider (sem cotações) |
| POST | `/contributions` | Registra que o usuário executou o plano |
| DELETE | `/me` | Exclusão total dos dados (LGPD) |

## 11. Registro de Decisões

| Data | Decisão | Motivo |
| :--- | :--- | :--- |
| 2026-12-02 | Checklist sai do PRD e vai para `TASKS.md` | O PRD fica estável. O estado muda em arquivo próprio. |
| 2026-12-02 | Java 25 + Spring Boot 4.2 (em vez de Java 21 + Boot 3.4) | Versões LTS/atuais na data. O JDK local é o 25. |
| 2026-12-02 | Teto setorial aplicado à carteira, não ao aporte | A versão anterior (3 ativos × 25%) só conseguia alocar 75%. |
| 2026-12-02 | Fatura só conta se vencer antes do salário | Evita travar dinheiro de compromissos do próximo ciclo. |
| 2026-12-02 | Gastos essenciais vão além de alimentação | Transporte e saúde também são inadiáveis. |
| 2026-12-02 | Margem proporcional aos compromissos, com piso | A margem proporcional ao saldo crescia sem relação com o risco. |
| 2026-12-02 | Reserva modelada como conta `RESERVE` separada | Impede que o motor "libere" a reserva. |
| 2026-12-02 | Templates no MVP; LLM opcional com guardrail de números e tickers | Custo zero, determinismo e risco regulatório menor. |
| 2026-12-02 | Redis removido do MVP (Caffeine) | Uma instância só, menos infraestrutura. |
| 2026-12-02 | Sem Lombok | Records cobrem o caso, e o processamento de anotações deixa de quebrar a cada JDK novo. |
| 2026-12-02 | Modo educacional por classe de ativo | Resoluções CVM 19/20 (ver §8). |
| 2026-12-02 | Dedup por FITID (OFX) ou hash + ordinal (CSV) | Hash de data + valor + descrição descartava compras idênticas legítimas no mesmo dia. |
| 2026-12-02 | Contas fixas e faturas **vencidas e não pagas** no ciclo atual também entram em C e F (com aviso) | Interpretação conservadora: uma dívida vencida continua sendo compromisso. |
| 2026-12-02 | Compra feita no dia do fechamento entra na fatura seguinte | Comportamento da maioria dos emissores ("melhor dia de compra"). |
| 2026-12-02 | Pagamento de fatura: usa os lançamentos do cartão; só usa a conta corrente se o cartão não tiver nenhum e houver um único cartão | Evita contar o mesmo pagamento duas vezes. |
| 2026-12-02 | ~~Média diária arredondada para centavos antes de multiplicar por D~~ (substituída em 2026-12-09 pela D-07) | Qualquer pessoa consegue refazer a conta exibida (auditabilidade). |
| 2026-12-02 | Calendário só com feriados bancários nacionais (inclui 20/11 desde 2024) | Feriados estaduais e municipais ficam para a v2 (exigem a UF do usuário). |
| 2026-12-02 | Cenário pessimista de renda variável = −3% real a.a. (era 0%) | 0% real só empata com a inflação; o simulador precisa mostrar que renda variável pode perder poder de compra. |
| 2026-12-02 | Teto setorial como regra de convergência (R3 a/b/c) | "≤ 25% após o aporte" é impossível com < 4 setores: a primeira compra de RV é sempre 100% de um setor. |
| 2026-12-02 | Resíduo de centavos e troco das cotas vão para a sobra em liquidez | A conservação fecha por construção, sem arredondamento posterior. |
| 2026-12-02 | Gasto essencial mensal da meta de reserva = Σ médias diárias essenciais × 30 + contas fixas ativas | A reserva precisa cobrir também aluguel, luz etc., não só o consumo variável. |
| 2026-12-02 | Reconciliação de conta fixa: valor ±5%, palavra-chave como palavra inteira, janela de 20 dias antes do vencimento | Equilibra falsos positivos e negativos sem exigir vínculo manual. |
| 2026-12-03 | `DELETE /me` revoga os JWTs na hora: o token só vale se o usuário (`sub`) ainda existir (consulta com cache em memória, limpo após a exclusão) | JWT é stateless; sem a checagem, o token do usuário apagado valeria até o `exp`. |
| 2026-12-03 | Após a exclusão, o cache de explicações por LLM (chave = hash do plano anônimo, sem `userId`) expira pelo TTL (até 24h) em vez de ser apagado | Não há como ligar a entrada ao usuário; o conteúdo é pseudonimizado e não identifica ninguém. |
| 2026-12-03 | Reset estratégico (§0): pergunta central "quanto posso guardar hoje", estágio "MVP avançado → confiabilidade e validação", Sprints 7 a 11, escopo congelado | Defeitos de integridade confirmados e nenhuma validação com usuários. Mais funcionalidade não reduz nenhum dos dois riscos |
| 2026-12-03 | Modelo do saldo evolui por referência temporal + registro de ajustes (E-02), não por partidas dobradas | Menor mudança suficiente; reavaliar se não bastar |
| 2026-12-03 | LLM desligado no beta (E-03) | Guardrail baseado em regex tem limites semânticos conhecidos |
| 2026-12-03 | Financial Confidence Engine com estados HIGH / LIMITED / INSUFFICIENT e motivos objetivos, sem percentual de confiança | Um percentual exigiria validação estatística que não existe |
| 2026-12-03 | `STRATEGY.md` e `ROADMAP.md` não foram criados; criado só `RISKS.md` | Estratégia e portões cabem no PRD; riscos são uma categoria nova que precisa de um dono |
| 2026-12-03 | Revisão corretiva RESET-002 após o NO-GO do Codex sobre a 3.0 (3 CRITICAL, 6 HIGH, 4 MEDIUM, 1 LOW): novos P0 (R-33 a R-36), contrato de confiança com valor indeterminado, G1 sem dependência do módulo de investimento, G2 obrigatório para qualquer exposição externa, Quick Scan validado antes de implementado, novos portões A-DOC e A-INV | Os achados foram verificados no código; ver a matriz no `PROGRESS.md` |
| 2026-12-03 | **E-02 rebaixada:** a linha acima ("modelo do saldo evolui por referência temporal + registro de ajustes") deixa de ser decisão e passa a ser **hipótese arquitetural preferencial**. A decisão depende da ADR-001 aprovada (S7-01, A-INV) | Achado H02: o modelo tinha sido dado como decidido antes da análise das alternativas |
| 2026-12-03 | A decisão de 2026-12-02 "média diária arredondada para centavos antes de × D" entra em revisão (D-07) | Arredondar antes de multiplicar subestima a projeção (R$ 100 em 30 dias → 99,90). A auditabilidade pode ser mantida mostrando a fórmula e o total exatos |
| 2026-12-06 | **Estimativa declarada como piso de $\bar{g}_k$ até a S7-05** (mitigação do R-04/R-38, pedida pelo fundador após o teste manual): com histórico, $\bar{g}_k = \max(\text{média do histórico}, \text{estimativa} \div 30)$ quando há estimativa | No teste manual, um extrato com uma compra antiga abriu 27 dias de "histórico" e derrubou os essenciais de R$ 1.749,90 para R$ 407,10 (Saldo Livre de R$ 0,00 para R$ 981,33). Custo aceito: gasto real menor não reduz a projeção enquanto a cobertura não for comprovada. A S7-05 decide se mantém ou remove o piso |
| 2026-12-06 | **D-08: edição de conta em comandos separados + versão otimista** (S7-12, R-33): `PUT /accounts/{id}` só altera nome e ciclo do cartão e recusa `balance` com 400; o saldo só muda por `PUT /accounts/{id}/balance` com `expectedVersion`, que responde 409 se a conta mudou depois da leitura | No teste manual, salvar só o nome numa aba aberta antes de um lançamento restaurava o saldo antigo e apagava o gasto. Recusar em vez de ignorar o `balance` evita "salvo" sem gravar o saldo declarado (falha segura). A confirmação do mesmo valor virou ação explícita ("Confirmar saldo atual") |
| 2026-12-06 | **Cartão sem dados recentes, mitigação provisória do R-36 (L5) até a S7-10, sujeita à D-04:** cartão sem compras em [hoje − 29, hoje] gera aviso e, havendo contas fixas no cartão, elas entram em C (pendentes, nunca vencidas nem quitadas pela corrente); sem cartão cadastrado, idem | No teste manual, um cartão sem lançamentos aparecia como "Faturas: −R$ 0,00" e o streaming no cartão sumia do cálculo. Um cartão sem dados basta, porque a conta fixa não diz em qual cartão é cobrada: pode contar em dobro (lado seguro). Limiar de 30 dias escolhido antes da D-04 |
| 2026-12-08 | **Conta fixa no cartão só sai de C com uma compra no cartão que a comprove** (revisão do Codex, achado 2, R-36). A cobrança do mês, no dia de vencimento da conta, entra em C se cai numa fatura que vence em [início do ciclo, próximo salário] pelo ciclo de algum cartão cadastrado (com vários, vale o vencimento mais cedo), pendente com o vencimento da fatura. Sai de C se houver compra num cartão cadastrado com a mesma palavra-chave, valor ±5%, data em [cobrança − 20 dias, hoje] e **na mesma fatura** que a cobrança, pelo ciclo daquele cartão (a cobrança do mês seguinte não comprova a deste ciclo). Sem cartão cadastrado, segue o vencimento da própria conta. Substitui a condição "algum cartão sem dados recentes" da linha de 06/12/2026; o aviso `CARD_WITHOUT_RECENT_DATA` continua | Uma compra qualquer no cartão desligava a proteção: com R$ 1.000 e assinatura de R$ 100, uma compra de R$ 1 levava o livre de R$ 900 para R$ 999. Custos aceitos: conta em dobro se a descrição na fatura não contiver a palavra-chave (lado seguro); uma cobrança cuja fatura cai fora do ciclo deixa de contar, como já acontecia em $F$ |
| 2026-12-08 | **Entrada decimal só como string JSON** (achado 5 da revisão do Codex, R-33): número JSON, string vazia, "null" e texto inválido em campos `BigDecimal` → 400, com o limite de tamanho do Jackson (1000 caracteres). Vale para dinheiro, percentuais e quantidades. Os clientes de mercado usam um mapper próprio | Um cliente JavaScript que serializa dinheiro como número já perdeu precisão (9007199254740993.00 → 9007199254740992), e a API gravava o valor errado. Antes, a entrada aceitava string ou número |
| 2026-12-09 | **D-07 adotada: projeção dos essenciais = `normalize(base × D ÷ dias da base)`, arredondada só no total** (decisão do fundador; achado 7 do Codex, R-37). A base é o gasto líquido da janela do histórico ou a estimativa mensal (30 dias). O piso da estimativa compara as taxas exatas. A meta da reserva usa Σ base × 30 ÷ dias da base. A média diária vira só informativa ("≈ R$ 3,33/dia") e a interface mostra "R$ 100,00 em 30 dias → 23 dias". Substitui a decisão de 2026-12-02 ("média arredondada antes de × D") | Arredondar antes de multiplicar subestimava a projeção (R$ 100 em 30 dias → 99,90) e deixava o piso da estimativa R$ 0,10 abaixo do declarado. A projeção exata às vezes fica abaixo da antiga (ex.: 10,00 em 21 dias → 10,95 em 23, antes 11,04), porque o arredondamento da média às vezes subia: o resultado agora é o exato, não o de um arredondamento |

## 12. Requisitos de confiabilidade financeira

### 12.1 Requisitos (RF-I = integridade)

| ID | Requisito | Verificação mínima | Risco |
| :--- | :--- | :--- | :--- |
| RF-I1 | O saldo de cada conta corrente/reserva tem **origem** (informado, OFX, ajuste manual, aporte, legado desconhecido) e **instante de referência**. Saldo existente antes da migração recebe origem `LEGACY_UNKNOWN`, nunca uma origem ou confiança inventada | Teste: toda escrita de saldo grava origem e instante; migração marca o legado | R-08 |
| RF-I2 | Todo ajuste de saldo fica num **registro de ajustes** imutável (conta, delta ou valor absoluto, origem, instante, referência ao evento) | Teste de propriedade: saldo confirmado + Σ ajustes posteriores = saldo persistido | R-08 |
| RF-I3 | Um extrato **não** sobrescreve o saldo só porque a data dele é recente. A substituição exige identidade compatível (RF-I10) e instante de referência posterior ao último evento conhecido; uma data posterior **não prova** que todos os eventos anteriores estão refletidos nele | Matriz M-01 a M-04 (TASKS S7-01) | R-02 |
| RF-I4 | O mesmo evento financeiro não conta duas vezes no saldo, no histórico, na carteira nem nas faturas, entre manual, CSV e OFX. Compras legítimas idênticas (mesma data e valor) **não** são eliminadas | Matriz M-10 e M-11 | R-01, R-03 |
| RF-I5 | A média de essenciais usa **cobertura comprovada** por conta, fonte e intervalo. Lacunas não viram "zero gasto"; cobertura insuficiente vai para o motor de confiança | Matriz M-12 | R-04, R-38 |
| RF-I6 | Obrigações vencidas e não pagas não desaparecem na virada do ciclo nem pelo limite da janela de consulta. Quitação parcial, dispensa, cancelamento, mudança de valor e de vencimento têm regra explícita. A incerteza vira motivo de confiança | Matriz M-13 | R-07 |
| RF-I7 | Escritas concorrentes não perdem valor, inclusive em duas abas abertas (parte do G1). Duplicação de reserva e deadlock na exclusão (R-05, R-06) ficam no **RF-I7b**, fora do G1 (S7-06) | Testes paralelos | R-33 (RF-I7); R-05, R-06 (RF-I7b) |
| RF-I8 | Divergência entre saldo persistido e registro de ajustes é detectável e vira motivo no motor de confiança | Teste com divergência injetada | R-08 |
| RF-I9 | **Atualização de conta.** Alterar metadados (nome, ciclo do cartão) não altera o saldo nem a data de confirmação. Confirmar saldo é uma operação explícita. Uma atualização feita sobre uma versão velha não sobrescreve eventos posteriores | Matriz M-07; teste com duas "abas" | R-33 |
| RF-I10 | **Identidade da importação.** OFX com identidade (`BANKID`/`ACCTID`/`ACCTTYPE`), moeda (`CURDEF`) e proveniência registradas. Conta diferente, tipo incompatível, moeda diferente de BRL, arquivo com vários extratos ou vínculo desconhecido **não** atualizam saldo nem gravam transações sem uma resolução explícita e segura. As transações respeitam a mesma identidade | Matriz M-08 | R-34 |
| RF-I11 | **Idempotência de operação** (repetir a mesma requisição não repete o efeito) em lançamento manual, confirmação de aporte e importação, com chave do cliente e janela definida. É diferente da **deduplicação semântica** (dois registros de fontes diferentes que são o mesmo evento), tratada no RF-I4 | Matriz M-09; reenvio após timeout simulado | R-35 |
| RF-I12 | **Precisão intermediária.** Cálculos intermediários em `DECIMAL128`; arredondamento `HALF_EVEN` só na fronteira (total exibido ou persistido). Exibição auditável: a fórmula e o total exatos | Matriz M-14 (R$ 100 em 30 dias × 30 = R$ 100,00) | R-37 |

### 12.2 Financial Confidence Engine e contrato de exibição (planejado, S7-10)

Motor determinístico em Java puro (`engine/confidence`, nome a confirmar). Avalia **a qualidade da entrada** e decide se o resultado pode ser apresentado como acionável. Não usa percentual de confiança. Cada critério produz um **motivo** (código estável + texto).

**Três resultados distintos (nunca usar zero para "desconhecido"):**

| Situação | `status` | `safeToInvest` | `confidence` |
| :--- | :--- | :--- | :--- |
| Calculado e igual a zero (compromissos ≥ saldo) | `COMPUTED` | `"0.00"` | `HIGH` ou `LIMITED` |
| Calculado e positivo | `COMPUTED` | `"123.45"` | `HIGH` ou `LIMITED` |
| Indeterminado | `INDETERMINATE` | `null` | `INSUFFICIENT` |

**Critérios.** Os nomes e a lógica valem desde já; os valores numéricos (`T_ok`, `T_max`, limites de cobertura) são heurísticas a fixar na D-04.

- **INSUFFICIENT** se qualquer um:
  - I1: nenhuma conta corrente;
  - I2: saldo da corrente nunca confirmado, ou confirmado há mais de `T_max`;
  - I3: uma categoria essencial sem cobertura comprovada **e** sem estimativa informada (estimativa ausente ≠ estimativa zero informada);
  - I4: divergência não resolvida entre saldo e ajustes (RF-I8);
  - I5: importação com vínculo de conta pendente (RF-I10);
  - I6: cartão ativo sem dia de fechamento ou de vencimento.
- **LIMITED** se nenhum critério de INSUFFICIENT valer e qualquer um destes valer:
  - L1: saldo confirmado entre `T_ok` e `T_max`, ou de origem `LEGACY_UNKNOWN`;
  - L2: essenciais calculados com estimativa informada pela pessoa ou com cobertura parcial;
  - L3: casamento ambíguo entre fontes pendente (RF-I4);
  - L4: obrigação com incerteza (vencida além da janela, quitação parcial desconhecida; RF-I6);
  - L5: cartão sem cobertura no ciclo atual;
  - L6: parcela de transações sem categoria acima do limite.
- **HIGH**: nenhum critério de INSUFFICIENT ou LIMITED.

**Contrato por canal:**

| Canal | HIGH | LIMITED | INSUFFICIENT |
| :--- | :--- | :--- | :--- |
| `GET /cashflow/safe-balance` | Valor + detalhamento | Valor + detalhamento + `reasons` | `status=INDETERMINATE`, `safeToInvest=null`, componentes conhecidos com valor, desconhecidos `null` com motivo, `reasons` |
| `GET /plan/today` | Plano (se o módulo estiver ligado, §12.4) | Sem plano acionável: o plano vem marcado `actionable=false` (ou omitido no beta) | **Sem** plano, alocação nem projeção derivada do Saldo Livre; só `confidence` e `reasons` |
| `GET /plan/simulation` | Valor do slider informado pelo cliente | Idem | Idem, e o cliente **não** usa o Saldo Livre como valor inicial |
| Dashboard | Valor em destaque | Valor rotulado "estimativa com limitações" + motivos; sem chamada para investir | **Nenhum** valor monetário de Saldo Livre (nem "R$ 0,00"); texto "Não dá para calcular com segurança" + o que falta |
| Simulador ligado ao plano | Começa no valor do plano | Começa num valor genérico | Começa num valor genérico, sem relação com o Saldo Livre |
| Explicação por template | Normal | Só blocos coerentes com os motivos | Só o texto do que falta, sem número derivado |
| Explicação por LLM | Pode ser chamada (se ligada) | Não é chamada | Não é chamada |
| "Já investi" (`POST /contributions`) | Com a flag `investment-guidance` **desligada**: 404 em qualquer estado (§12.4). Ligada: disponível | Ligada: botão oculto; a API aceita o registro de um aporte que a pessoa **já fez** (é um fato, não uma recomendação), sem sugerir valor | Ligada: botão oculto; a API recusa com 409 (`confidence=INSUFFICIENT`) enquanto persistir qualquer critério I1–I6 |
| Logs e métricas | Só estado e códigos de motivo, nunca valores | Idem | Idem |

A S7-10/G1 verifica os estados de confiança em cada canal com o módulo disponível. A S7-08 verifica os efeitos da flag desligada em todos os canais antes da exposição externa (§12.4), inclusive o 404 de aportes em qualquer estado.

**Testes obrigatórios (S7-10):** API e frontend com (a) essenciais desconhecidos e saldo positivo → `INDETERMINATE`/`null` e nenhuma moeda na tela; (b) divergência de conciliação com saldo positivo → `INSUFFICIENT`; (c) zero calculado → `"0.00"` e `COMPUTED`, distinguível do indeterminado; (d) cada critério isolado e combinações; (e) fronteiras de `T_ok`/`T_max`; (f) com alimentação sem cobertura nem estimativa, identificar a categoria na API e no painel, permitir informar e salvar sua estimativa a partir do painel e recalcular. Se outra categoria continuar desconhecida, exibir o motivo correspondente e manter o valor indeterminado; resolvida a última lacuna, sem outro impedimento, exibir o valor recalculado com confiança LIMITED (L2).

### 12.3 Requisitos para a ADR do modelo temporal (S7-01)

A ADR-001 distingue e modela explicitamente: instante de **ocorrência** do evento; instante de **registro** no sistema; instante de **referência** do saldo; instante de **importação**; **origem** da informação; **evidência de inclusão** de um evento num saldo confirmado; **ordem** das confirmações; **estado de conciliação**. Também precisa tratar: extratos fora de ordem, extratos com o mesmo instante, datas sem hora (OFX `DTASOF`/`DTPOSTED` só com data; `occurredOn` manual), eventos pendentes ainda não lançados pelo banco, confirmações sem ajuste, saldos legados de origem desconhecida e migração sem atribuir confiança artificial. Alternativas mínimas a comparar: (1) referência temporal + registro de ajustes (hipótese preferencial, E-02); (2) saldo derivado de eventos; (3) controle otimista de versão + operações separadas (para o R-33); (4) partidas dobradas, que **não** está autorizada e entra só como referência de custo. Premissa proibida: "uma data de extrato mais recente prova que tudo antes está refletido".

### 12.4 Escopo do beta externo e módulo de investimento

**Exposto no beta externo:** fluxo de caixa, importação e conciliação, Saldo Livre Real com estado de confiança, contas fixas, educação financeira genérica e simulação **não personalizada** (valor escolhido pela pessoa, sem relação com o plano).

**Não exposto (existe no código, não autorizado para exposição externa):** plano de aporte personalizado (R0 a R5), tickers de exemplo, confirmação de aportes e carteira. Expor exige parecer jurídico especializado (§8.1) e decisão do fundador.

**Flag `investment-guidance` (S7-08), aplicada no backend:**

| Camada | Desligada |
| :--- | :--- |
| Backend | `PlanService` não executa o alocador nem consulta cotações; o `CompoundSimulator` só roda com valor informado |
| API | `GET /plan/today` não devolve itens nem tickers (`investmentGuidance: "DISABLED"`); `POST /contributions` → 404; nenhum endpoint devolve ticker |
| Frontend | Sem `InvestmentPlanCard` nem "Já investi"; o simulador mostra classes genéricas |
| Explicações | Templates do alocador não são gerados; LLM não é chamado |
| Teste | Integração provando que nenhuma resposta contém ticker do catálogo com a flag desligada |

### 12.5 Requisitos de segurança e privacidade para exposição externa (G2)

Acesso HTTP direto bloqueado (porta do app só em `127.0.0.1` atrás do proxy TLS, conferida de fora, porque o Docker publica portas por fora do ufw); HTTPS com HSTS; inventário dos dados pessoais coletados e da finalidade de cada um; minimização (nada além do necessário para o beta); política de retenção com prazos; exclusão (`DELETE /me`) estendida a backups, logs e métricas; backups cifrados, com acesso restrito; **restauração que não reintroduz dados excluídos** (lista de exclusões aplicada depois de restaurar, com teste); restauração validada por mais que contagem de linhas (somas de controle por conta, usuário excluído ausente, teste de fumaça da aplicação); plano de resposta a incidentes com responsável (D-10) e critério de comunicação; monitoramento e métricas sem dado pessoal.

### 12.6 Validação: métricas, denominadores e conclusões admissíveis (Sprints 9 a 11)

| Dimensão | Medida | Denominador e janela | Rodada com dados fictícios permite concluir | Rodada com dados reais permite concluir |
| :--- | :--- | :--- | :--- | :--- |
| Usabilidade | Tarefas concluídas sem ajuda | Sessões observadas na rodada | Sim | Sim |
| Compreensão | A pessoa explica com as próprias palavras o que o número significa e o horizonte dele | Entrevistados na rodada | Sim | Sim |
| Utilidade recorrente | Uso espontâneo com dado próprio em ≥ 2 semanas distintas | Participantes com dados reais, 14 dias | **Não** | Sim (indício) |
| Retenção D7 | Retorno espontâneo entre os dias 7 e 13 | Participantes que concluíram o onboarding | **Não** (a pessoa só testa) | Sim |
| Intenção de pagamento | Resposta declarada | Entrevistados | Só intenção declarada | Só intenção declarada |
| Pagamento efetivo | Pagamento real numa oferta real | Pessoas expostas à oferta | Não | Só se houver oferta autorizada; fora do escopo atual |

Regras: dados fictícios **não** provam utilidade financeira recorrente. Intenção declarada **não** é receita. Com cerca de 20 participantes, os números são indícios qualitativos, sem significância estatística. **Qualquer incidente financeiro crítico** (número errado com efeito otimista, perda ou duplicação de valor, vazamento) pausa o beta e só volta com investigação concluída e nova aprovação do fundador.

## 13. Portões

O prazo de ~30 dias é uma meta experimental. **Nenhum portão é aprovado para cumprir data.** Cada aprovação é registrada no `PROGRESS.md`, com evidências no formato do `AGENTS.md`, e aprovada pelo fundador.

### 13.1 Tipos de aprovação (não são intercambiáveis)

| Portão | O que valida | O que **não** comprova |
| :--- | :--- | :--- |
| **A-DOC** Aprovação documental | Consistência, completude, requisitos verificáveis e planejamento dos documentos (ex.: RESET-001/002) | Integridade operacional; não corrige defeito nenhum |
| **A-INV** Aprovação da investigação S7-01 | Matriz de cenários executada, defeitos reproduzidos, alternativas e ADR-001, evidências | Que os defeitos estão corrigidos (eles podem continuar abertos) |
| **G1** Integridade financeira | Correção comprovada de todos os caminhos P0 que produzem resultado incorreto ou acionável sem dados suficientes: R-01, R-02, R-03, R-04, R-07, R-33, R-34, R-35, R-36, mais R-08, R-37 e R-38. Testes de regressão da matriz verdes; RF-I1 a RF-I12 atendidos (exceto RF-I7b); motor de confiança com o contrato do §12.2 para o módulo disponível; revisão independente. **Não depende** do módulo de investimento (E-07): S7-06, S7-08 e S7-09 ficam fora | Segurança operacional e utilidade |
| **G2** Segurança e prontidão operacional | Requisitos da Sprint 8 e do §12.5; obrigatório para **qualquer** exposição externa (E-08) | Utilidade |
| **G3** Validação de experiência | Evidência de compreensão e uso, separando **protótipo** de **funcionalidade implementada** | Utilidade recorrente e retenção |
| **G4** Avaliação estratégica | Evidência suficiente para a decisão (GO / ITERATE / PIVOT / NO-GO) **na rodada realizada**, dentro das conclusões admissíveis do §12.6 | Nada além do que o experimento permite concluir |

### 13.2 Ordem e dependências

- Caminho da integridade: `A-DOC (RESET-002)` → autorização do fundador → `S7-01` → `A-INV` → correções da Sprint 7 → `G1` → `G2`.
- Em paralelo, depois do A-DOC: protótipo do Quick Scan (S9-01, S9-02), só com dados fictícios e sessões presenciais/locais, sem exposição pública e sem depender do G1 ou do G2.
- Implementação do Quick Scan (S9-04) e modo demonstração (S9-05): exigem G1; exposição externa deles exige G2.
- `G3` → beta (exige G1, G2, G3 e a S7-08 com a flag desligada) → `G4`.

### 13.3 Histórico e correspondência com a RESET-001

| RESET-001 (PRD 3.0) | RESET-002 (PRD 3.1) | Mudança |
| :--- | :--- | :--- |
| — | A-DOC, A-INV | Novos: separam aprovação documental e investigação de integridade |
| G1 Integridade | G1 Integridade financeira | Inclui R-03, R-33 a R-38; sai a dependência de S7-08 e S7-06; exige o contrato de confiança |
| G2 Prontidão para beta | G2 Segurança e prontidão operacional | Obrigatório para qualquer exposição externa; acrescenta privacidade, incidentes, restauração sem reintroduzir dados excluídos |
| G3 Primeiro valor | G3 Validação de experiência | Valida protótipo antes de implementar; distingue protótipo de funcionalidade |
| G4 Evidência de utilidade | G4 Avaliação estratégica | Conclusões limitadas ao que a rodada permite (§12.6) |

A versão anterior do §12 e do §13 está no commit `beebdd0`.
