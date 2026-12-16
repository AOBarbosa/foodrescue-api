# Plano de finalização do PerishRescue

14/12/2026 · André Barbosa · revisado em 14/12/2026 por Clovis (decisão sobre os padrões dos hot spots)

> Cópia do documento [Plano de finalização do PerishRescue](https://claude.ai/artifact/AYVSSv5PQSjjFbS3ncuZ7q), revisada depois da E8. Onde as duas versões divergem, vale esta.

## Objetivo

Para fechar o projeto, faltam duas etapas: ajustar o framework conforme o feedback do professor e criar mais duas instâncias, **Floricultura** (André) e **Farmácia** (Clovis). Os ajustes vêm primeiro, porque as duas instâncias dependem deles.

O framework **PerishRescue** tem quatro hot spots (recurso perecível, precificação, regras de resgate e horizonte de previsão), mais as estratégias de previsão de demanda, risco, desconto e destino do excedente, e uma instância completa, o **FoodRescue**. Depois da E8 são 370 testes, todos passando.

## Feedback do professor e decisão

O professor confirmou que o `PriceCalculator` é chamado pelo `OfferService` (o ponto fixo), na criação da oferta e no agendador. Depois disso, não questionou o hot spot em si. A crítica foi ao `FoodItemPricingPolicy`, que implementava `PricingPolicy` e guardava outra `PricingPolicy` dentro dele:

```java
private final PricingPolicy hoursUntilClosing = new StepwiseDepreciationPolicy(...);
// if sacola-surpresa -> 75%, senão -> hoursUntilClosing.discountFor(...)
```

O problema estava na forma de reaproveitar o padrão do framework:

- a política interna era criada com `new` e ficava escondida, então o framework não a enxergava e ela não podia ser configurada nem trocada;
- duas regras diferentes ficavam misturadas numa classe só;
- não seguia nenhum padrão de projeto reconhecível.

O professor sugeriu evitar a política interna ou, se ela fosse necessária, usar um Composite.

**Decisão:** evitar a política interna, sem Composite, e **tirar do framework as implementações padrão de todos os hot spots** (E8). O núcleo passa a ter só as interfaces. Cada instância declara as suas implementações, e a aplicação não sobe se faltar alguma.

| Hot spot ou estratégia | Interface no framework | Implementação no FoodRescue |
| --- | --- | --- |
| 2. Preço | `PricingPolicy` | `FoodItemPricingPolicy`: 75% na sacola-surpresa; 30% a 4h e 70% a 1h do fechamento; calcula sozinha, sem outra política dentro |
| 3. Regras de resgate | `RescueRule` (lista, pode ficar vazia) | `QuotaPerBeneficiaryRule` (3 por CPF/dia) e `PickupWindowRule` |
| 4. Horizonte | `ForecastHorizon` | `FoodItemForecastHorizon` (hora a hora até o fechamento) |
| Previsão de demanda | `DemandForecastStrategy` | `HistoricalAverageForecastStrategy` ou `GeminiDemandForecastStrategy` (`foodrescue.forecast.provider`) |
| Risco de desperdício | `RiskCalculator` | `SurplusRatioRiskCalculator` |
| Desconto recomendado | `DiscountRecommendationStrategy` | `RiskWeightedDiscountStrategy` |
| Destino do excedente | `SurplusDestinationStrategy` | `DiscountThenPriorityStrategy` |

Só a infraestrutura continua com padrão no núcleo (`@ConditionalOnMissingBean`): o relógio (`SystemTimeProvider`) e o publicador de eventos (`InProcessDomainEventPublisher`). Eles não são pontos de variação do domínio.

As classes que eram padrão foram apagadas (`StepwiseDepreciationPolicy`, `DeadlineForecastHorizon`, `MinimumLotRule`) ou movidas para o FoodRescue (as estratégias, as regras de cota e janela e o cliente do Gemini). As configurações do núcleo ficam em `perishrescue.*` (`PerishRescueProperties`); as da instância, em `foodrescue.*` (`FoodRescueProperties`).

**Por que não o Composite:** ele resolveria a política escondida, mas manteria a ideia de "padrão do framework que a instância completa". Sem padrões, a pergunta "o núcleo deve ter implementações padrão?" fica respondida, e cada instância mostra com clareza como varia cada hot spot. Uma instância que precise combinar regras de preço faz isso na sua própria política, com métodos separados e visíveis.

**Custo:** as instâncias novas não reaproveitam mais as regras prontas e as estratégias do núcleo. Elas escrevem as suas ou copiam as do FoodRescue e ajustam (ver os riscos).

## Etapa 1: ajustes no framework

Quatro tarefas, antes das instâncias. A 1.1 muda a forma de declarar os hot spots, por isso as duas instâncias dependem dela. Os responsáveis das tarefas abertas são uma sugestão.

| # | Tarefa | Responsável | Status |
| --- | --- | --- | --- |
| 1.1 | Hot spots sem implementação padrão (E8), no lugar do Composite | Clovis | Concluída (PR #30) |
| 1.2 | `@Version` no estoque | Clovis | Não iniciada |
| 1.3 | Reescrever o `seed.sh` para o esquema atual | Clovis | Não iniciada |
| 1.4 | Atualizar diagramas e documentação dos hot spots | Clovis | Feita junto com a 1.1 |

### 1.1 Hot spots sem implementação padrão

1. `PerishRescueDefaultsAutoConfiguration` cria só o relógio e o publicador de eventos.
2. `FoodItemPricingPolicy` calcula o desconto sozinha.
3. O FoodRescue declara as próprias regras, horizonte e estratégias em `FoodRescueRulesConfiguration` e `FoodRescueStrategiesConfiguration`.
4. Configurações tipadas: `PerishRescueProperties` (núcleo) e `FoodRescueProperties` (instância), no lugar das chaves `app.*`.
5. Testes: o núcleo testa os serviços com estratégias de teste; o `FoodRescueApplicationTest` confere que a instância declara todos os hot spots.

### 1.2 `@Version` no estoque

- Adicionar `@Version` em `PerishableResource` e a coluna `version` na tabela `resources` (changelog Liquibase novo). Hoje só a `Offer` tem `@Version`.
- O `RestExceptionHandler` já trata `ObjectOptimisticLockingFailureException`, então o conflito chega ao cliente como erro.
- Teste de concorrência: duas vendas no balcão ao mesmo tempo não podem deixar o estoque errado. O `ReservationConcurrencyTest` serve de modelo.

### 1.3 `seed.sh`

O script ainda grava em `establishments`, `consumers` e `products`. Ele deve passar a usar `offerers`, `beneficiaries` (com CPF), `resources` + `food_items` e os novos status de oferta e reserva. Se der tempo, cada instância ganha o seu seed.

### 1.4 Documentação

Feita junto com a 1.1: diagramas `docs/uml/` v2b, v2c e m2b, seções 5.2 a 5.4 de `docs/DOCUMENTACAO_SISTEMA.md`, `ARCHITECTURE.md`, `CHANGELOG.md` (E8) e os slides 5 e 11 da apresentação. Vale mandar o diagrama v2b ao professor para validar a decisão antes de as instâncias copiarem o desenho.

## Etapa 2: o que toda instância precisa ter

Cada instância é um módulo novo em `instances/` que segue o FoodRescue como modelo. O código do framework não muda. Se uma instância precisar mexer no framework, isso vira uma tarefa separada, combinada entre os dois.

Como o framework não traz padrões, **toda instância declara os sete beans** da tabela da decisão (preço, regras, horizonte e as quatro estratégias). Se faltar um, a aplicação não sobe.

| Parte | No FoodRescue | Na nova instância |
| --- | --- | --- |
| Módulo Maven | `instances/foodrescue/pom.xml`, jar `foodrescue` | `instances/<nome>/pom.xml` + `<module>` no `pom.xml` raiz |
| Aplicação | `FoodRescueApplication` (`@SpringBootApplication @EnablePerishRescue`) | `<Nome>Application` |
| Hot spot 1: recurso | `FoodItem extends PerishableResource`, com `criticalDeadline()` | subclasse própria, com o seu prazo crítico |
| DTOs, mapper, controller | `RegisterFoodItemDTO`, `FoodItemDTO`, `FoodItemMapper`, `FoodItemController` em `/food-items` | os mesmos quatro, com rota própria |
| Hot spot 2: preço | `FoodItemPricingPolicy` | uma `PricingPolicy` própria (obrigatória) |
| Hot spot 3: regras | `FoodRescueRulesConfiguration` (cota por CPF, horário de retirada) | beans de `RescueRule` próprios; o `ReservationHistory` do núcleo ajuda nas regras de cota |
| Hot spot 4: previsão | `FoodItemForecastHorizon` (hora a hora até o fechamento) | `ForecastHorizon` próprio (obrigatório) |
| Estratégias | `FoodRescueStrategiesConfiguration` (previsão, risco, desconto, excedente) | as quatro estratégias: próprias ou copiadas do FoodRescue e ajustadas |
| Banco | `foodrescue-master.xml` inclui o master do framework e cria `food_items` + `_aud` | master próprio, tabelas próprias + `_aud` |
| Configuração | `perishrescue.*` (categorias, título do Swagger, descrição do negócio, teto de desconto) e `foodrescue.*` (`FoodRescueProperties`) | os mesmos `perishrescue.*`, com os valores da instância, e uma classe de propriedades própria (`<nome>.*`) |
| Testes | contexto (com a checagem dos hot spots), entidade, preço, horizonte, controller e fluxo de reserva ponta a ponta | os mesmos seis tipos |

Para a apresentação contar, cada instância precisa **variar os quatro hot spots** de um jeito que faça sentido no seu domínio. Só trocar os números do FoodRescue não basta.

Para as duas instâncias rodarem lado a lado, cada uma usa um banco próprio no `docker-compose.yml` (`florescue`, `pharmarescue`) e uma porta própria.

## Instância Floricultura (André)

**Status:** implementada na branch `feat/instancia-floricultura` (41 testes). Ver a seção 14.1 de `docs/DOCUMENTACAO_SISTEMA.md` para o que foi feito; as diferenças em relação à proposta abaixo são a fração da vida em vaso no preço e a `PickupBeforeClosingRule` no lugar da `SameDayPickupRule`.

O **FloRescue** resgata flores e plantas antes de murcharem. A diferença principal para o FoodRescue é a escala de tempo: a flor perde valor **por dia desde o corte**, e não por hora até o fechamento. Módulo `instances/florescue`, rota `/flowers`.

| Hot spot | Proposta | Diferença para o FoodRescue |
| --- | --- | --- |
| 1. Recurso | `FlowerItem`: espécie, tipo (`CUT_FLOWER`, `POTTED_PLANT`, `ARRANGEMENT`), data de corte e vida em vaso em dias. `lifecycleStart()` = data de corte; `criticalDeadline()` = corte + vida em vaso | o prazo vem da vida útil da flor, não do horário de fechamento |
| 2. Preço | `FlowerPricingPolicy`: desconto por dia desde o corte (por exemplo, 20% no 2º dia, 40% no 3º, 60% no 4º) e desconto extra no dia seguinte a datas como Dia das Mães e Dia dos Namorados; vale o maior | conta os dias desde o início da vida útil, e não o tempo até o prazo |
| 3. Regras | regras novas `BunchSizeRule` (flor de corte só em maços, por exemplo 5 hastes) e `SameDayPickupRule` (flor de corte retirada no mesmo dia da reserva), mais uma janela de retirada própria | regras sobre a quantidade e o dia da retirada, que o FoodRescue não tem |
| 4. Previsão | `FlowerForecastHorizon`: dia a dia até o fim da vida em vaso | janela em dias, não em horas |

- Categorias de ofertante: `FLOWER_SHOP`, `GARDEN_CENTER`, `WHOLESALER`.
- Descrição do negócio para o Gemini: "uma floricultura ou atacado de flores".
- Ponto a decidir: as datas comemorativas ficam fixas no código ou na classe de propriedades da instância.

## Instância Farmácia (Clovis)

**Status:** implementada na branch `feat/instancia-farmacia`. Ver a seção 14.2 de `docs/DOCUMENTACAO_SISTEMA.md`. A implementação foi além da proposta abaixo para que cada hot spot use um mecanismo próprio: validade em mês/ano, preço em curva contínua que lê o estoque, uma reserva aberta por princípio ativo (no lugar da cota mensal), janela rolante de 4 semanas e estratégias com média ponderada, estoque de segurança e faixas de risco. O controlado é recusado já no cadastro, e a janela em semanas pediu uma correção no núcleo (`ForecastWindow.lengthOf`).

O **PharmaRescue** repassa medicamentos e produtos de farmácia perto do vencimento. A diferença principal para as outras instâncias é que a regra de resgate tem **restrição legal**: medicamento com receita exige o número da receita, e controlado não pode ser ofertado. Módulo `instances/pharmarescue`, rota `/medicines`.

| Hot spot | Proposta | Diferença para as outras instâncias |
| --- | --- | --- |
| 1. Recurso | `MedicineItem`: princípio ativo, lote, validade, tarja (`FREE`, `RED`, `BLACK`) e se é genérico. `criticalDeadline()` = validade menos uma margem de segurança (por exemplo, 30 dias) | prazo em meses, com margem antes do vencimento |
| 2. Preço | `MedicinePricingPolicy`: desconto por dias até o prazo (por exemplo, 10% a 90 dias, 25% a 60, 40% a 30) e desconto mínimo fixo para genéricos; vale o maior | escala de dias e um desconto que depende de atributo do produto |
| 3. Regras | regras novas `PrescriptionRequiredRule` (tarja vermelha exige o número da receita, enviado nos `attributes` da reserva) e `MonthlyQuotaRule` (cota por CPF por mês, usando o `ReservationHistory`) | primeira regra que usa os `attributes` da reserva |
| 4. Previsão | `MedicineForecastHorizon`: semana a semana até o prazo | janela longa, em semanas |

- Categorias de ofertante: `PHARMACY`, `DRUGSTORE`, `DISTRIBUTOR`.
- Medicamento controlado (tarja preta) é barrado ao criar a oferta, com uma validação da instância, e não só na reserva.
- A cota mensal fica na instância, então a farmácia não depende mais de mudança no framework.

## Ordem e dependências

Só a tarefa 1.1 bloqueia as instâncias. Depois que ela entrar na `develop` (e, de preferência, o professor validar a decisão), André e Clovis trabalham em paralelo, cada um no seu módulo.

```mermaid
flowchart LR
    subgraph E1["Etapa 1 · framework"]
        T11["1.1 Hot spots sem padrão"]
        T12["1.2 @Version no estoque"]
        T13["1.3 seed.sh"]
        T14["1.4 Docs dos hot spots"]
    end
    T11 --> G{"PR da 1.1<br/>na develop"}
    G --> FLORI["Floricultura<br/>André · florescue"]
    G --> FARMA["Farmácia<br/>Clovis · pharmarescue"]
    FLORI --> FECH["Fechamento<br/>documentação<br/>diagramas UML<br/>apresentação"]
    FARMA --> FECH
```

*1.2 a 1.4 não bloqueiam nada.*

Enquanto a 1.1 não entra na `develop`, dá para adiantar as partes que não dependem dela: entidade, DTOs, mapper, controller e Liquibase. Cada instância tem uma branch própria (`feat/instancia-floricultura`, `feat/instancia-farmacia`) e entra na `develop` por PR, com o CI verde.

As datas ainda não estão definidas; o prazo de entrega do professor define o cronograma.

## Riscos e pontos em aberto

| Risco | O que fazer |
| --- | --- |
| O professor preferir que o núcleo tenha padrões (ou o Composite) depois que as instâncias estiverem prontas | Mandar o diagrama v2b antes de começar a parte de preço e regras das instâncias |
| Código repetido entre as instâncias (estratégias de previsão, risco, desconto e excedente copiadas do FoodRescue) | Aceitar a cópia nas instâncias; se pesar, combinar entre os dois um módulo opcional de componentes, que a instância registra por conta própria |
| Uma instância precisar mudar o framework | Abrir uma tarefa de framework separada, revisada pelos dois, em vez de mudar o núcleo dentro da branch da instância |
| Conflitos no `pom.xml` raiz e no `docker-compose.yml`, que as duas branches alteram | Cada um acrescenta só a sua linha; quem fizer o merge depois resolve |
| Instâncias parecidas demais com o FoodRescue | Cada hot spot da instância deve ter uma diferença que dê para explicar em uma frase (ver as tabelas das instâncias) |

- [ ] Qual é o prazo de entrega e se há apresentação?
- [ ] O professor exige um número mínimo de hot spots variados por instância?
- [ ] O André concorda com a retirada dos padrões no lugar do Composite?
- [ ] A divisão das tarefas 1.2 e 1.3 está boa para os dois?
