# PerishRescue: a API e a instância Floricultura

14/12/2026 · André Barbosa

Este documento explica o que mudou na API, como o framework funciona e como a instância
Floricultura (FloRescue) foi construída em cima dele. Para a referência completa do sistema, veja
[`docs/DOCUMENTACAO_SISTEMA.md`](docs/DOCUMENTACAO_SISTEMA.md); para o histórico detalhado, o
[`CHANGELOG.md`](CHANGELOG.md).

## Sumário

1. [Resumo](#1-resumo)
2. [Arquitetura](#2-arquitetura)
3. [Como o framework funciona](#3-como-o-framework-funciona)
4. [Histórico da refatoração](#4-histórico-da-refatoração)
5. [Instância Floricultura: visão geral](#5-instância-floricultura-visão-geral)
6. [Hot spots da Floricultura](#6-hot-spots-da-floricultura)
7. [Estratégias da Floricultura](#7-estratégias-da-floricultura)
8. [Configuração, banco de dados e execução](#8-configuração-banco-de-dados-e-execução)
9. [Testes e verificação](#9-testes-e-verificação)
10. [FoodRescue × Floricultura](#10-foodrescue--floricultura)
11. [Pendências e próximos passos](#11-pendências-e-próximos-passos)

---

## 1. Resumo

A API deixou de ser um sistema só de alimentos e virou o **framework PerishRescue**, que resolve o
resgate de qualquer recurso perecível. Hoje ele tem duas instâncias: **FoodRescue** (alimentos) e
**FloRescue** (floricultura). Tudo está na branch `develop` do `foodrescue-api`, e os **411
testes** do projeto passam.

- **Fase 2, o framework (etapas E1 a E8):** o código foi dividido em núcleo e instância. O núcleo
  guarda o fluxo comum (cadastros, ofertas, reservas, previsão, indicadores). A instância decide o
  que varia: o tipo de recurso, o preço, as regras de resgate, a janela de previsão e as
  estratégias de risco, desconto e destino do excedente.
- **Fase 3, as instâncias:** a Floricultura é a segunda instância. Ela implementa todos os pontos
  de variação **sem mudar nenhuma linha do framework**. A Farmácia, do Clovis, segue o mesmo
  caminho.
- **Frontend:** o `foodrescue-web` foi atualizado para conversar com a API do framework (PR #30
  do `foodrescue-web`). É o primeiro passo para o frontend da Floricultura.

## 2. Arquitetura

O projeto é um agregador Maven com cinco módulos de framework e um módulo por instância. Cada
instância é uma aplicação Spring Boot executável, com banco e porta próprios.

```mermaid
flowchart LR
    subgraph framework["framework/ (núcleo PerishRescue)"]
        rest[perishrescue-rest] --> business[perishrescue-business]
        business --> persistence[perishrescue-persistence]
        persistence --> domain[perishrescue-domain]
        domain --> core[perishrescue-core]
    end
    subgraph instances["instances/"]
        food["foodrescue<br/>porta 8080 · banco 5433"]
        flo["florescue<br/>porta 8081 · banco 5434"]
    end
    food --> rest
    flo --> rest
```

| Módulo | O que guarda |
|---|---|
| `perishrescue-core` | `Money`, `Percentage`, `TimeProvider`, i18n e o framework de validação |
| `perishrescue-domain` | entidades JPA (`Offerer`, `Beneficiary`, `PerishableResource`, `Offer`, `Reservation`, `Sale`...), DTOs, mappers, builders e a máquina de estados do ciclo de vida |
| `perishrescue-persistence` | repositórios Spring Data e os changelogs Liquibase do núcleo |
| `perishrescue-business` | serviços, as **interfaces** dos hot spots, eventos, agendadores e validadores |
| `perishrescue-rest` | controllers, segurança JWT, tratamento de erros e `@EnablePerishRescue` |
| `foodrescue` | instância 1: `FoodItem` e a implementação de todos os hot spots para alimentos |
| `florescue` | instância 2: `FlowerItem` e a implementação de todos os hot spots para flores |

Regra: o código do framework **nunca** importa nada de `instances/`.

## 3. Como o framework funciona

### Pontos fixos (frozen spots)

O núcleo controla o fluxo e chama o código da instância nos pontos certos (inversão de controle).
O que é igual para qualquer recurso perecível fica fixo:

- **Atores universais:** ofertante (`Offerer`, com CNPJ, categoria e horário de funcionamento) e
  beneficiário (`Beneficiary`, com CPF único).
- **Ciclo de vida:** a `LifecycleStateMachine` controla os status. As entidades só mudam de estado
  por `transitionTo()`.
  - Oferta: `AVAILABLE` → `SOLD_OUT` → `EXPIRED` ou `WITHDRAWN`.
  - Reserva: `RESERVED` → `RESCUED`, `EXPIRED` ou `CANCELLED`.
- **Fluxo de reserva:** `ReservationService.reserve()` é um Template Method. Ele valida, aplica as
  regras de resgate, congela o preço, segura as unidades no estoque e gera o código de retirada. A
  retirada confirmada vira venda.
- **Monitoramento:** o `ExpirationMonitor` expira reservas e ofertas vencidas, e o
  `RepricingScheduler` reprecifica as ofertas periodicamente.

### Hot spots e estratégias

Desde a etapa E8, o núcleo **não traz nenhuma implementação padrão** de hot spot: só as
interfaces. Cada instância declara **sete beans**. Se faltar algum, a aplicação não sobe. Isso
deixa claro, para cada instância, como ela varia cada ponto.

| Ponto de variação | Interface no núcleo | Quem chama |
|---|---|---|
| 1. Recurso | `PerishableResource` (classe abstrata: `criticalDeadline()`, `lifecycleStart()`) | todo o fluxo |
| 2. Preço | `PricingPolicy` | `PriceCalculator`, chamado pelo `OfferService` na publicação, na reserva e na reprecificação |
| 3. Regras de resgate | `RescueRule` (lista; pode ficar vazia) | `ReservationService.reserve()` |
| 4. Horizonte de previsão | `ForecastHorizon` | `DemandForecastService` e `AiRecommendationService` (previsão, urgência de desconto e reavaliação do excedente) |
| Previsão de demanda | `DemandForecastStrategy` | `DemandForecastService` |
| Risco de desperdício | `RiskCalculator` | `WasteRiskService` |
| Desconto recomendado | `DiscountRecommendationStrategy` | `AiRecommendationService` |
| Destino do excedente | `SurplusDestinationStrategy` | `AiRecommendationService`, na reavaliação periódica do excedente |

Só a infraestrutura continua com padrão no núcleo, via `@ConditionalOnMissingBean`: o relógio
(`SystemTimeProvider`) e o publicador de eventos. Eles não são pontos de variação do domínio.

As configurações do núcleo ficam em `perishrescue.*` (`PerishRescueProperties`); as de cada
instância, no prefixo dela (`foodrescue.*`, `florescue.*`).

### Fluxo de chamada: do ponto fixo ao hot spot

Em todos os casos, quem começa a ação é um serviço do núcleo (um ponto fixo). Ele não conhece a
instância: recebe as implementações por injeção de dependência, pela interface, e chama o hot spot
no momento certo. Abaixo, o caminho de cada chamada, com o que acontece na Floricultura.

**Publicar uma oferta (hot spot 2, preço)**
1. O ofertante faz `POST /offers`; o `OfferController` chama `OfferService.createOffer()`.
2. `createOffer()` chama o método interno `publish()`, que pede o preço da oferta a
   `PriceCalculator.offerPrice()`.
3. O `PriceCalculator` monta um `PricingContext` (recurso, momento atual) e chama
   `PricingPolicy.discountFor()`, que é a implementação da instância.
4. Na Floricultura, a `FlowerPricingPolicy` devolve o maior desconto entre a vida em vaso consumida
   e o pós-data comemorativa.
5. O `PriceCalculator` aplica o teto global e garante que o preço nunca suba; o `OfferService`
   grava a oferta.

O mesmo caminho é usado quando uma recomendação de desconto aceita vira oferta
(`OfferService.createFromAcceptedDiscount()`).

**Reprecificar as ofertas abertas (hot spot 2, preço)**
1. O `RepricingScheduler` roda a cada `perishrescue.pricing.repricing-interval-ms` (na
   Floricultura, a cada hora) e chama `OfferService.repriceOpenOffers()`.
2. Para cada oferta aberta, o serviço chama `PriceCalculator.offerPrice()`, que chama de novo a
   `PricingPolicy` da instância.
3. Se o preço novo for menor, a oferta é atualizada. É assim que uma rosa fica mais barata conforme
   a vida em vaso passa, sem ninguém mexer na oferta.

**Reservar (hot spots 3 e 2, regras e preço)**

O beneficiário faz `POST /reservations`; o `ReservationController` chama
`ReservationService.reserve()`, o Template Method do núcleo. A ordem dos passos é fixa:
1. Carrega a oferta e o beneficiário (com o beneficiário travado até o fim da transação).
2. **Hot spot 3:** monta um `RescueContext` e chama `check()` em cada `RescueRule` da instância. As
   violações de todas as regras são juntadas num único erro 422. Na Floricultura, rodam a
   `BunchSizeRule`, a `PickupBeforeClosingRule` e a `BusinessHoursRule`.
3. **Hot spot 2:** chama `PriceCalculator.unitPriceFor()`, que consulta a `PricingPolicy` e congela
   o preço unitário na reserva.
4. Tira as unidades da oferta e as segura no estoque.
5. Cria a reserva com o código e o prazo de retirada, grava e publica o evento de mudança de status.

A instância só decide as regras e o preço; a ordem dos passos, o estoque e o código de retirada são
do núcleo.

**Prever a demanda (hot spot 4 e estratégia de previsão)**
1. O ofertante faz `POST /resources/{id}/demand-forecast`; o serviço chamado é
   `DemandForecastService.predictDemand()`.
2. O serviço pede a janela a `ForecastHorizon.windowFor()`. Na Floricultura, o
   `FlowerForecastHorizon` devolve a janela de agora até o fim da vida em vaso, em dias.
3. Com a janela e o histórico de vendas, monta um `ForecastContext` e chama
   `DemandForecastStrategy.forecast()`. Na Floricultura, a `DailyAverageForecastStrategy` multiplica
   a média diária pelos dias restantes.
4. O serviço grava a previsão.

**Calcular o risco de desperdício (estratégia de risco)**
1. `GET /resources/{id}/waste-risk` chama `WasteRiskService.assess()`; o painel de riscos chama
   `WasteRiskService.findAllForOfferer()`.
2. Com o estoque atual e a última previsão, o serviço chama `RiskCalculator.expectedSurplus()` e
   `RiskCalculator.calculate()`. Na Floricultura, a `SurplusShareRiskCalculator` devolve a fração do
   estoque que deve sobrar.
3. O núcleo compara o risco com o limite (`perishrescue.waste-risk.threshold`) e marca o recurso
   como em risco ou não.

**Recomendar um desconto (estratégia de desconto e hot spot 4)**
1. `POST /resources/{id}/discount-recommendations` chama
   `AiRecommendationService.recommendDiscount()`.
2. O serviço calcula o risco pelo fluxo anterior (`WasteRiskService.assess()`). Se o recurso não
   estiver em risco, recusa com erro 422.
3. Monta um `DiscountContext`, incluindo a janela do `ForecastHorizon`, e chama
   `DiscountRecommendationStrategy.suggest()`. Na Floricultura, a `VaseLifeDiscountStrategy` soma o
   bônus quando falta 1 dia ou menos.
4. O serviço grava a recomendação como pendente, à espera da resposta do ofertante.

**Reavaliar o excedente (estratégia de destino e hot spot 4)**
1. O `RiskReassessmentScheduler` roda a cada `perishrescue.surplus.reassessment-interval-ms` e
   chama `AiRecommendationService.reassessSurplusDestination()`.
2. Para cada recurso com um desconto já aceito, o serviço pede a janela ao `ForecastHorizon` e só
   segue se faltar menos que `perishrescue.surplus.window` para o fim dela (na Floricultura, menos
   de um dia).
3. Recalcula o risco com `WasteRiskService.assess()`. Se o recurso continuar em risco, chama
   `SurplusDestinationStrategy.decide()`. Na Floricultura, a `DonateFirstStrategy`
   responde com mais desconto até 40% e, a partir daí, com doação.
4. O núcleo transforma a decisão numa nova recomendação: desconto adicional, destaque ou doação.

**Recurso (hot spot 1) em todos os fluxos**

O núcleo trata qualquer recurso como `PerishableResource`. Quando o ofertante publica uma oferta sem
prazo, `OfferService.publish()` chama `criticalDeadline()` para usar o prazo do próprio recurso. Na
Floricultura, a resposta é o fechamento no último dia da vida em vaso, sem que o núcleo saiba que se
trata de uma flor.

Os hot spots da instância também usam esses métodos: o `FlowerForecastHorizon` monta a janela até
`criticalDeadline()`, e a `FlowerPricingPolicy` mede a vida consumida entre `lifecycleStart()` (o
dia do corte) e `criticalDeadline()`.

## 4. Histórico da refatoração

| Etapa | O que fez |
|---|---|
| E1 | Divisão em `framework/perishrescue-*` e `instances/foodrescue`; pacotes `br.com.seudominio.perishrescue.*`; `@EnablePerishRescue` |
| E2 | Atores universais: `Establishment` virou `Offerer`, com horário de funcionamento; `Consumer` virou `Beneficiary`, com CPF validado |
| E3 | Hot spot 1: `Product` virou o `PerishableResource` abstrato (herança `JOINED`); `FoodItem` na instância |
| E4 | Máquina de estados de oferta e reserva; `OfferOrder` virou `Reservation`, com código de retirada; `ExpirationMonitor` |
| E5 | Hot spot 2: `PricingPolicy` e `PriceCalculator` (o preço nunca sobe, há um teto, e o preço da reserva fica congelado) |
| E6 | Hot spot 3: cadeia de `RescueRule`, que relata todas as violações juntas |
| E7 | Hot spot 4: `ForecastHorizon` no lugar do horário de fechamento fixo; doação opcional do excedente |
| E8 | Configuração tipada e núcleo sem implementação padrão de hot spot (atendendo à observação do professor sobre a política escondida dentro de outra) |

**Correções feitas no caminho:**
- a cota por CPF é protegida com lock pessimista contra reservas simultâneas;
- reservas seguram o estoque, e uma retirada confirmada vira venda pelo preço congelado;
- os erros do validador ficam isolados por thread;
- violação de integridade devolve HTTP 409, e entidade inexistente, HTTP 404.

**Sobre a precificação:** o professor criticou o `FoodItemPricingPolicy` por guardar outra
`PricingPolicy` dentro dele. A E8 resolveu isso tirando os padrões do núcleo. Agora cada política
calcula o desconto sozinha, com regras separadas e visíveis.

## 5. Instância Floricultura: visão geral

A **FloRescue** resgata flores de corte, plantas em vaso e arranjos antes de murcharem. A
diferença principal para o FoodRescue é a **escala de tempo**: a flor perde valor **por dia desde
o corte**, e não por hora até a loja fechar.

| | Valor |
|---|---|
| Módulo | `instances/florescue` |
| Pacote | `br.com.seudominio.florescue` |
| Rota do recurso | `/flowers` (cadastro, listagem, detalhe e `PATCH /flowers/{id}/inventory`) |
| Porta | 8081 |
| Banco | serviço `florescue-db` no `docker-compose.yml` (porta 5434) |
| Configurações | `florescue.*` (`FloRescueProperties`) |

```
instances/florescue/src/main/java/br/com/seudominio/florescue/
  FloRescueApplication          @SpringBootApplication @EnablePerishRescue
  domain/    FlowerItem, FlowerType
  dtos/      RegisterFlowerItemDTO, FlowerItemDTO
  mappers/   FlowerItemMapper
  rest/      FlowerItemController                (/flowers)
  pricing/   FlowerPricingPolicy, FlowerHolidays
  rescue/    BunchSizeRule, PickupBeforeClosingRule, BusinessHoursRule,
             FloRescueRulesConfiguration
  forecast/  FlowerForecastHorizon, DailyAverageForecastStrategy
  strategy/  SurplusShareRiskCalculator, VaseLifeDiscountStrategy, DonateFirstStrategy
  config/    FloRescueProperties, FloRescueStrategiesConfiguration
resources/
  application.properties
  db/changelog/florescue-master.xml
  db/changelog/florescue/0001-create-flower-item-tables.xml
```

Fora do módulo novo, só mudaram:
- o `pom.xml` raiz (uma linha `<module>`);
- o `docker-compose.yml` (o banco `florescue-db`);
- o `Dockerfile` (uma linha que copia o `pom.xml` da Floricultura, porque o Maven exige o `pom.xml`
  de todos os módulos listados);
- a documentação.

## 6. Hot spots da Floricultura

### 6.1 Recurso: `FlowerItem`

Subclasse de `PerishableResource`, com herança `JOINED`: a tabela `flower_items` guarda só os
campos próprios da flor.

| Campo | Regra |
|---|---|
| `species` | espécie da flor, obrigatória |
| `flowerType` | `CUT_FLOWER` (flor de corte), `POTTED_PLANT` (planta em vaso) ou `ARRANGEMENT` (arranjo) |
| `harvestDate` | data de corte; não pode estar no futuro (`@PastOrPresent`) |
| `vaseLifeDays` | vida em vaso em dias; maior que zero |

- **Início da vida (`lifecycleStart()`):** é o início do dia do corte. No padrão do núcleo, seria
  a data de cadastro.
- **Prazo crítico (`criticalDeadline()`):** é o horário de fechamento da loja no último dia da vida
  em vaso. Se a validade (`expirationDate`) vier antes, vale a validade. A validade nunca estende a
  vida em vaso.

Exemplo: uma rosa cortada em 10/12, com 5 dias de vida em vaso, numa loja que fecha às 18h, tem
prazo crítico em 15/12 às 18h.

### 6.2 Preço: `FlowerPricingPolicy`

A política calcula dois descontos separadamente, em métodos visíveis, e **vale o maior**. Não há
nenhuma política dentro de outra.

| Desconto | Regra |
|---|---|
| Vida em vaso consumida | 20% com metade da vida passada, 40% com 75% e 60% com 90% ou mais |
| Pós-data comemorativa | 50% no dia seguinte a uma data de pico (`FlowerHolidays`) |

- **Por que a fração da vida, e não dias fixos:** uma rosa dura 5 dias e uma planta em vaso dura
  30. Com a fração, cinco dias depois do corte a rosa já está no meio da vida, e a planta mal
  começou.
- **Datas de pico (`FlowerHolidays`):** Dia da Mulher (8/3), Dia das Mães (2º domingo de maio,
  calculado a cada ano), Dia dos Namorados (12/6) e Finados (2/11). No dia seguinte, as lojas ficam
  com o estoque comprado para o pico.
- **Teto global:** o desconto máximo (`perishrescue.pricing.max-discount`) continua sendo aplicado
  pelo `PriceCalculator` do núcleo.

### 6.3 Regras de resgate (`FloRescueRulesConfiguration`)

| Regra | O que faz | Código de erro |
|---|---|---|
| `BunchSizeRule` | Flor de corte só em múltiplos do maço (padrão: 5 hastes). Planta e arranjo são unidades. | `BUNCH_SIZE_REQUIRED` |
| `PickupBeforeClosingRule` | Flor de corte só pode ser reservada até X minutos antes do fechamento (padrão: 60), para a retirada ser no mesmo dia | `TOO_CLOSE_TO_CLOSING` |
| `BusinessHoursRule` | Reserva só no horário de funcionamento da loja | `OUTSIDE_BUSINESS_HOURS` |

O núcleo verifica todas as regras e devolve todas as violações juntas, como erro de validação
(HTTP 422) com sub-erros.

O plano original previa uma "SameDayPickupRule". Na hora da reserva não dá para saber quando a
retirada vai acontecer; o que dá para garantir é que ainda haja tempo de retirar no mesmo dia.
Por isso a regra virou a `PickupBeforeClosingRule`.

### 6.4 Horizonte de previsão: `FlowerForecastHorizon`

A previsão é **dia a dia** (`ChronoUnit.DAYS`), de agora até o prazo crítico, ou seja, até o fim
da vida em vaso. No FoodRescue, é hora a hora até o fechamento da loja.

Consequência na configuração: `perishrescue.surplus.window` é medido na unidade do horizonte. Na
Floricultura, `1` significa "o último dia de vida em vaso"; no FoodRescue, são horas.

## 7. Estratégias da Floricultura

Declaradas em `FloRescueStrategiesConfiguration`.

| Interface | Implementação | Comportamento |
|---|---|---|
| `DemandForecastStrategy` | `DailyAverageForecastStrategy` | Média de unidades vendidas por dia (só dias completos) × dias restantes na janela, limitada ao estoque. A confiança sobe com o histórico: baixa com menos de 7 dias, média de 7 a 27, alta a partir de 28. Sem Gemini. |
| `RiskCalculator` | `SurplusShareRiskCalculator` | Fração do estoque que deve sobrar no fim da vida em vaso. A interface só recebe estoque e previsão, então a conta é a mesma do FoodRescue. |
| `DiscountRecommendationStrategy` | `VaseLifeDiscountStrategy` | Risco × fator (0,6) + bônus de 15 pontos quando falta 1 dia ou menos, com teto de 60%. Sem excedente, sem desconto. |
| `SurplusDestinationStrategy` | `DonateFirstStrategy` | Aumenta o desconto em passos de 10 pontos até 40%. A partir daí, o que sobrar vai para **doação** (hospitais, asilos). |

**Diferença em relação ao FoodRescue no destino do excedente:** o FoodRescue tenta desconto e
depois destaque prioritário. A Floricultura pula o destaque: flor quase murcha não vende melhor por
estar em destaque, mas ainda pode alegrar um quarto de hospital. A ação `DONATE` já existe no
núcleo, que a trata de forma genérica.

## 8. Configuração, banco de dados e execução

### Configurações próprias (`florescue.*`)

| Chave | Padrão | Para quê |
|---|---|---|
| `florescue.rescue.stems-per-bunch` | 5 | hastes por maço |
| `florescue.rescue.pickup-margin-minutes` | 60 | margem antes do fechamento para reservar flor de corte |
| `florescue.recommendation.risk-factor` | 0,6 | parte do risco convertida em desconto |
| `florescue.recommendation.urgency-bonus` | 15 | pontos extras no último dia |
| `florescue.recommendation.max-discount` | 60 | desconto máximo sugerido (%) |
| `florescue.surplus.discount-step` | 10 | passo de desconto na reavaliação |
| `florescue.surplus.donate-from` | 40 | desconto (%) a partir do qual o excedente vai para doação |

O `application.properties` também define:
- as categorias de ofertante: `FLOWER_SHOP`, `GARDEN_CENTER` e `WHOLESALER`;
- o título do Swagger, "FloRescue API";
- a descrição do negócio, "uma floricultura ou atacado de flores";
- a reprecificação a cada hora.

### Banco de dados

- `florescue-master.xml` inclui o master do núcleo e depois o changelog
  `0001-create-flower-item-tables.xml`.
- Tabelas `flower_items` e `flower_items_aud` (auditoria Envers), com checks para `flower_type` e
  `vase_life_days > 0`.

### Como executar

```bash
docker compose up -d florescue-db             # Postgres da Floricultura (porta 5434)
mvn -B install -DskipTests                    # instala os módulos do framework
mvn -f instances/florescue spring-boot:run    # API em http://localhost:8081
# Swagger: http://localhost:8081/swagger-ui.html
```

As duas instâncias rodam lado a lado: o FoodRescue fica na porta 8080, com o banco na 5433.

## 9. Testes e verificação

A Floricultura tem 41 testes, e o projeto inteiro tem **411, todos passando** (`mvn test`).

| Classe | Testes | O que cobre |
|---|---|---|
| `FlowerItemTest` | 5 | início da vida, prazo crítico, validade antes ou depois da vida em vaso |
| `FlowerHolidaysTest` | 3 | Dia das Mães calculado, datas fixas, dia seguinte |
| `FlowerPricingPolicyTest` | 5 | faixas de desconto, planta de vida longa, prazo vencido, pós-data, maior desconto vence |
| `FloRescueRulesTest` | 6 | maços, margem antes do fechamento, horário, parâmetros inválidos |
| `FlowerForecastHorizonTest` | 2 | janela em dias até o fim da vida em vaso; janela encerrada |
| `DailyAverageForecastStrategyTest` | 5 | média × dias, limite do estoque, vendas de hoje ignoradas, confiança, sem histórico |
| `FloRescueStrategiesTest` | 6 | risco, desconto sugerido, passos até a doação |
| `FloRescueApplicationTest` | 3 | o contexto sobe em H2; a instância declara todos os hot spots; `FlowerItem` mapeado e `FoodItem` não |
| `FlowerItemControllerIntegrationTest` | 4 | cadastro e listagem, corte no futuro, campos inválidos, 401 sem token e 403 para beneficiário |
| `FloRescueReservationFlowIntegrationTest` | 2 | fluxo ponta a ponta: preço de 60% no fim da vida, maço recusado e aceito, estoque retido, retirada confirmada; planta reservada por unidade |

- **Horário nos testes de integração:** a loja fica aberta o dia todo e a margem antes do
  fechamento é zero, para as regras de horário não dependerem da hora em que o build roda.
- **Liquibase:** os testes usam H2 com o Liquibase desligado, como no FoodRescue. Para validar os
  changelogs, a aplicação foi iniciada uma vez em H2 no modo PostgreSQL, com o Liquibase ligado e
  `ddl-auto=validate`. Os 27 changesets rodaram, incluindo os dois da Floricultura, e o Hibernate
  aceitou o esquema.
- **Ainda não testado contra um Postgres real**, porque o Docker não estava disponível (ver
  pendências).

## 10. FoodRescue × Floricultura

| Ponto de variação | FoodRescue | Floricultura |
|---|---|---|
| Recurso | `FoodItem`: alergênicos, armazenamento, sacola-surpresa | `FlowerItem`: espécie, tipo, data de corte, vida em vaso |
| Prazo crítico | fechamento de hoje (ou a validade) | fechamento no último dia da vida em vaso (ou a validade) |
| Início da vida | data de cadastro (padrão) | dia do corte |
| Preço | 75% na sacola-surpresa; 30% a 4h e 70% a 1h do fechamento | 20%, 40% e 60% pela vida consumida; 50% no dia seguinte a datas de pico; vale o maior |
| Regras de resgate | 3 unidades por CPF por dia; reserva no horário | maços de 5 hastes; flor de corte até 1h antes do fechamento; reserva no horário |
| Horizonte | hora a hora até o fechamento | dia a dia até o fim da vida em vaso |
| Previsão | média por dia da semana e hora, ou Gemini | média diária × dias restantes |
| Risco | fração do estoque que deve sobrar | a mesma fração |
| Desconto recomendado | risco × fator + bônus nas últimas horas | risco × fator + bônus no último dia |
| Destino do excedente | desconto em passos, depois destaque (doação opcional) | desconto em passos até 40%, depois doação, sem destaque |
| Categorias | padaria, restaurante, mercado, lanchonete | floricultura, garden center, atacado de flores |

## 11. Pendências e próximos passos

**API**
- **Postgres real:** rodar a Floricultura contra o banco de verdade (`docker compose up -d
  florescue-db` e `mvn -f instances/florescue spring-boot:run`).
- **Estoque sem `@Version`:** `PerishableResource` ainda não tem controle de versão, então duas
  vendas no balcão ao mesmo tempo podem perder uma atualização de estoque.
- **`seed.sh`:** ainda usa o esquema da Fase 1 e falha no banco atual.
- **Dockerfile:** só empacota o FoodRescue; a Floricultura roda via Maven.
- **Fórmula de risco:** a `SurplusShareRiskCalculator` repete a do FoodRescue. Mudar isso exigiria
  a interface do núcleo receber o recurso.
- **Validação do professor:** a decisão da E8 (núcleo sem padrões) ainda não foi validada por ele.

**Frontend (`foodrescue-web`)**
- **Etapa 0, concluída (PR #30):** o frontend fala com a API do framework (ofertantes,
  beneficiários com CPF, `/food-items`, ofertas com os status novos, reservas com código de
  retirada e a tela de reservas recebidas).
- **Etapa 1, configuração por instância:** paleta, nome, textos, rota e formulário do recurso
  passam a vir de uma configuração escolhida por `NEXT_PUBLIC_INSTANCE`.
- **Etapa 2, instância Floricultura:** paleta rosa-orquídea e verde-folha, formulário da flor,
  chip de vida em vaso e textos em dias.
