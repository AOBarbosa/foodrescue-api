# Plano de finalização do PerishRescue

14/12/2026 · André Barbosa

> Cópia do documento [Plano de finalização do PerishRescue](https://claude.ai/artifact/AYVSSv5PQSjjFbS3ncuZ7q).

## Objetivo

Para fechar o projeto, faltam duas etapas: ajustar o framework conforme o feedback do professor e criar mais duas instâncias, **Floricultura** (André) e **Farmácia** (Clovis). Os ajustes vêm primeiro, porque as duas instâncias dependem deles.

Hoje a branch `develop` tem o framework **PerishRescue** com quatro hot spots (recurso perecível, precificação, regras de resgate e horizonte de previsão) e uma instância completa, o **FoodRescue**. São 372 testes, todos passando.

## Feedback do professor e decisão

**Decisão:** a precificação passa a usar o padrão **Composite**. Várias `PricingPolicy` são combinadas e vence o **maior desconto**.

O professor confirmou que o `PriceCalculator` é chamado pelo `OfferService` (o ponto fixo), na criação da oferta e no agendador. Depois disso, não questionou o hot spot em si. A crítica foi ao `FoodItemPricingPolicy`, que implementa `PricingPolicy` e guarda outra `PricingPolicy` dentro dele:

```java
private final PricingPolicy hoursUntilClosing = new StepwiseDepreciationPolicy(...);
// if sacola-surpresa -> 75%, senão -> hoursUntilClosing.discountFor(...)
```

O problema está na forma de reaproveitar o padrão, não no reaproveitamento:

- a política interna é criada com `new` e fica escondida, então o framework não a enxerga e ela não pode ser configurada nem trocada;
- duas regras diferentes ficam misturadas numa classe só, com `if`/`instanceof`;
- não segue nenhum padrão de projeto reconhecível.

O professor sugeriu evitar a política interna ou, se ela for necessária, usar um Composite. Escolhemos o Composite.

| Papel no Composite | Classe | Módulo |
| --- | --- | --- |
| Component | `PricingPolicy` (já existe) | framework |
| Composite | `CompositePricingPolicy` (nova): guarda uma `List<PricingPolicy>` e devolve o maior desconto | framework |
| Leaf padrão | `StepwiseDepreciationPolicy` (já existe) | framework |
| Leaf da instância | `SurpriseBagPricingPolicy` (nova, só a regra dos 75%) | FoodRescue |

O resultado continua o mesmo de hoje: a sacola-surpresa dá 75%, e o desconto por horas chega no máximo a 70%. O desenho também segue o hot spot de regras de resgate, em que o `ReservationService` já recebe uma `List<RescueRule>` declarada como beans.

A outra pergunta (se o núcleo deve ter implementações padrão) ficou sem resposta. Mantemos os padrões: é prática comum de framework ter um hot spot com padrão que a instância pode substituir.

## Etapa 1: ajustes no framework

Quatro tarefas, todas na `develop` e antes das instâncias. A 1.1 bloqueia as duas instâncias, porque muda a forma de declarar a precificação. Os responsáveis são uma sugestão.

| # | Tarefa | Responsável | Status |
| --- | --- | --- | --- |
| 1.1 | Composite de precificação | André | Não iniciada |
| 1.2 | `@Version` no estoque | Clovis | Não iniciada |
| 1.3 | Reescrever o `seed.sh` para o esquema atual | Clovis | Não iniciada |
| 1.4 | Atualizar diagramas e documentação do hot spot 2 | André | Não iniciada |

### 1.1 Composite de precificação

1. Criar `CompositePricingPolicy implements PricingPolicy` no `perishrescue-business`. Ela recebe uma `List<PricingPolicy>` e devolve o maior desconto; sem filhos, devolve 0%.
2. O `PriceCalculator` passa a receber `List<PricingPolicy>` (todos os beans) e monta o Composite. O Composite não é um bean, para não entrar na própria lista.
3. A `StepwiseDepreciationPolicy` padrão continua com `@ConditionalOnMissingBean`. Uma instância que queira o desconto por tempo junto com regras próprias declara a sua `StepwiseDepreciationPolicy` como bean.
4. No FoodRescue, trocar o `FoodItemPricingPolicy` por dois beans: `SurpriseBagPricingPolicy` (75%) e uma `StepwiseDepreciationPolicy` (30% a 4h e 70% a 1h do fechamento).
5. Testes: o Composite sozinho (maior desconto, lista vazia, filho que devolve `null`) e o FoodRescue com os mesmos resultados de hoje.

### 1.2 `@Version` no estoque

- Adicionar `@Version` em `PerishableResource` e a coluna `version` na tabela `resources` (changelog Liquibase novo).
- O `RestExceptionHandler` já trata `ObjectOptimisticLockingFailureException`, então o conflito chega ao cliente como erro.
- Teste de concorrência: duas vendas no balcão ao mesmo tempo não podem deixar o estoque errado. O `ReservationConcurrencyTest` serve de modelo.

### 1.3 `seed.sh`

O script ainda grava em `establishments`, `consumers` e `products`. Ele deve passar a usar `offerers`, `beneficiaries` (com CPF), `resources` + `food_items` e os novos status de oferta e reserva. Se der tempo, cada instância ganha o seu seed.

### 1.4 Documentação

Refazer o diagrama do hot spot 2 em `docs/uml/` e atualizar a seção 5.2 de `docs/DOCUMENTACAO_SISTEMA.md` e o `CHANGELOG.md`. Vale mandar o diagrama novo ao professor para validar antes de copiar o desenho nas instâncias.

## Etapa 2: o que toda instância precisa ter

Cada instância é um módulo novo em `instances/` que segue o FoodRescue como modelo. O código do framework não muda. Se uma instância precisar mexer no framework, isso vira uma tarefa separada, combinada entre os dois.

| Parte | No FoodRescue | Na nova instância |
| --- | --- | --- |
| Módulo Maven | `instances/foodrescue/pom.xml`, jar `foodrescue` | `instances/<nome>/pom.xml` + `<module>` no `pom.xml` raiz |
| Aplicação | `FoodRescueApplication` (`@SpringBootApplication @EnablePerishRescue`) | `<Nome>Application` |
| Hot spot 1: recurso | `FoodItem extends PerishableResource`, com `criticalDeadline()` | subclasse própria, com o seu prazo crítico |
| DTOs, mapper, controller | `RegisterFoodItemDTO`, `FoodItemDTO`, `FoodItemMapper`, `FoodItemController` em `/food-items` | os mesmos quatro, com rota própria |
| Hot spot 2: preço | beans de `PricingPolicy` (depois da tarefa 1.1) | pelo menos uma `PricingPolicy` própria |
| Hot spot 3: regras | `FoodRescueRulesConfiguration` (cota por CPF, horário de retirada) | beans de `RescueRule`: reaproveitar as do framework ou criar novas |
| Hot spot 4: previsão | `FoodItemForecastHorizon` (hora a hora até o fechamento) | `ForecastHorizon` próprio ou o padrão `DeadlineForecastHorizon` |
| Banco | `foodrescue-master.xml` inclui o master do framework e cria `food_items` + `_aud` | master próprio, tabelas próprias + `_aud` |
| Configuração | `application.properties`: categorias, título do Swagger, descrição do negócio, teto de desconto | os mesmos campos, com os valores da instância |
| Testes | contexto, entidade, preço, horizonte, controller e fluxo de reserva ponta a ponta | os mesmos seis tipos |

Para a apresentação contar, cada instância precisa **variar os quatro hot spots** de um jeito que faça sentido no seu domínio. Só trocar os números do FoodRescue não basta.

Para as duas instâncias rodarem lado a lado, cada uma usa um banco próprio no `docker-compose.yml` (`florescue`, `pharmarescue`) e uma porta própria.

## Instância Floricultura (André)

O **FloRescue** resgata flores e plantas antes de murcharem. A diferença principal para o FoodRescue é a escala de tempo: a flor perde valor **por dia desde o corte**, e não por hora até o fechamento. Módulo `instances/florescue`, rota `/flowers`.

| Hot spot | Proposta | Diferença para o FoodRescue |
| --- | --- | --- |
| 1. Recurso | `FlowerItem`: espécie, tipo (`CUT_FLOWER`, `POTTED_PLANT`, `ARRANGEMENT`), data de corte e vida em vaso em dias. `lifecycleStart()` = data de corte; `criticalDeadline()` = corte + vida em vaso | o prazo vem da vida útil da flor, não do horário de fechamento |
| 2. Preço | Composite com dois leaves: `StepwiseDepreciationPolicy` com `SINCE_START` em dias (por exemplo, 20% no 2º dia, 40% no 3º, 60% no 4º) e `PostHolidayPricingPolicy`, com desconto extra no dia seguinte a datas como Dia das Mães e Dia dos Namorados | usa a referência `SINCE_START`, que o FoodRescue não usa |
| 3. Regras | `MinimumLotRule` (flor de corte só em maços, por exemplo 5 hastes) + `PickupWindowRule` + regra nova `SameDayPickupRule` (flor de corte retirada no mesmo dia da reserva) | reaproveita a `MinimumLotRule`, que o FoodRescue não usa, e cria uma regra própria |
| 4. Previsão | `DeadlineForecastHorizon` com granularidade em dias, ou um `FlowerForecastHorizon` dia a dia até o fim da vida em vaso | janela em dias, não em horas |

- Categorias de ofertante: `FLOWER_SHOP`, `GARDEN_CENTER`, `WHOLESALER`.
- Descrição do negócio para o Gemini: "uma floricultura ou atacado de flores".
- Ponto a decidir: as datas comemorativas ficam fixas no código ou em `application.properties`.

## Instância Farmácia (Clovis)

O **PharmaRescue** repassa medicamentos e produtos de farmácia perto do vencimento. A diferença principal para as outras instâncias é que a regra de resgate tem **restrição legal**: medicamento com receita exige o número da receita, e controlado não pode ser ofertado. Módulo `instances/pharmarescue`, rota `/medicines`.

| Hot spot | Proposta | Diferença para as outras instâncias |
| --- | --- | --- |
| 1. Recurso | `MedicineItem`: princípio ativo, lote, validade, tarja (`FREE`, `RED`, `BLACK`) e se é genérico. `criticalDeadline()` = validade menos uma margem de segurança (por exemplo, 30 dias) | prazo em meses, com margem antes do vencimento |
| 2. Preço | Composite com dois leaves: `StepwiseDepreciationPolicy` com `UNTIL_DEADLINE` em dias (por exemplo, 10% a 90 dias, 25% a 60, 40% a 30) e `GenericDrugPricingPolicy`, com desconto mínimo fixo para genéricos | escala de dias e um leaf que depende de atributo do produto |
| 3. Regras | regra nova `PrescriptionRequiredRule` (tarja vermelha exige o número da receita, enviado nos `attributes` da reserva) + cota por CPF por mês | primeira regra que usa os `attributes` da reserva |
| 4. Previsão | `DeadlineForecastHorizon` em dias, ou um horizonte por semana até a validade | janela longa, em semanas |

- Categorias de ofertante: `PHARMACY`, `DRUGSTORE`, `DISTRIBUTOR`.
- Medicamento controlado (tarja preta) é barrado ao criar a oferta, com uma validação da instância, e não só na reserva.
- **Depende do framework:** a `QuotaPerBeneficiaryRule` só conta por dia. Para a cota mensal, ou ela ganha um período configurável no framework (tarefa nova, combinada com o André), ou a farmácia cria a própria regra de cota.

## Ordem e dependências

Só a tarefa 1.1 bloqueia as instâncias. Depois que o professor validar o Composite, André e Clovis trabalham em paralelo, cada um no seu módulo.

```mermaid
flowchart LR
    subgraph E1["Etapa 1 · framework"]
        T11["1.1 Composite de preço"]
        T12["1.2 @Version no estoque"]
        T13["1.3 seed.sh"]
        T14["1.4 Docs do hot spot 2"]
    end
    T11 --> G{"Composite<br/>validado"}
    G --> FLORI["Floricultura<br/>André · florescue"]
    G --> FARMA["Farmácia<br/>Clovis · pharmarescue"]
    FLORI --> FECH["Fechamento<br/>documentação<br/>diagramas UML<br/>apresentação"]
    FARMA --> FECH
```

*1.2 a 1.4 não bloqueiam nada.*

Enquanto a 1.1 não fica pronta, dá para adiantar as partes que não dependem de preço: entidade, DTOs, mapper, controller, Liquibase e regras de resgate. Cada instância tem uma branch própria (`feat/instancia-floricultura`, `feat/instancia-farmacia`) e entra na `develop` por PR, com o CI verde.

As datas ainda não estão definidas; o prazo de entrega do professor define o cronograma.

## Riscos e pontos em aberto

| Risco | O que fazer |
| --- | --- |
| O professor pedir outro desenho para a precificação depois que as instâncias usarem o Composite | Mandar o diagrama da 1.1 antes de começar a parte de preço das instâncias |
| Uma instância precisar mudar o framework (por exemplo, a cota mensal da Farmácia) | Abrir uma tarefa de framework separada, revisada pelos dois, em vez de mudar o núcleo dentro da branch da instância |
| Conflitos no `pom.xml` raiz e no `docker-compose.yml`, que as duas branches alteram | Cada um acrescenta só a sua linha; quem fizer o merge depois resolve |
| Instâncias parecidas demais com o FoodRescue | Cada hot spot da instância deve ter uma diferença que dê para explicar em uma frase (ver as tabelas das instâncias) |

- [ ] Qual é o prazo de entrega e se há apresentação?
- [ ] O professor exige um número mínimo de hot spots variados por instância?
- [ ] A divisão das tarefas 1.1 a 1.4 entre André e Clovis está boa para os dois?
- [ ] A cota mensal da Farmácia vai para o framework ou fica na instância?
