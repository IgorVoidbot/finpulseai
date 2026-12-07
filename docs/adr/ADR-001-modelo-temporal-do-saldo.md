# ADR-001 — Referência temporal, conciliação e edição de conta

**Estado:** proposta da S7-01 para decisão do fundador (D-01, D-08 e D-09). A implementação pertence às tarefas posteriores.

**D-08 adotada como proposta em 06/12/2026** (comandos separados + versão), implementada na S7-12 por instrução do fundador ("pode seguir") depois do teste manual. A aprovação formal da A-INV e de D-01 e D-09 continua pendente.

## Contexto

A conta persiste um valor e um instante de confirmação. Um ajuste altera apenas o valor. Ao receber uma confirmação, a entidade grava o relógio do processo. O parser oferece a data civil do saldo. Dessa combinação não se pode reconstruir qual evento já estava incluído na confirmação. Um lock serializa as escritas no banco, mas não torna atual a cópia de uma conta que ficou aberta no navegador. Ver M-01 a M-09 na [matriz](../integrity/MATRIX.md).

## Alternativas

| Alternativa | Como lidaria com o problema | Custo e limite |
|---|---|---|
| Confirmação de referência e registro imutável de ajustes | Mantém o saldo materializado. Liga cada confirmação e ajuste à origem, à evidência e à conta. Permite verificar a recomposição. | Exige migração e uma única transação para atualizar valor e trilha. Um vínculo ambíguo exige decisão. |
| Saldo derivado de eventos | Reconstrói a conta pela sequência de eventos e pelas decisões sobre inclusão. | O histórico legado é incompleto; também requer uma base confirmada. Leituras e correções históricas passam a depender da reexecução. |
| Comandos separados e versão otimista | Renomear altera metadados. Confirmar saldo exige uma versão observada ainda válida. | Resolve edição obsoleta, mas sozinho não relaciona o extrato com os ajustes. Só separar comandos deixa duas confirmações concorrentes sem proteção; só versionar continua transformando a edição de nome em confirmação. |
| Partidas dobradas | Exige contrapartidas e permite conferir conservação entre contas. | Introduz plano de contas, lançamentos de abertura e reconciliação do legado. Também depende de evidência bancária. Fora do escopo autorizado. |

## Escolha proposta e consequências

Combinar confirmação de referência e ajustes com comandos separados e controle de versão. A posição exibida deve ser igual ao valor da confirmação vigente mais os ajustes aplicáveis ainda não incluídos nela. A conta, a confirmação e o ajuste são da mesma pessoa; a mutação do valor, a trilha e a versão têm um único commit. Conciliar mantém a identidade do evento e registra por que sua contribuição passou a ser representada pela confirmação. Estorno ou correção preserva o registro anterior.

- **Tempo:** registrar ocorrência e precisão recebida (dia civil ou instante com fuso), registro no sistema, referência bancária e importação. Preservar o fuso da fonte; para datas civis locais, usar America/Sao_Paulo. Nunca preencher uma hora desconhecida com meia-noite para ordenar eventos.
- **Ordem e origem:** a ordem de commit/versão resolve concorrência interna. A comparação da referência bancária ordena confirmações compatíveis do mesmo extrato/conta. Um arquivo antigo pode complementar histórico identificado sem tomar o lugar da confirmação vigente. Referências iguais e conteúdo equivalente são idempotentes. Se divergirem, registrar pendência e preservar a última base válida.
- **Inclusão:** evento com vínculo comprovado a um movimento incluído no extrato é absorvido uma vez; evento comprovadamente posterior ou pendente no banco continua sendo ajuste. Para um gasto manual do mesmo dia, registrar se a pessoa o reconhece no saldo confirmado (D-01). Quando faltar evidência, manter estado pendente e motivo; uma divergência que comprometa o saldo impede liberar valor. Ordem cronológica sozinha não resolve inclusão.
- **Importação:** manter identidade da instituição/conta, tipo, moeda e intervalo do extrato. Com vínculo inicial desconhecido, solicitar confirmação da associação (D-09); divergência ou referência ambígua impede atualização até resolução. Persistir confirmação mesmo quando o valor coincide: a nova evidência pode alterar a cobertura sem gerar delta.
- **Edição de conta:** o comando de metadados não transporta saldo. Na confirmação absoluta, comparar a versão observada sob controle transacional e devolver conflito para releitura se outro evento mudou o estado (D-08). Ajustes incrementais mantêm a proteção contra atualização perdida.
- **Legado:** importar o valor existente como base de origem LEGACY_UNKNOWN, com referência bancária desconhecida. Preservar a data histórica como informação legada, sem inferir cobertura nem criar ajustes retroativos. A primeira confirmação verificável inicia a trilha confiável.
- **Verificação:** recompor por conta, comparar em centavos e conservar a causa de qualquer divergência. O custo de persistência cresce por evento. Os estados de confiança, a exibição por canal e a exclusão da trilha junto com a conta precisam de verificação nas tarefas subsequentes.

**Exemplo de aceitação da proposta.** Um saldo confirmado de 1.000,00 e uma despesa comprovadamente posterior de 80,00 resultam em 920,00. Quando um extrato de 920,00 trouxer evidência da inclusão dessa despesa, a referência muda e o ajuste passa a constar como incluído. A posição continua em 920,00, com ambas as origens consultáveis. Se faltar o vínculo, a posição conciliada fica pendente até esclarecimento. Duas confirmações com a mesma referência e valores incompatíveis preservam a divergência; a última a chegar não ganha prioridade automática.

D-01 exige decisão sobre a interação para o mesmo dia; D-08 sobre a combinação de comandos e versão; D-09 sobre o vínculo inicial. Os critérios de aprovação da investigação constam da S7-01. Esta proposta não altera o schema.
