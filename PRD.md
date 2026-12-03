# PRD — FinPulse AI

**Inteligência de fluxo de caixa pessoal: quanto posso guardar hoje sem comprometer o que vem pela frente?**

| Campo | Valor |
| :--- | :--- |
| Versão do documento | 3.0 (reset estratégico FINPULSE-STRATEGIC-RESET-001, 2026-12-03). A v2.0 (2026-12-02) segue válida nos §1 a §11, exceto onde o §0 e o §11 dizem o contrário |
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

> **Para agentes (Claude Code, Codex CLI ou outro):** este documento descreve **o quê** e **por quê**, e muda pouco. O **estado** do trabalho fica em `TASKS.md` e `PROGRESS.md`. Não edite este PRD para marcar progresso. Só altere o PRD quando uma decisão de produto mudar, e registre a mudança no §11 (Registro de Decisões).

---

## 0. Direção estratégica (reset de 2026-12-03)

### 0.1 Missão

Transformar dados financeiros pessoais em decisões compreensíveis, confiáveis e fundamentadas, para que a pessoa conheça sua **capacidade real de poupar**, organize seus recursos e planeje o futuro.

O problema fundamental é a **incerteza financeira**. A pergunta central do produto é:

> **Quanto dinheiro posso guardar hoje sem comprometer minhas necessidades financeiras futuras?**

Toda funcionalidade precisa contribuir, direta ou indiretamente, para responder a essa pergunta. Uma proposta que não contribui não entra no `TASKS.md`.

### 0.2 Posicionamento

O FinPulse AI **não** é: gerenciador de despesas, calculadora de investimentos, chatbot financeiro, plataforma de recomendação de ações nem cópia de app bancário. A visão de longo prazo é um **sistema operacional de inteligência financeira pessoal**, independente de qualquer instituição.

Consequência prática para o produto atual:

- **Núcleo:** o Saldo Livre Real (§4.1) e a confiabilidade dos dados que o alimentam. É a resposta à pergunta central.
- **Secundário:** o Alocador (§4.2) e o Simulador (§4.3). Eles mostram *o que fazer* com a sobra, mas só têm valor se o número da sobra for confiável. Durante a validação, a exibição de tickers individuais pode ser desligada (decisão pendente D-02 do §0.7 e §8).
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

**Implementado (MVP, Sprints 1 a 6; presente no código e coberto pela suíte executada em 2026-12-03, sem teste manual nesta data):** Saldo Livre Real; Alocador Risco-Primeiro (R0 a R5); Simulador de microaportes; importação CSV/OFX com dedup e categorização por regras com aprendizado; lançamento manual com ajuste de saldo; contas fixas; cotações e indicadores (BCB, Brapi) com fallback; explicação por templates e LLM opcional com guardrail; JWT com revogação na exclusão; `DELETE /me`; frontend responsivo; Docker Compose.

**Não implementado, apesar de constar no §5.1 da v2.0:** "guia de compra passo a passo". O que existe é o plano por classe com exemplos e o botão "Já investi". Fica registrado como divergência, não como entrega.

**Escopo atual (Sprints 7 a 11):** integridade financeira e confiança nos dados → prontidão para beta privado → primeira experiência sem fricção (Quick Scan e demonstração) → beta privado com cerca de 20 pessoas → decisão estratégica por evidência. Detalhes em `TASKS.md`; portões no §13.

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
| E-01 | A Sprint 7 (integridade) vem antes de qualquer funcionalidade nova | A leitura do código confirmou defeitos que deixam o Saldo Livre **otimista** (`RISKS.md` R-02, R-04 e R-07) e uma ambiguidade de modelo com o mesmo efeito em alguns cenários (R-01). Um número otimista e errado é o pior resultado possível para a pergunta central |
| E-02 | Evoluir o modelo do saldo com **referência temporal + registro de ajustes**, não com livro-razão de partidas dobradas | É a menor mudança que resolve dupla contagem, sobrescrita por OFX antigo e rastreabilidade. Partidas dobradas continuam no §5.2 (v2+), a reavaliar só se o registro de ajustes não bastar. Decisão final na S7-01 (ADR) |
| E-03 | LLM de explicação **desligado** no beta (`APP_AI_EXPLAINER_ENABLED=false`) | É a menor solução para as limitações semânticas do `OutputGuardrail` (R-10): remove o risco em vez de ampliar regex. Religar exige o portão do §13 e a tarefa S7-09 |
| E-04 | Beta começa com dados **fictícios**; dados reais só após o portão G2 (§13) | Segurança, privacidade e integridade ainda não foram aprovadas para dados reais de terceiros |
| E-05 | Nada de deploy público, push remoto ou dado real de terceiros sem autorização explícita do fundador | Ações externas e difíceis de reverter |
| E-06 | O Quick Scan reutiliza o `SafeToInvestEngine` puro com um snapshot montado das respostas, sem persistir nada | Mesma matemática auditada; zero dado pessoal armazenado; distinção explícita entre estimativa e cálculo completo |

### 0.7 Decisões pendentes do fundador

| ID | Pergunta | Proposta do arquiteto | Bloqueia |
| :--- | :--- | :--- | :--- |
| D-01 | Lançamento no mesmo dia da confirmação do saldo: ajusta ou não? | Guardar data **e hora** da confirmação e do lançamento manual (o formulário envia o instante) e, quando ambíguo, perguntar no formulário (`adjustBalance`). Detalhar na ADR da S7-01 | S7-02 |
| D-02 | Exibir tickers individuais (exemplos ilustrativos) durante a validação? | Desligar por padrão no beta (*feature flag*), mostrando só a classe de ativo, até haver parecer jurídico (§8) | S7-08, S10 |
| D-03 | Teto por ativo no primeiro aporte de renda variável (R-09) | Teto de 50% do bloco de renda variável por ativo no aporte, com o resto para a liquidez acumulando. Irrelevante se D-02 desligar os tickers e o alocador passar a falar só de classe | S7-08 |
| D-04 | Limiares do Financial Confidence Engine (ex.: idade máxima do saldo) | A S7-10 propõe os limiares como heurísticas iniciais, sem percentual de confiança; a tarefa só fecha depois da decisão | Fechamento da S7-10 |
| D-05 | Métricas do beta: qual identificador pseudônimo e qual retenção dos eventos | Contadores agregados + ID pseudônimo (hash com sal do servidor) apenas para retenção D7, apagados no fim do beta | S10-02 |
| D-06 | Hospedagem do beta (provedor, região) dentro de ~R$ 100/mês | VPS única de 2 a 4 GB com Docker Compose e TLS (Caddy). Escolha concreta na S8 | S8-10 |

---

## 1. Problema

Pessoas assalariadas costumam terminar a semana ou o mês com pequenas sobras (R$ 50 a R$ 300), mas não investem por três motivos:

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
| $C$ | Contas fixas pendentes no ciclo | Contas `recurring_bills` ativas com vencimento em $[\text{hoje}, \text{próximo salário}]$ e ainda não reconciliadas como pagas no ciclo. Contas com `payment_method = CREDIT_CARD` **não entram** aqui (já estão em $F$ ou na fatura futura). |
| $V$ | Gastos variáveis essenciais projetados | $V = \sum_{k \in \text{essenciais}} \bar{g}_k \times D$. Categorias essenciais padrão: `GROCERIES`, `MEALS`, `TRANSPORT`, `HEALTH`. O usuário pode ajustar o conjunto. |
| $\bar{g}_k$ | Média diária da categoria $k$ | Soma dos gastos da categoria nos últimos 30 dias dividida por 30, **independente do meio de pagamento**. Se houver menos de 14 dias de histórico, usa a estimativa do onboarding; entre 14 e 30 dias, divide pelo número de dias com histórico. |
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
2. **Opcional (atrás de *feature flag*): reescrita por LLM.** O LLM recebe **apenas** o `RecommendationPlan` serializado e anonimizado, junto com os textos dos templates, e devolve uma versão mais fluida. O validador pós-LLM (`OutputGuardrail`) rejeita a resposta e usa o template quando:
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
   - API JSON: valores monetários trafegam como **string decimal** (`"1234.56"`). O frontend nunca faz aritmética monetária em ponto flutuante: exibe o que o backend calculou. O slider do simulador envia o valor ao backend.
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
- Medida inicial de redução de risco: tornar desligável a exibição de tickers individuais e usá-la desligada no beta (D-02).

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
| 2026-12-02 | Média diária arredondada para centavos antes de multiplicar por D | Qualquer pessoa consegue refazer a conta exibida (auditabilidade). |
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

## 12. Requisitos de confiabilidade financeira

### 12.1 Requisitos (RF-I = integridade)

| ID | Requisito | Verificação mínima |
| :--- | :--- | :--- |
| RF-I1 | O saldo de cada conta corrente/reserva tem **origem** (informado, OFX, ajuste manual, aporte) e **instante de referência** com data e hora | Teste: toda escrita de saldo grava origem e instante |
| RF-I2 | Todo ajuste de saldo fica num **registro de ajustes** imutável (conta, delta ou valor absoluto, origem, instante, referência ao evento) | Teste de propriedade: saldo inicial confirmado + Σ deltas posteriores = saldo persistido |
| RF-I3 | Um extrato com instante de referência anterior ao último ajuste conhecido **não** sobrescreve o saldo | Teste de regressão do defeito R-02 |
| RF-I4 | O mesmo gasto não conta duas vezes no saldo nem no histórico, entre manual, CSV e OFX | Testes de regressão de R-01 e R-03 |
| RF-I5 | A média de gastos essenciais usa a **cobertura real** do histórico (por conta e por fonte), não a data da transação mais antiga | Teste de regressão de R-04 |
| RF-I6 | Compromissos vencidos e não pagos não desaparecem na virada do ciclo | Teste de regressão de R-07 |
| RF-I7 | Escritas concorrentes não duplicam entidades (ex.: duas reservas) nem causam deadlock entre exclusão e escrita | Testes de concorrência de R-05 e R-06 |
| RF-I8 | Divergência entre saldo persistido e registro de ajustes é detectável e vira motivo no Financial Confidence Engine | Teste com divergência injetada |

### 12.2 Financial Confidence Engine (planejado, Sprint 7)

Motor determinístico, em Java puro (`engine/confidence`, nome a confirmar na S7-10), que avalia **a qualidade da entrada** do Saldo Livre. Não altera o cálculo: classifica a confiança e explica por quê.

| Estado | Significado | Efeito no produto |
| :--- | :--- | :--- |
| `HIGH` | Dados suficientes e atualizados | Saldo Livre e plano exibidos normalmente |
| `LIMITED` | Dados parcialmente confiáveis | Saldo Livre exibido **com** as limitações listadas; plano exibido com aviso |
| `INSUFFICIENT` | Dados insuficientes para decisão confiável | Saldo Livre exibido como estimativa, sem plano de aporte. A API **não** devolve plano (falha segura, §0.5) |

Fatores candidatos (cada um produz um **motivo** com código e texto, nunca um número de confiança): idade da última confirmação do saldo; cobertura do histórico por conta nos últimos 30 dias; uso de estimativas do onboarding no lugar de histórico; transações não conciliadas entre fontes; contas fixas e cartões sem dados (compromissos desconhecidos); qualidade da importação (linhas sem categoria, duplicadas); divergência do RF-I8. Os limiares (D-04) são heurísticas iniciais, documentadas como tal, revistas com dados do beta. **Não inventar percentual de confiança.**

## 13. Fases e portões (plano experimental de ~30 dias)

O prazo de 30 dias é uma meta experimental. **Nenhum portão é aprovado para cumprir data.** Cada portão termina com decisão GO/NO-GO registrada no `PROGRESS.md` e aprovada pelo fundador.

| Portão | Fim da | Critérios de aprovação |
| :--- | :--- | :--- |
| **G1 Integridade** | Sprint 7 | Nenhum defeito de integridade P0 aberto (`RISKS.md`); testes de regressão reproduzem cada defeito corrigido (falham sem a correção); testes de concorrência passam; invariantes do §6.2 preservadas; resultado do Saldo Livre rastreável até os ajustes (RF-I2); Financial Confidence Engine implementado; revisão independente concluída |
| **G2 Prontidão para beta** | Sprint 8 | CI verde a cada commit; varredura de dependências sem vulnerabilidade crítica conhecida sem mitigação; HTTPS obrigatório e CSP ativa; limite de tentativas de login; reautenticação para operações sensíveis; backup automatizado **com restauração testada**; monitoramento de disponibilidade; métricas técnicas sem PII; prazos e fallback em todas as integrações; runbook de deploy e rollback; p95 medido nos três regimes (cache quente, cache frio, provedor fora) com método registrado. Meta-hipótese: p95 < 3 s para o plano e custo ≤ R$ 100/mês |
| **G3 Primeiro valor** | Sprint 9 | Quick Scan e modo demonstração funcionando sem cadastro; premissas e limitações visíveis; distinção estimativa × cálculo completo; tempo até o primeiro diagnóstico medido em sessões observadas. Meta-hipótese: ≤ 60 s |
| **G4 Evidência de utilidade** | Sprints 10 e 11 | Beta executado conforme protocolo; indicadores medidos (hipóteses: 20 participantes, ≥ 10 entrevistas, ≥ 70% conclusão do onboarding, ≥ 40% retenção D7, 0 incidente financeiro crítico); decisão GO / ITERATE / PIVOT / NO-GO registrada no §11 |

Depois do G4 não há autorização automática para novas funcionalidades: a próxima fase é definida pela decisão da Sprint 11.
