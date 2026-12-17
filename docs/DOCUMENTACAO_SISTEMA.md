# Documentação do Sistema — PerishRescue (framework) e FoodRescue (instância)

> Estado documentado: branch `refactor/e1-estrutura-frmework` (após as etapas E1–E7 da
> refatoração). Esta documentação descreve o **código como ele está hoje**. Quando um
> documento antigo da raiz (`DOCUMENTATION.md`, `DIAGRAMA_CLASSES.md`) divergir, vale o que
> está aqui e nos diagramas de `docs/uml/`.

## Sumário

1. [Visão geral](#1-visão-geral)
2. [Arquitetura em módulos](#2-arquitetura-em-módulos)
3. [Como a instância se pluga ao framework](#3-como-a-instância-se-pluga-ao-framework)
4. [Modelo de domínio (diagrama de classes)](#4-modelo-de-domínio-diagrama-de-classes)
5. [Hot spots e frozen spots](#5-hot-spots-e-frozen-spots)
6. [Ciclo de vida: oferta e reserva](#6-ciclo-de-vida-oferta-e-reserva)
7. [Fluxos de negócio](#7-fluxos-de-negócio)
8. [Eventos de domínio e agendadores](#8-eventos-de-domínio-e-agendadores)
9. [Camadas: persistência, serviços, validação](#9-camadas-persistência-serviços-validação)
10. [API REST, segurança e erros](#10-api-rest-segurança-e-erros)
11. [Configuração](#11-configuração)
12. [Banco de dados e auditoria](#12-banco-de-dados-e-auditoria)
13. [Como executar e testar](#13-como-executar-e-testar)
14. [Como criar uma nova instância](#14-como-criar-uma-nova-instância)
15. [Mapa dos diagramas UML](#15-mapa-dos-diagramas-uml)

---

## 1. Visão geral

O sistema reduz o desperdício de itens perecíveis. Um **estabelecimento** (`Offerer`:
padaria, restaurante, mercado…) cadastra seus itens e estoque; o sistema **prevê a demanda**,
**identifica risco de desperdício**, **recomenda descontos** e **publica ofertas**. Um
**beneficiário** (`Beneficiary`, identificado por CPF) **reserva** unidades de uma oferta e as
**retira** presencialmente com um código; o estabelecimento confirma a retirada.

O código foi reestruturado em duas partes:

- **PerishRescue** — o *framework* (kernel): tudo que independe do tipo de item perecível.
- **FoodRescue** — a primeira *instância*: o item concreto é `FoodItem` (alimento) e as
  regras de preço/resgate são de comida.

A mesma base poderia servir a outro domínio (medicamentos, flores…) criando outra instância,
sem alterar o kernel (ver [§14](#14-como-criar-uma-nova-instância)).

**Stack:** Java 21 (CI usa JDK 21), Spring Boot (Web, Security, Data JPA, Scheduling),
Hibernate + Envers (auditoria), PostgreSQL 16, Liquibase, JWT (jjwt), BCrypt, springdoc
(Swagger UI), Gemini (IA opcional para previsão), Maven multi-módulo, Docker Compose.

## 2. Arquitetura em módulos

```
pom.xml                          (agregador Maven)
framework/                       o kernel PerishRescue
  perishrescue-core              value objects, tempo, i18n, framework de validação
  perishrescue-domain            entidades JPA, enums, DTOs, mappers, builders, ciclo de vida
  perishrescue-persistence       repositórios Spring Data + changelogs Liquibase do kernel
  perishrescue-business          serviços, hot spots, estratégias, eventos, agendadores, validadores
  perishrescue-rest              controllers, segurança JWT, tratamento de erros, @EnablePerishRescue
instances/
  foodrescue                     instância 1: aplicação executável com FoodItem e políticas de comida
  florescue                      instância 2: aplicação executável com FlowerItem e políticas de floricultura
  pharmarescue                   instância 3: aplicação executável com MedicineItem e políticas de farmácia
```

Direção das dependências (um módulo nunca depende de um que está acima na lista):

```mermaid
flowchart LR
    foodrescue --> rest --> business --> persistence --> domain --> core
    florescue --> rest
    pharmarescue --> rest
```

| Módulo | Conteúdo principal |
|---|---|
| `perishrescue-core` | `Money`, `Percentage`, `TimeProvider`/`SystemTimeProvider`, `MessageUtils`, `Validator<T>`, `AbstractValidator<T>`, `BusinessOperation`, `ValidationError`, `ValidationException` |
| `perishrescue-domain` | `AbstractEntity`, `Offerer`, `Beneficiary`, `PerishableResource`, `Offer`, `Reservation`, `Sale`, `DemandForecast`, `AiRecommendation`; enums; DTOs; mappers; builders; `LifecycleState`/`LifecycleStateMachine`; exceções de domínio |
| `perishrescue-persistence` | `GenericRepository<T>` e um repositório por agregado; changelogs `0001`–`0011` |
| `perishrescue-business` | `GenericService<E,D>` e serviços por agregado; `PriceCalculator`; regras de resgate; previsão; risco; estratégias de desconto/destino (só as interfaces); eventos; agendadores; validadores; `PerishRescueProperties` |
| `perishrescue-rest` | Controllers, `ApiResponse`/`ApiError`, `RestExceptionHandler`, `SecurityConfig`, JWT, `OpenApiConfig`, `EnablePerishRescue` |
| `foodrescue` | `FoodRescueApplication`, `FoodItem`, implementação de **todos** os hot spots (`FoodItemPricingPolicy`, `FoodRescueRulesConfiguration` + regras, `FoodItemForecastHorizon`, estratégias de previsão/risco/desconto/destino em `FoodRescueStrategiesConfiguration`, cliente Gemini), `FoodRescueProperties`, `FoodItemController`, changelog próprio, `application.properties` |
| `florescue` | `FloRescueApplication`, `FlowerItem`, implementação de todos os hot spots (`FlowerPricingPolicy`, `FloRescueRulesConfiguration` + regras, `FlowerForecastHorizon`, estratégias em `FloRescueStrategiesConfiguration`), `FloRescueProperties`, `FlowerItemController`, changelog próprio, `application.properties` (porta 8081) |
| `pharmarescue` | `PharmaRescueApplication`, `MedicineItem`, implementação de todos os hot spots (`MedicinePricingPolicy`, `PharmaRescueRulesConfiguration` + regras, `MedicineForecastHorizon`, estratégias em `PharmaRescueStrategiesConfiguration`), `PharmaRescueProperties`, `MedicineItemController`, changelog próprio, `application.properties` (porta 8082) |

Regra: código do framework **nunca** importa de `instances/`.

## 3. Como a instância se pluga ao framework

A classe principal da instância:

```java
@SpringBootApplication
@EnablePerishRescue
public class FoodRescueApplication {
    public static void main(String[] args) {
        Locale.setDefault(Locale.US);   // mantém mensagens do bean validation em inglês
        SpringApplication.run(FoodRescueApplication.class, args);
    }
}
```

`@EnablePerishRescue` importa `PerishRescueConfiguration`, que:

```java
@Configuration(proxyBeanMethods = false)
@AutoConfigurationPackage(basePackages = "br.com.seudominio.perishrescue")
@ComponentScan("br.com.seudominio.perishrescue" /* excluindo auto-configurações */)
@EnableScheduling
public class PerishRescueConfiguration { ... }
```

- faz *component scan* do pacote do framework;
- registra o pacote como *auto-configuration package*, de modo que o Spring Boot encontre as
  entidades e repositórios do framework **além** dos da instância (por isso **não** se usa
  `@EntityScan`/`@EnableJpaRepositories` na instância: eles *substituem* os pacotes);
- liga o `@Scheduled`.

### Hot spots sem implementação padrão

O framework **não traz implementação padrão de nenhum hot spot**: `PricingPolicy`,
`RescueRule`, `ForecastHorizon`, `DemandForecastStrategy`, `RiskCalculator`,
`DiscountRecommendationStrategy` e `SurplusDestinationStrategy` são interfaces que **cada
instância implementa** e declara como bean. Se faltar alguma (exceto `RescueRule`, que é uma
lista e pode ficar vazia), a aplicação não sobe e o Spring indica qual bean falta.

Os únicos padrões do kernel são de **infraestrutura**: o relógio (`TimeProvider` →
`SystemTimeProvider`) e o publicador de eventos (`DomainEventPublisher` →
`InProcessDomainEventPublisher`). Eles ficam em `PerishRescueDefaultsAutoConfiguration`
(registrada em `META-INF/spring/...AutoConfiguration.imports` e excluída do scan do kernel)
com `@ConditionalOnMissingBean`; como auto-configurações são avaliadas depois dos beans da
instância, ela troca um desses padrões apenas declarando seu próprio bean:

```java
@Bean
@ConditionalOnMissingBean(TimeProvider.class)
public TimeProvider systemTimeProvider() {
    return new SystemTimeProvider();
}
```

Na FoodRescue, as estratégias são declaradas em `FoodRescueStrategiesConfiguration` e
configuradas por `FoodRescueProperties` (`foodrescue.*`); as configurações do kernel ficam em
`PerishRescueProperties` (`perishrescue.*`).

## 4. Modelo de domínio (diagrama de classes)

Os diagramas oficiais do estado atual estão em `docs/uml/` (PlantUML + PNG/SVG, UML 2.5; ver
[§15](#15-mapa-dos-diagramas-uml)). O diagrama abaixo resume a vista **V1** em Mermaid.

> **Atenção:** `DIAGRAMA_CLASSES.md`, `diagrama_classes*.png` na raiz descrevem o modelo
> **anterior** à refatoração (`Establishment`, `Consumer`, `Product`, `OfferOrder`) e ficam
> só como histórico.

![V1 — Modelo de domínio](uml/v1-dominio.png)

```mermaid
classDiagram
    direction LR
    class AbstractEntity {
        <<abstract>>
        creationDate
        modificationDate
        active
        +getId()* Long
    }
    class Offerer { name; cnpj; address; category; openingTime; closingTime; email; passwordHash }
    class Beneficiary { name; document(CPF); email; passwordHash }
    class PerishableResource {
        <<abstract>>
        name; category
        originalPrice : Money
        currentPrice : Money
        stockQuantity; expirationDate; photoUrl
        +criticalDeadline(now)* LocalDateTime
        +lifecycleStart() LocalDateTime
    }
    class FoodItem {
        allergens : Set~Allergen~
        storageTemperature
        surpriseBag
        +criticalDeadline(now) LocalDateTime
    }
    class Offer {
        discountedPrice; availableQuantity; expiresAt
        status : OfferStatus; priority; version
        +takeUnits(n); +returnUnits(n); +markAsPriority(); +transitionTo(s)
    }
    class Reservation {
        quantity; unitPrice; pickupDeadline; pickupCode
        rescuedAt; status : ReservationStatus
        +transitionTo(s)
    }
    class Sale { quantity; unitPrice; soldAt }
    class DemandForecast { predictedQuantity; stockQuantity; confidence; sampleSize; source; rationale; calculatedAt; forecastUntil }
    class AiRecommendation { type; suggestedPercentage; status; previousRecommendationId; respondedAt }

    AbstractEntity <|-- Offerer
    AbstractEntity <|-- Beneficiary
    AbstractEntity <|-- PerishableResource
    AbstractEntity <|-- Offer
    AbstractEntity <|-- Reservation
    AbstractEntity <|-- Sale
    AbstractEntity <|-- DemandForecast
    AbstractEntity <|-- AiRecommendation
    PerishableResource <|-- FoodItem

    PerishableResource "0..*" --> "1" Offerer
    Offer "0..*" --> "1" PerishableResource
    Reservation "0..*" --> "1" Offer
    Reservation "0..*" --> "1" Beneficiary
    Sale "0..*" --> "1" PerishableResource
    DemandForecast "0..*" --> "1" PerishableResource
    AiRecommendation "0..*" --> "1" PerishableResource
```

### 4.1 `AbstractEntity`

Toda entidade a estende. Fornece `creationDate`/`modificationDate` (via `@PrePersist`/
`@PreUpdate`), a flag `active` (**exclusão lógica**), e `equals`/`hashCode` por `getId()`.
O `id` é declarado em cada entidade (cada uma tem sua sequence). Todas são `@Audited`
(Envers).

### 4.2 Entidades

| Entidade | Papel | Observações |
|---|---|---|
| `Offerer` | Estabelecimento | CNPJ único e com dígito verificador; `category` texto livre (restrita por `perishrescue.offerer.categories`); `openingTime < closingTime` |
| `Beneficiary` | Quem reserva/retira | CPF em `document`, único e validado; senha em BCrypt |
| `PerishableResource` | **Abstrata**; item perecível | Herança `JOINED`, tabela `resources`. Atributo `stockQuantity`, `originalPrice`, `currentPrice`. Método abstrato `criticalDeadline(now)` = fim da vida útil do item |
| `FoodItem` | Subclasse da instância | Alérgenos, temperatura de armazenamento, *surprise bag* (sacola surpresa) |
| `Offer` | Oferta pública de um recurso | `@Version` (concorrência otimista), `priority`, `status` (máquina de estados) |
| `Reservation` | Reserva de unidades por um beneficiário | Preço unitário **congelado**, `pickupCode`, `pickupDeadline` |
| `Sale` | Venda registrada | Também criada automaticamente quando uma reserva é retirada |
| `DemandForecast` | Previsão de demanda | `source` indica o algoritmo (`weekday-hourly-average`, `daily-average`, `gemini:<modelo>`) |
| `AiRecommendation` | Recomendação ao estabelecimento | Tipos: `DISCOUNT`, `SURPLUS_DESTINATION`, `DONATION`; encadeada por `previousRecommendationId` |

### 4.3 Value objects (`core`)

`Money` (valor em `BigDecimal`; `add`, `subtract`, `isGreaterThan`, `applyDiscount(Percentage)`)
e `Percentage` (0–100; `asFraction()`). São persistidos por conversores JPA
(`MoneyConverter`, `PercentageConverter`).

### 4.4 Enums

`OfferStatus` (`AVAILABLE`, `SOLD_OUT`, `EXPIRED`, `WITHDRAWN`), `ReservationStatus`
(`RESERVED`, `RESCUED`, `EXPIRED`, `CANCELLED`), `ForecastConfidence` (`LOW/MEDIUM/HIGH`),
`RecommendationType`, `RecommendationStatus` (`PENDING`, `ACCEPTED`, `ADJUSTED`, `REFUSED`,
`EXPIRED`), `RecommendationDecision` (`ACCEPT`, `ADJUST`, `REFUSE`), `IndicatorPeriod`
(`DAY`, `WEEK`, `MONTH`, `CUSTOM`).

### 4.5 Builders, DTOs, mappers

- **Builders** (`domain.builders`) são montadores fluentes **sem validação**; só chamam
  setters (defaults simples ficam no `build()`).
- **DTOs** são `record`s com anotações de bean validation. Segredos nunca saem: o mapper
  zera `password` no `toDto`.
- **Mappers** (`DTOMapper<E,D>`) são `@Component` escritos à mão (sem MapStruct).
  `ResourceTypeMapper<R,Q,D>` é o ponto de extensão do hot spot 1.
- As **entidades são JavaBeans simples**: não validam a si mesmas; a validação fica nos
  `BusinessValidator` (§9.3).

## 5. Hot spots e frozen spots

O framework separa o que é **fixo** (*frozen spots*) do que a instância **personaliza**
(*hot spots*).

| Frozen spots (kernel, não muda) | Hot spots (instância personaliza) |
|---|---|
| Atores `Offerer`/`Beneficiary` | **1.** Recurso perecível (`PerishableResource`) |
| Máquinas de estado de `Offer` e `Reservation` | **2.** Precificação (`PricingPolicy`) |
| Fluxo de reserva (`ReservationService.reserve`) | **3.** Regras de resgate (`RescueRule`) |
| Eventos de domínio | **4.** Horizonte de previsão (`ForecastHorizon`) + estratégias |

### 5.1 Hot spot 1 — o recurso perecível

Para adicionar um tipo de item, a instância cria (referência: `FoodItem`):

1. **Entidade** `extends PerishableResource`, com tabela própria e `criticalDeadline(now)`:

```java
@Entity @Audited @Table(name = "food_items")
public class FoodItem extends PerishableResource {
    ...
    @Override
    public LocalDateTime criticalDeadline(LocalDateTime now) {
        LocalDateTime closing = now.toLocalDate().atTime(getOfferer().getClosingTime());
        if (getExpirationDate() == null) return closing;
        LocalDateTime endOfExpirationDate = getExpirationDate().atTime(LocalTime.MAX);
        return endOfExpirationDate.isBefore(closing) ? endOfExpirationDate : closing;
    }
}
```

   ou seja: o fim da vida útil de um alimento é o **menor** entre o horário de fechamento do
   estabelecimento hoje e o fim do dia de validade.
2. **DTOs** de cadastro e resposta (`RegisterFoodItemDTO`, `FoodItemDTO`).
3. **Mapper** `@Component` implementando `ResourceTypeMapper<R,Q,D>`.
4. **Controller** que só chama `super(...)` — cadastro, listagem, busca e estoque são herdados
   de `AbstractResourceController<R,Q,D>`:

```java
@RestController
@RequestMapping("/food-items")
public class FoodItemController
        extends AbstractResourceController<FoodItem, RegisterFoodItemDTO, FoodItemDTO> {
    public FoodItemController(ResourceService resourceService, FoodItemMapper mapper) {
        super(resourceService, mapper);
    }
}
```
5. **Changelog Liquibase** da subclasse e da tabela `_aud`.

![V2a — Hot spot 1](uml/v2a-hot-spot-1-recurso.png)

### 5.2 Hot spot 2 — precificação

```java
public interface PricingPolicy {
    Percentage discountFor(PricingContext context);   // desconto % (contexto: recurso, beneficiário?, agora)
}
```

O `PriceCalculator` (congelado) aplica a política com regras do kernel:

```java
public Money offerPrice(PerishableResource r, Money askingPrice, LocalDateTime now) {
    return lowest(askingPrice, policyPrice(new PricingContext(r, null, now)));
}
public Money unitPriceFor(Offer offer, Beneficiary b, LocalDateTime now) {
    return lowest(offer.getDiscountedPrice(), policyPrice(new PricingContext(offer.getResource(), b, now)));
}
private Money policyPrice(PricingContext ctx) {
    Percentage d = pricingPolicy.discountFor(ctx);
    BigDecimal capped = d == null ? ZERO : d.value().min(maxDiscount);   // teto: perishrescue.pricing.max-discount (90)
    return ctx.resource().getOriginalPrice().applyDiscount(Percentage.of(capped));
}
```

Regras do kernel: o desconto da política é limitado a `max-discount`; vale **o menor
preço** entre a política e o preço pedido; e o repricing **nunca aumenta** um preço.

- **Framework:** nenhuma política padrão; a instância é obrigada a declarar a sua.
- **FoodRescue** (`FoodItemPricingPolicy`): sacola surpresa = **75%**; demais itens =
  **30%** quando faltam ≤ 4 h para o prazo crítico (o fechamento, ou a validade se vier antes)
  e **70%** quando faltam ≤ 1 h. A política calcula tudo sozinha, sem delegar a outra política:

```java
public Percentage discountFor(PricingContext context) {
    if (Hibernate.unproxy(context.resource()) instanceof FoodItem item && item.isSurpriseBag()) {
        return SURPRISE_BAG_DISCOUNT;                                   // 75%
    }
    Duration remaining = Duration.between(context.now(), context.resource().criticalDeadline(context.now()));
    if (remaining.compareTo(LAST_HOUR) <= 0)  return LAST_HOUR_DISCOUNT;  // 70%
    if (remaining.compareTo(LAST_HOURS) <= 0) return LAST_HOURS_DISCOUNT; // 30%
    return NO_DISCOUNT;
}
```

### 5.3 Hot spot 3 — regras de resgate

```java
public interface RescueRule {
    Optional<ValidationError> check(RescueContext context);  // vazio = permitido
}
// RescueContext(offer, beneficiary, quantity, now, attributes, history)
```

**Todo bean `RescueRule` é verificado** em cada reserva e **todas as violações são reunidas**
em uma única resposta 422. O kernel não traz regras prontas: a FoodRescue implementa as suas,
`QuotaPerBeneficiaryRule` (unidades por beneficiário por dia) e `PickupWindowRule` (horário
de funcionamento), e as liga em `FoodRescueRulesConfiguration`:

```java
@Bean public RescueRule dailyQuotaPerCpf()          { return new QuotaPerBeneficiaryRule(3); }
@Bean public RescueRule pickupWithinBusinessHours() { return new PickupWindowRule(); }
```

As invariantes do próprio kernel (oferta disponível, não expirada, unidades suficientes) **não**
são regras: sempre se aplicam.

### 5.4 Hot spot 4 — horizonte de previsão e estratégias

```java
public interface ForecastHorizon {
    ForecastWindow windowFor(PerishableResource resource, LocalDateTime now);
}
```

Sem padrão no framework. Na FoodRescue, `FoodItemForecastHorizon` → janela de *agora* até o
fechamento do estabelecimento hoje, em horas. A janela (`ForecastWindow`) é usada pela
previsão, pela recomendação de desconto e pela reavaliação do excedente.

Estratégias plugáveis relacionadas (interfaces no framework, implementações na FoodRescue,
declaradas em `FoodRescueStrategiesConfiguration`):

| Interface | Implementação na FoodRescue | Observação |
|---|---|---|
| `DemandForecastStrategy` | `GeminiDemandForecastStrategy` com `HistoricalAverageForecastStrategy` de reserva (só a histórica com `foodrescue.forecast.provider=historical`) | Gemini sempre calcula a média histórica primeiro e **cai para ela** se a IA não estiver configurada, falhar ou a janela já tiver acabado |
| `RiskCalculator` | `SurplusRatioRiskCalculator` | risco = (estoque − previsto) / estoque × 100 |
| `DiscountRecommendationStrategy` | `RiskWeightedDiscountStrategy` | desconto sugerido (§7.5) |
| `SurplusDestinationStrategy` | `DiscountThenPriorityStrategy` | próximo passo para excedente persistente (§7.6) |
| `OfferRankingPolicy` | — | ordenação das ofertas |

![V2b — Hot spots 2 e 3](uml/v2b-hot-spots-2-3-preco-resgate.png)

![V2c — Hot spot 4, estratégias e eventos](uml/v2c-hot-spot-4-previsao-estrategias-eventos.png)

## 6. Ciclo de vida: oferta e reserva

A máquina de estados é **congelada** no kernel. Os enums implementam
`LifecycleState<S>` e a entidade só muda de estado via `transitionTo(...)`, que delega a
`LifecycleStateMachine.transition(...)` (lança `BusinessRuleViolationException` → HTTP 422 se
a transição for ilegal).

```java
public enum OfferStatus implements LifecycleState<OfferStatus> {
    AVAILABLE, SOLD_OUT, EXPIRED, WITHDRAWN;
    private Set<OfferStatus> next() {
        return switch (this) {
            case AVAILABLE -> EnumSet.of(SOLD_OUT, EXPIRED, WITHDRAWN);
            case SOLD_OUT  -> EnumSet.of(AVAILABLE, EXPIRED, WITHDRAWN);
            case EXPIRED, WITHDRAWN -> EnumSet.noneOf(OfferStatus.class);
        };
    }
}
```

```mermaid
stateDiagram-v2
    direction LR
    state "Oferta" as O {
        [*] --> AVAILABLE
        AVAILABLE --> SOLD_OUT: unidades zeradas
        SOLD_OUT --> AVAILABLE: unidades devolvidas
        AVAILABLE --> EXPIRED: prazo vencido
        SOLD_OUT --> EXPIRED: prazo vencido
        AVAILABLE --> WITHDRAWN: fechada / substituída / sem estoque
        SOLD_OUT --> WITHDRAWN: idem
    }
```

```mermaid
stateDiagram-v2
    direction LR
    [*] --> RESERVED
    RESERVED --> RESCUED: estabelecimento confirma retirada (código)
    RESERVED --> CANCELLED: beneficiário cancela
    RESERVED --> EXPIRED: janela de retirada vencida
```

`ReservationStatus`: só `RESERVED` pode mudar; todos os demais são terminais.
`CANCELLED` e `EXPIRED` **devolvem as unidades** à oferta e ao estoque.

`Offer.takeUnits(n)` e `returnUnits(n)` mantêm a consistência entre quantidade e status
(zerou → `SOLD_OUT`; devolveu em `SOLD_OUT` → `AVAILABLE`); `returnUnits` não faz nada se a
oferta já não estiver aberta.

## 7. Fluxos de negócio

### 7.1 Cadastro e autenticação

- `POST /offerers` e `POST /beneficiaries` são públicos. A senha é guardada com **BCrypt**.
  Validações: CNPJ/CPF com dígito verificador e únicos, e-mail único, categoria permitida,
  horário de abertura anterior ao de fechamento.
- `POST /offerers/login` e `POST /beneficiaries/login` devolvem um **JWT** (HS256) com
  `sub = id` e claim `role` (`OFFERER` ou `BENEFICIARY`), validade padrão de 1 h.

### 7.2 Cadastro de itens e estoque

`POST /food-items` (estabelecimento) → `ResourceService.register`: associa o `Offerer`,
define `currentPrice = originalPrice` se ausente e valida. `PATCH /food-items/{id}/inventory`
altera estoque e/ou validade; a resposta indica se a validade informada já passou
(`expirationDateInPast`). Se o estoque chega a 0, publica `ResourceStockDepletedEvent`.

### 7.3 Venda no balcão

`POST /sales` → `SaleService.registerSale`: **abate o estoque** (`deductStock`, falha com 422
se insuficiente), usa o preço informado ou o `currentPrice`, e grava a `Sale`. Alimenta o
histórico de demanda e os indicadores.

### 7.4 Previsão de demanda e risco de desperdício

`POST /resources/{id}/demand-forecast` → `DemandForecastService.predictDemand`:

1. busca as vendas das últimas `perishrescue.forecast.lookback-weeks` (4) semanas até o início de hoje;
2. se houver menos de `perishrescue.forecast.min-sales` (5) vendas → 422 ("insufficient sales history");
3. obtém a janela do `ForecastHorizon`; monta o `ForecastContext`;
4. chama a `DemandForecastStrategy` e persiste o `DemandForecast`.

A média histórica (`weekday-hourly-average`, janela no mesmo dia) soma as unidades vendidas na
**mesma faixa horária** em dias da **mesma semana** e divide pelo número de dias observados;
a confiança sobe com o nº de dias comparáveis (≥2 média, ≥4 alta). Para janelas de vários
dias (`daily-average`) usa média diária × dias restantes. O resultado nunca excede o estoque.

`GET /waste-risks` e `GET /resources/{id}/waste-risk` → `WasteRiskService`:

```java
int surplus = riskCalculator.expectedSurplus(stock, predicted);
Percentage risk = riskCalculator.calculate(stock, predicted);   // surplus / stock * 100
boolean atRisk = risk.value().compareTo(threshold.value()) > 0; // perishrescue.waste-risk.threshold (70)
```

A lista vem ordenada do maior risco para o menor, com filtro opcional de "somente em risco".

### 7.5 Recomendação de desconto (IA)

`POST /resources/{id}/discount-recommendations` → `AiRecommendationService.recommendDiscount`:
exige que o item esteja **em risco**, que não exista outra recomendação `PENDING` válida
(recomendações expiram após `perishrescue.recommendation.ttl-hours` = 24 h) e usa a
`RiskWeightedDiscountStrategy`:

```java
BigDecimal suggested = risco% * riskFactor(0.6);
if (urgente) suggested += urgencyBonus(15);          // restam ≤ 4 h, ou validade em ≤ 1 dia
return min(suggested, maxDiscount(60));              // sem excedente => 0
```

O estabelecimento responde com `PATCH /discount-recommendations/{id}`:

| Decisão | Efeito |
|---|---|
| `ACCEPT` | status `ACCEPTED`; aplica o % sugerido ao `currentPrice` (sobre o preço original) |
| `ADJUST` | status `ADJUSTED`; exige `adjustedPercentage`; aplica o % ajustado |
| `REFUSE` | status `REFUSED`; nada é aplicado |

Ao responder, publica `DiscountRecommendationRespondedEvent`; o `DiscountAcceptedListener`
(após o *commit*) reage conforme o tipo (ver §8).

### 7.6 Excedente persistente (reavaliação)

O `RiskReassessmentScheduler` (a cada 15 min) chama `reassessSurplusDestination()`. Para cada
cadeia de recomendações do dia, perto do fim da janela (`perishrescue.surplus.window` = 3 h), sem
recomendação pendente, com estoque, após o *cooldown* (60 min) e ainda em risco, a
`DiscountThenPriorityStrategy` decide o próximo passo:

```java
BigDecimal headroom = maxDiscount.subtract(currentDiscount);          // teto foodrescue.recommendation.max-discount (60)
if (headroom.signum() <= 0) {                                         // desconto esgotado
    boolean alreadyPrioritized = previousType == SURPLUS_DESTINATION;
    return donateWhenExhausted && alreadyPrioritized ? donate() : prioritize();
}
return additionalDiscount(min(current + step(10), maxDiscount));      // +10 p.p.
```

Ou seja: **desconto adicional → destacar como oferta prioritária → (opcional) doar**
(`foodrescue.surplus.donate-when-exhausted`). Cada passo vira uma nova `AiRecommendation` ligada à
anterior por `previousRecommendationId`; `GET /resources/{id}/recommendation-chain` lista a
cadeia do dia.

### 7.7 Ofertas

- `POST /offers`: cria oferta de um recurso do estabelecimento. Só **uma oferta aberta** por
  recurso; preço pedido padrão = `currentPrice`; quantidade padrão = estoque; prazo padrão =
  `criticalDeadline(now)`. O preço pedido é validado (≤ preço original) **antes** de a
  política de preço poder rebaixá-lo.
- `PATCH /offers/{id}/priority`: marca como prioritária. `PATCH /offers/{id}/close`: encerra
  (`WITHDRAWN`).
- `GET /offers/available` (beneficiário): ofertas disponíveis, ordenadas por
  **prioridade primeiro**, depois **prazo mais próximo**, depois id (`OfferRankingPolicy`).
- O `RepricingScheduler` reavalia o preço das ofertas abertas (a cada 5 min) e só **reduz**.

### 7.8 Reserva e retirada — o *Template Method*

`ReservationService.reserve` é o fluxo central do framework: passos e ordem são fixos; dois
deles chamam hot spots.

```java
public ReservationDTO reserve(Long offerId, Long beneficiaryId, int quantity, Map<String,Object> attributes) {
    LocalDateTime now = timeProvider.now();

    // 1. carrega participantes; o beneficiário fica travado até o commit (SELECT ... FOR UPDATE)
    Beneficiary beneficiary = beneficiaryRepository.findByIdForUpdate(beneficiaryId).orElseThrow(...);
    Offer offer = offerRepository.findById(offerId).orElseThrow(...);

    // 2. HOT SPOT 3: todas as RescueRule, violações agregadas
    checkRescueRules(new RescueContext(offer, beneficiary, quantity, now, attributes, reservationHistory));

    // 3. HOT SPOT 2: preço unitário para este beneficiário, congelado na reserva
    var unitPrice = priceCalculator.unitPriceFor(offer, beneficiary, now);

    // 4. retira as unidades da oferta (@Version) e as segura no estoque
    Offer reserved = offerService.decreaseQuantity(offerId, quantity);
    resourceService.holdUnits(reserved.getResource(), quantity);

    // 5. cria a reserva com código de retirada e prazo
    LocalDateTime pickupDeadline = earliest(now.plus(pickupTolerance), reserved.getExpiresAt());
    ... pickupCode(newPickupCode()) ...   // 6 caracteres, alfabeto sem I/O/0/1

    // 6. anuncia
    eventPublisher.publish(new ReservationStatusChangedEvent(saved.getId(), offerId, beneficiaryId, null, RESERVED));
}
```

Pontos importantes:

- **Concorrência:** o *lock* pessimista no beneficiário serializa reservas simultâneas do
  mesmo CPF (a cota diária enxerga as anteriores); o `@Version` da oferta evita vender mais
  unidades do que existem (conflito → 409).
- **Estoque reservado:** as unidades saem do estoque na reserva, para que uma venda no
  balcão não as venda de novo.
- **Prazo de retirada:** `min(agora + 120 min, expiresAt da oferta)`
  (`perishrescue.reservation.pickup-tolerance-minutes`).
- **Retirada** — `POST /reservations/{id}/pickup` (estabelecimento): exige status
  `RESERVED`, código igual (sem diferenciar maiúsculas) e janela não vencida; então marca
  `RESCUED`, grava `rescuedAt` e **registra uma `Sale`** ao preço congelado, de modo que
  indicadores e histórico de demanda a incluam. A resposta omite o código
  (`withoutPickupCode()`).
- **Cancelamento** — `POST /reservations/{id}/cancel` (beneficiário): `CANCELLED` e devolve
  as unidades.
- **Expiração** — `ExpirationMonitor`: reservas vencidas viram `EXPIRED` e devolvem unidades.
- Reservas de outro usuário respondem 404 (não vazam existência).

### 7.9 Indicadores

`GET /indicators?period=DAY|WEEK|MONTH&startDate&endDate&compare=true`
(`IndicatorsService` + `IndicatorsAggregator`). Resolve o período (padrão: mês corrente até
hoje) e, com `compare`, o período anterior de mesmo tamanho. Calcula:

- **unidades de desperdício evitado** e **receita recuperada**: somam as vendas cujo preço
  unitário é **menor que o preço original** do recurso;
- recomendações **aceitas** (inclui as ajustadas), **ajustadas** e **recusadas** no período.

## 8. Eventos de domínio e agendadores

Toda transição publica um evento por `DomainEventPublisher` (implementação
`InProcessDomainEventPublisher`, em memória; trocar por um broker afetaria só esta classe).
**A instância reage a eventos em vez de alterar o fluxo.**

| Evento | Publicado por | Ouvinte (kernel) e efeito |
|---|---|---|
| `OfferStatusChangedEvent` | `OfferService` | — (disponível às instâncias) |
| `ReservationStatusChangedEvent` | `ReservationService` | — (disponível às instâncias) |
| `ResourceStockDepletedEvent` | `ResourceService` (estoque ≤ 0) | `StockDepletedListener`: retira (`WITHDRAWN`) as ofertas abertas do recurso |
| `DiscountRecommendationRespondedEvent` | `AiRecommendationService` | `DiscountAcceptedListener` (após commit, só se aceita/ajustada): `DISCOUNT` → retira a oferta aberta e publica nova com o novo preço; `SURPLUS_DESTINATION` → marca/publica oferta **prioritária**; `DONATION` → zera o estoque (`donateRemainingStock`) |

Os ouvintes usam `@TransactionalEventListener(AFTER_COMMIT)` e métodos `REQUIRES_NEW`; falhas
são registradas em log, sem desfazer a resposta já confirmada.

| Agendador | Intervalo (padrão) | Faz |
|---|---|---|
| `ExpirationMonitor` | 60 s (`perishrescue.lifecycle.check-interval-ms`) | expira reservas e ofertas vencidas, cada uma em transação própria (uma falha não impede as demais) |
| `RepricingScheduler` | 5 min (`perishrescue.pricing.repricing-interval-ms`) | reaplica a política de preço às ofertas abertas |
| `RiskReassessmentScheduler` | 15 min (`perishrescue.surplus.reassessment-interval-ms`) | reavalia o destino do excedente |

## 9. Camadas: persistência, serviços, validação

### 9.1 Persistência

`GenericRepository<T extends AbstractEntity>` estende `JpaRepository<T, Long>` e sobrescreve
leitura/remoção para respeitar o **soft delete**: `findAll`/`findById` só retornam `active =
true`; `deleteById`/`delete` apenas desativam a linha. Há ainda `findByIdAndActive`,
`findAllActiveAndInactive`, `reactive` e `countActive`. Cada agregado tem um repositório fino
com só os métodos realmente usados (ex.: `BeneficiaryRepository.findByIdForUpdate`, com
`@Lock(PESSIMISTIC_WRITE)`; `OfferRepository.findOrderable`).

### 9.2 Serviços

`GenericService<E, D>` combina `GenericRepository`, `DTOMapper`, `Validator` e
`MessageUtils` e dá o CRUD genérico (`save`, `update`, `findAll` com/sem paginação, `delete`…).
Os serviços concretos o estendem e **sobrescrevem** quando a operação pede mais que
"mapear → validar → persistir". Todos são `@Transactional`.

| Serviço | Responsabilidade |
|---|---|
| `OffererService`, `BeneficiaryService` | cadastro (hash BCrypt), login, atualização/remoção |
| `ResourceService` | cadastro genérico de recursos, estoque (`deductStock`, `holdUnits`, `releaseHeldUnits`), aplicar desconto, doação |
| `OfferService` | publicar, fechar, prioridade, decrementar/devolver unidades, expirar, reprecificar, listar |
| `ReservationService` | fluxo de reserva/retirada/cancelamento/expiração |
| `SaleService` | registrar e consultar vendas |
| `DemandForecastService` | gerar e consultar previsões |
| `WasteRiskService` | calcular risco (somente leitura) |
| `AiRecommendationService` | recomendar/responder/reavaliar |
| `IndicatorsService` | indicadores de impacto |

Propriedade dos dados: toda busca por id verifica que o recurso pertence ao estabelecimento
autenticado; se não pertence, lança `EntityNotFoundException` (404), nunca 403.

### 9.3 Validação de negócio

`BusinessValidator<T>` (estende `core.validation.Validator<T>`) acrescenta
`validateOperation(entity, BusinessOperation)`. Os validadores concretos estendem
`AbstractValidator<T>`: `doValidate` executa o bean validation e converte cada violação em
`addError(...)`, depois roda as checagens que precisam de repositório (unicidade de e-mail,
CNPJ, CPF…). `validate()` **acumula todos os erros** e lança uma única `ValidationException`
(→ 422 com um `subError` por problema). Cada erro carrega campo, valor rejeitado e um
**código** estável (`INVALID_CNPJ_FORMAT`, `CPF_ALREADY_EXISTS`, `OFFER_DEADLINE_IN_THE_PAST`,
`RESCUE_QUOTA_EXCEEDED`, …).

Verificações de unicidade ignoram a própria linha com
`Objects.equals(existing.getId(), entity.getId())` (nunca `existing.getId().equals(...)`, que
daria NPE para uma entidade ainda sem id).

## 10. API REST, segurança e erros

### 10.1 Envelope de resposta

Toda resposta usa `ApiResponse<T>(data, message, success, code)`. Em falha, `data` é um
`ApiError` (`status`, `message`, `messageCode`, `subErrors`, `timestamp`).

### 10.2 Endpoints

| Recurso | Método e rota | Papel |
|---|---|---|
| Estabelecimento | `POST /offerers` · `POST /offerers/login` | público |
| | `GET /offerers` · `GET /offerers/{id}` | público (vitrine) |
| | `PUT /offerers/{id}` · `DELETE /offerers/{id}` | `OFFERER` dono do `id` |
| Beneficiário | `POST /beneficiaries` · `POST /beneficiaries/login` | público |
| Itens (instância) | `POST /food-items` · `GET /food-items` · `GET /food-items/{id}` · `PATCH /food-items/{id}/inventory` | `OFFERER` |
| Vendas | `POST /sales` · `GET /sales` · `GET /sales/{id}` | `OFFERER` |
| Previsão | `POST /resources/{id}/demand-forecast` · `GET .../demand-forecast/latest` | `OFFERER` |
| Risco | `GET /waste-risks` · `GET /resources/{id}/waste-risk` | `OFFERER` |
| Recomendações | `POST/GET /resources/{id}/discount-recommendations` · `GET /resources/{id}/recommendation-chain` · `GET /discount-recommendations` · `PATCH /discount-recommendations/{id}` | `OFFERER` |
| Ofertas | `POST /offers` · `GET /offers` · `GET /offers/{id}` · `PATCH /offers/{id}/priority` · `PATCH /offers/{id}/close` | `OFFERER` |
| | `GET /offers/available` | `BENEFICIARY` |
| Reservas | `POST /reservations` · `GET /reservations` · `GET /reservations/{id}` · `POST /reservations/{id}/cancel` | `BENEFICIARY` |
| | `GET /reservations/received` · `POST /reservations/{id}/pickup` | `OFFERER` |
| Indicadores | `GET /indicators` | `OFFERER` |
| Docs | `/swagger-ui.html`, `/v3/api-docs` | público |

Controllers só orquestram: delegam ao serviço e nunca têm `try/catch`.

### 10.3 Segurança

- **Stateless**, JWT em `Authorization: Bearer <token>`; CSRF desligado; CORS permissivo
  (`*`, para desenvolvimento).
- `SecurityConfig` libera as rotas públicas e exige autenticação no resto; a checagem de papel
  fica em `@PreAuthorize` em cada método (`@EnableMethodSecurity`), por exemplo
  `hasRole('ROLE_OFFERER')` ou, para ownership,
  `hasRole('OFFERER') and authentication.principal.id == #id`.
- `JwtAuthenticationFilter` valida o token (`JwtTokenProvider.parseToken`) e preenche o
  `SecurityContext` com um `AuthenticatedPrincipal(id, role)`.
- `RestAuthenticationEntryPoint` (401) e `RestAccessDeniedHandler` (403) escrevem o JSON
  direto no filtro, com `ObjectMapper` próprio.

### 10.4 Mapeamento de erros (`RestExceptionHandler`)

| Exceção | HTTP | `messageCode` |
|---|---|---|
| `EntityNotFoundException` | 404 | `ENTITY_NOT_FOUND` |
| `DuplicateEntityException` | 409 | `DUPLICATE_ENTITY` |
| `DataIntegrityViolationException` | 409 | `DUPLICATE_ENTITY` |
| `ObjectOptimisticLockingFailureException` | 409 | `OPTIMISTIC_LOCK_CONFLICT` |
| `BusinessRuleViolationException` | 422 | `BUSINESS_RULE_VIOLATION` |
| `ValidationException` (com `subErrors`) | 422 | `VALIDATION_ERROR` |
| `MethodArgumentNotValidException` (`@Valid`) | 400 | `VALIDATION_ERROR` |
| `ConstraintViolationException` | 400 | `CONSTRAINT_VIOLATION` |
| `HttpMessageNotReadableException` | 400 | `INVALID_PAYLOAD` |
| `IllegalArgumentException` | 400 | — |
| `AuthenticationException` / `AccessDeniedException` | 401 / 403 | `UNAUTHORIZED` / `ACCESS_DENIED` |
| qualquer outra | 500 | `INTERNAL_ERROR` |

Novo tipo de exceção ⇒ novo `@ExceptionHandler` aqui.

## 11. Configuração

Arquivo `instances/foodrescue/src/main/resources/application.properties` (valores entre `${}`
são variáveis de ambiente com padrão; segredos locais vêm de `.env`, ver `.env.example`).

| Propriedade | Padrão | Significado |
|---|---|---|
| `spring.datasource.*` | `localhost:5433/foodrescue` | PostgreSQL |
| `spring.jpa.hibernate.ddl-auto` | `validate` | o esquema é gerido só pelo Liquibase |
| `perishrescue.security.jwt.secret` / `expiration-ms` | — / `3600000` | **trocar o segredo em produção** (sem segredo a aplicação não sobe) |
| `perishrescue.pricing.max-discount` | `90` | teto de desconto da política da instância (%) |
| `perishrescue.pricing.repricing-interval-ms` | `300000` | período do repricing |
| `perishrescue.reservation.pickup-tolerance-minutes` | `120` | espera pela retirada |
| `perishrescue.lifecycle.check-interval-ms` | `60000` | período da expiração |
| `perishrescue.forecast.business-description` | — | como o negócio é descrito à estratégia de previsão |
| `perishrescue.forecast.min-sales` / `lookback-weeks` | `5` / `4` | elegibilidade e histórico |
| `perishrescue.waste-risk.threshold` | `70` | % acima do qual há risco |
| `perishrescue.recommendation.ttl-hours` | `24` | validade de uma recomendação |
| `perishrescue.surplus.window/cooldown-minutes/reassessment-interval-ms` | `3`/`60`/`900000` | reavaliação do excedente |
| `perishrescue.offerer.categories` | `BAKERY,RESTAURANT,MARKET,SNACK_BAR` | categorias aceitas (vazio = qualquer) |
| `perishrescue.api.title/description` | — | título do Swagger |
| `foodrescue.forecast.provider` | `gemini` | `gemini` (com a média histórica de reserva) ou `historical` |
| `foodrescue.gemini.api-key/model/base-url/timeout-seconds` | —/`gemini-3.8-flash`/…/`15` | cliente Gemini da FoodRescue |
| `foodrescue.recommendation.risk-factor/urgency-bonus/urgent-hours/max-discount` | `0.6`/`15`/`4`/`60` | recomendação de desconto da FoodRescue |
| `foodrescue.surplus.discount-step` / `donate-when-exhausted` | `10` / `false` | destino do excedente da FoodRescue |

As chaves `perishrescue.*` configuram o kernel (`PerishRescueProperties`,
`PerishRescueWebProperties`); as `foodrescue.*` configuram as implementações dos hot spots da
própria instância (`FoodRescueProperties`).

## 12. Banco de dados e auditoria

- **Liquibase**: o kernel traz `db/changelog/perishrescue-master.xml` (changesets
  `0001`–`0011`: sequences, `revinfo`, `offerers`, `resources`, `sales`, `offers`,
  `beneficiaries`, `reservations`, `ai_recommendations`, tabelas de auditoria Envers,
  `demand_forecasts`). A instância aponta `spring.liquibase.change-log` para o seu master
  (`foodrescue-master.xml`), que **inclui o master do kernel primeiro** e depois o seu
  (`0001-create-food-item-tables.xml`: `food_items`, `food_item_allergens` e `_aud`).
- **Envers**: toda entidade é `@Audited`; como `ddl-auto=validate` não cria tabelas, **cada
  nova entidade auditada exige a tabela `_aud` e a sequence** em um changeset.
- **Soft delete**: remoção só desativa (`active=false`).
- **Herança**: `resources` (comum) + `food_items` (PK = FK para `resources(id)`).

## 13. Como executar e testar

```bash
# banco + API via Docker
docker compose up -d            # db (porta 5433) e api (porta 8080)

# desenvolvimento local: sobe só o banco e roda a aplicação
docker compose up -d db
mvn -B install -DskipTests                 # instala os módulos do framework no repositório local
mvn -f instances/foodrescue spring-boot:run

# FloRescue (instância 2): banco próprio na porta 5434, API na porta 8081
docker compose up -d florescue-db
mvn -f instances/florescue spring-boot:run

# PharmaRescue (instância 3): banco próprio na porta 5435, API na porta 8082
docker compose up -d pharmarescue-db
mvn -f instances/pharmarescue spring-boot:run

# popular dados de demonstração (apaga as tabelas da aplicação antes!)
# ATENÇÃO: o seed.sh ainda usa o esquema da Fase 1 e falha no banco atual (ver CHANGELOG)
./seed.sh

# build + testes (o que o CI roda, com JDK 21)
mvn -B verify
```

Swagger UI: `http://localhost:8080/swagger-ui.html`. Para previsão com IA, defina
`GEMINI_API_KEY` no `.env`; sem chave, a previsão usa a média histórica.

Testes: há suítes em `core`, `domain`, `business` e `rest`. O kernel é testado **sem
nenhuma instância**, usando `domain.testsupport.TestResource` (publicado como *test-jar*);
`FoodRescueApplicationTest`, `FloRescueApplicationTest` e `PharmaRescueApplicationTest` sobem o contexto inteiro de cada instância em H2 e falha se a ligação
framework↔instância quebrar. O CI (`.github/workflows/ci.yml`) roda `mvn -B verify` em push e
PR para `main`/`develop`.

## 14. Como criar uma nova instância

1. Novo módulo em `instances/<nome>` com `@SpringBootApplication @EnablePerishRescue`.
2. Subclasse de `PerishableResource` (+ DTOs, `ResourceTypeMapper`, controller que estende
   `AbstractResourceController`, changelog com `_aud`).
3. **Obrigatório**: bean `PricingPolicy` (hot spot 2).
4. Beans `RescueRule` (hot spot 3) com as regras da instância; nenhuma = sem restrição além
   das invariantes do kernel.
5. **Obrigatório**: beans `ForecastHorizon` e `DemandForecastStrategy` (hot spot 4), e
   `RiskCalculator`, `DiscountRecommendationStrategy` e `SurplusDestinationStrategy` (fluxo
   de risco). O framework não traz implementação padrão de nenhum deles.
6. `application.properties` com `spring.liquibase.change-log` apontando para o master da
   instância, que inclui o master do kernel.
7. Reagir a eventos de domínio (`@TransactionalEventListener`) para comportamento extra, sem
   mexer no fluxo congelado.

### 14.1 Exemplo: a instância FloRescue (floricultura)

A segunda instância segue esses passos em `instances/florescue`. Ela resgata flores de corte,
plantas em vaso e arranjos antes de murcharem. A diferença principal para o FoodRescue é a escala
de tempo: a flor perde valor **por dia desde o corte**, e não por hora até o fechamento.

| Hot spot | FoodRescue | FloRescue |
|---|---|---|
| 1. Recurso | `FoodItem`: prazo = fechamento de hoje (ou a validade) | `FlowerItem`: espécie, tipo (`CUT_FLOWER`, `POTTED_PLANT`, `ARRANGEMENT`), data de corte e vida em vaso. A vida começa no corte (`lifecycleStart()`); o prazo é o fechamento no último dia da vida em vaso (ou a validade, se vier antes) |
| 2. Preço | `FoodItemPricingPolicy`: 75% na sacola-surpresa; 30% a 4h e 70% a 1h do fechamento | `FlowerPricingPolicy`: 20%, 40% e 60% quando 50%, 75% e 90% da vida em vaso já passaram; 50% no dia seguinte a uma data comemorativa (`FlowerHolidays`: 8/3, Dia das Mães, 12/6 e 2/11); vale o maior |
| 3. Regras | 3 unidades por CPF por dia; retirada no horário | `BunchSizeRule` (flor de corte só em maços de 5 hastes), `PickupBeforeClosingRule` (flor de corte reservada até 1h antes do fechamento, para a retirada ser no mesmo dia) e `BusinessHoursRule` |
| 4. Horizonte | hora a hora até o fechamento | `FlowerForecastHorizon`: dia a dia até o fim da vida em vaso |
| Previsão | média por dia da semana e hora, ou Gemini | `DailyAverageForecastStrategy`: média diária × dias restantes |
| Risco | fração do estoque que deve sobrar | `SurplusShareRiskCalculator`: a mesma fração (flor murcha não vende a nenhum preço) |
| Desconto recomendado | risco × fator + bônus nas últimas horas | `VaseLifeDiscountStrategy`: risco × fator + bônus no último dia |
| Destino do excedente | desconto em passos, depois destaque prioritário (doação opcional) | `DonateFirstStrategy`: desconto em passos até 40%, depois **doação**, sem destaque |

As configurações próprias ficam em `florescue.*` (`FloRescueProperties`): tamanho do maço,
margem antes do fechamento, fator de risco, bônus, desconto máximo, passo e limite para doação.
Como o horizonte é em dias, `perishrescue.surplus.window=1` significa "o último dia".

### 14.2 Exemplo: a instância PharmaRescue (farmácia)

A terceira instância, em `instances/pharmarescue`, repassa medicamentos perto do vencimento. A
diferença principal é a **restrição legal**: medicamento de tarja vermelha só sai com o número da
receita, e controlado (tarja preta) não pode nem ser cadastrado. Cada hot spot usa um mecanismo
que as outras duas instâncias não usam:

| Hot spot | FoodRescue | FloRescue | PharmaRescue (mecanismo próprio) |
|---|---|---|---|
| 1. Recurso | prazo no fechamento de hoje | prazo no fechamento do último dia da vida em vaso | `MedicineItem`: validade em **mês/ano**, como na caixa ("VAL 03/2027", `YearMonth`). Prazo = fim do mês da validade menos 30 dias, às 23:59, **sem depender do horário da farmácia**. Tarja preta é recusada no cadastro (Bean Validation) |
| 2. Preço | degraus por horas até o fechamento + sacola-surpresa | degraus pela fração da vida em vaso + datas comemorativas | `MedicinePricingPolicy`: **curva contínua** (sem degraus), de 0% com 120 dias ou mais até 40% no prazo, mais 10 pontos enquanto o lote tiver 30 unidades ou mais: o único preço que lê o **estoque** |
| 3. Regras | cota de unidades por CPF/dia; horário | maços; antes do fechamento; horário | `PrescriptionRequiredRule` (tarja vermelha exige `attributes.prescriptionNumber`) e `OnePerActiveIngredientRule`: no máximo **uma reserva aberta por princípio ativo** por CPF, em qualquer farmácia, com consulta JPA própria (`TREAT ... AS MedicineItem`) |
| 4. Horizonte | de agora até o fechamento, em horas | de agora até o fim da vida em vaso, em dias | `MedicineForecastHorizon`: **janela fixa rolante** das próximas 4 semanas (ou até o prazo, se vier antes), em semanas |
| Previsão | média por dia da semana e hora, ou Gemini | média diária | `WeightedWeeklyForecastStrategy`: média semanal **ponderada** (a semana mais recente pesa mais), que capta tendência |
| Risco | fração do estoque que sobra | a mesma fração | `SafetyStockRiskCalculator`: só conta como excedente o que sobra **acima do estoque de segurança** (5 unidades) |
| Desconto recomendado | risco × fator + bônus de tempo | risco × fator + bônus no último dia | `RiskBandDiscountStrategy`: **faixas** de risco (abaixo de 40%, de 40% a 70%, 70% ou mais) com 10%, 20% e 35% |
| Destino do excedente | desconto, depois destaque | desconto, depois doação | `PriorityFirstStrategy`: destaque enquanto faltam mais de 2 semanas, desconto em passos só nas 2 últimas, e **nunca doação** |

As configurações próprias ficam em `pharmarescue.*` (`PharmaRescueProperties`): estoque de
segurança, passo, desconto máximo e semanas de desconto do excedente. Como a janela tem no máximo
4 semanas, `perishrescue.surplus.window=4` faz o excedente ser reavaliado só quando o prazo está a
menos de 4 semanas.

A janela em semanas revelou um bug no núcleo: `Duration.of(n, WEEKS)` lança exceção, porque a
semana é uma unidade de duração estimada no Java. `ForecastWindow.lengthOf(n)` passou a calcular
esse comprimento, e `isWithin` e a reavaliação do excedente usam o novo método.

## 15. Mapa dos diagramas UML

Fontes PlantUML e imagens em `docs/uml/` (a notação UML 2.5 adotada está em
`docs/uml/DIAGRAMA_CLASSES.md`).

| Arquivo | Conteúdo |
|---|---|
| `v3a-visao-geral` | **visão final**: núcleo (pontos fixos e flexíveis) e as três instâncias |
| `v3b-ponto-flexivel-1-recurso` | `PerishableResource` e `FoodItem`, `FlowerItem`, `MedicineItem` |
| `v3c-ponto-flexivel-2-preco` | `PriceCalculator`, `PricingPolicy` e as três políticas |
| `v3d-ponto-flexivel-3-regras-de-resgate` | `ReservationService.reserve()`, `RescueRule` e as regras das instâncias |
| `v3e-ponto-flexivel-4-horizonte` | `ForecastHorizon` e os três horizontes |
| `v3f-estrategias` | previsão, risco, desconto e destino do excedente nas três instâncias |
| `v1-dominio` | Entidades, enums, value objects, máquina de estados, `FoodItem` |
| `v2a-hot-spot-1-recurso` | `FoodItem`, `ResourceTypeMapper`, `AbstractResourceController` |
| `v2b-hot-spots-2-3-preco-resgate` | `PricingPolicy`, `RescueRule` e seus clientes |
| `v2c-hot-spot-4-previsao-estrategias-eventos` | `ForecastHorizon`, estratégias, risco, eventos |
| `m1`, `m2a`, `m2b` (`*-mudancas-*`) | o que mudou da versão 1 (monolítica) para o framework |

Os diagramas `v3*` usam cores por papel (`style-v3.iuml`): verde para ponto fixo, dourado para
ponto flexível e uma cor por instância. Os `v1`, `v2*` e `m*` são da refatoração, centrados no
FoodRescue.

Para regenerar as imagens: `cd docs/uml && PLANTUML_LIMIT_SIZE=16384 plantuml -tpng *.puml`
(e `-tsvg` para vetorial).

A apresentação do framework está em `docs/apresentacao/apresentacao-framework-perishrescue.pptx`.
