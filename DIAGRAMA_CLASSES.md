# Diagrama de Classes — FoodRescue API

Diagrama de classes UML do estado atual do projeto: fundação arquitetural (`#1`) e os casos
de uso **UC01 Cadastrar estabelecimento**, **UC02 Cadastrar produtos**, **UC03 Gerenciar
estoque e validade**, **UC04 Registrar venda**, **UC05 Prever demanda**, **UC06 Identificar
risco de desperdício**, **UC07 Recomendar preço dinâmico**, **UC08 Disponibilizar excedente
como oferta**, **UC09 Reservar oferta**, **UC10 Recomendar destino para excedente**,
**UC11 Destacar oferta prioritária** e **UC12 Consultar indicadores de impacto e desperdício**.

Para continuar legível, o modelo foi dividido em três vistas, uma por camada:

| Vista | Módulos Maven | Imagem |
|---|---|---|
| 1. Modelo de domínio | `domain`, `core` | `diagrama_classes.png` |
| 2. Camada de negócio | `business`, `core` | `diagrama_classes_negocio.png` |
| 3. Camada REST e segurança | `rest` | `diagrama_classes_rest.png` |

## Notação UML usada

| Elemento | Notação |
|---|---|
| Visibilidade | `+` público · `-` privado · `#` protegido |
| Atributo | `-nome : Tipo` |
| Operação | `+nome(param : Tipo) : Retorno`; *itálico* (`*`) = abstrata; <u>sublinhado</u> (`$`) = estática (classificador) |
| Estereótipos | `«abstract»`, `«interface»`, `«enumeration»`, `«record»`, `«value object»` |
| Generalização (herança) | linha cheia com triângulo vazado (`<|--`) |
| Realização (implementa interface) | linha tracejada com triângulo vazado (`<\|..`) |
| Associação navegável | linha cheia com seta aberta (`-->`); o rótulo é o papel (nome do atributo) e as pontas têm multiplicidade |
| Dependência | linha tracejada com seta aberta (`..>`); `«create»` = a classe instancia o alvo |
| Classe template | `GenericService<E, D>`; as subclasses ligam os parâmetros (`«bind» E→Entidade`) |

**Omitido de propósito** (para não poluir): getters/setters simples, construtores e métodos privados;
DTOs de entrada/saída; builders (`*Builder`); mappers (`*Mapper`/`DTOMapper`); conversores
JPA (`MoneyConverter`, `PercentageConverter`); repositórios (interfaces Spring Data finas
sobre `GenericRepository<E>`); validadores de negócio (`*BusinessValidator`, que estendem
`AbstractValidator<T>` e implementam `BusinessValidator<T>`); `AuditRevisionEntity`
(Envers); e classes de infraestrutura (`RestExceptionHandler`, `SecurityConfig`,
`OpenApiConfig`, handlers 401/403). Nas vistas 2 e 3, classes de outras camadas aparecem só
com o nome.

## 1. Modelo de domínio

![Modelo de domínio](diagrama_classes.png)

```mermaid
classDiagram
    direction LR

    class AbstractEntity {
        <<abstract>>
        -creationDate : LocalDateTime
        -modificationDate : LocalDateTime
        -active : Boolean
        +getId()* Long
        +setId(id : Long)* void
        +prePersist() void
        +preUpdate() void
    }

    class Establishment {
        -id : Long
        -name : String
        -cnpj : String
        -address : String
        -category : EstablishmentCategory
        -email : String
        -passwordHash : String
    }

    class Consumer {
        -id : Long
        -name : String
        -email : String
        -passwordHash : String
    }

    class Product {
        -id : Long
        -name : String
        -category : String
        -originalPrice : Money
        -currentPrice : Money
        -photoUrl : String
        -stockQuantity : int
        -expirationDate : LocalDate
    }

    class Sale {
        -id : Long
        -quantity : int
        -unitPrice : Money
        -soldAt : LocalDateTime
    }

    class DemandForecast {
        -id : Long
        -predictedQuantity : int
        -stockQuantity : int
        -confidence : ForecastConfidence
        -sampleSize : int
        -source : String
        -rationale : String
        -calculatedAt : LocalDateTime
        -forecastUntil : LocalDateTime
    }

    class AiRecommendation {
        -id : Long
        -type : RecommendationType
        -suggestedPercentage : Percentage
        -status : RecommendationStatus
        -previousRecommendationId : Long
        -respondedAt : LocalDateTime
    }

    class Offer {
        -id : Long
        -discountedPrice : Money
        -availableQuantity : int
        -expiresAt : LocalDateTime
        -status : OfferStatus
        -priority : boolean
        -version : long
        +markAsPriority() void
    }

    class OfferOrder {
        -id : Long
        -quantity : int
        -status : OfferOrderStatus
    }

    class Money {
        <<value object>>
        -amount : BigDecimal
        +of(amount : BigDecimal)$ Money
        +of(amount : double)$ Money
        +zero()$ Money
        +amount() BigDecimal
        +isPositive() boolean
        +isGreaterThan(other : Money) boolean
        +isLessThanOrEqualTo(other : Money) boolean
        +add(other : Money) Money
        +subtract(other : Money) Money
        +applyDiscount(p : Percentage) Money
    }

    class Percentage {
        <<value object>>
        -value : BigDecimal
        +of(value : BigDecimal)$ Percentage
        +of(value : double)$ Percentage
        +value() BigDecimal
        +asFraction() BigDecimal
    }

    class EstablishmentCategory {
        <<enumeration>>
        BAKERY
        RESTAURANT
        MARKET
        SNACK_BAR
    }
    class ForecastConfidence {
        <<enumeration>>
        LOW
        MEDIUM
        HIGH
    }
    class RecommendationType {
        <<enumeration>>
        DISCOUNT
        SURPLUS_DESTINATION
    }
    class RecommendationStatus {
        <<enumeration>>
        PENDING
        ACCEPTED
        ADJUSTED
        REFUSED
        EXPIRED
    }
    class OfferStatus {
        <<enumeration>>
        ACTIVE
        CLOSED
    }
    class OfferOrderStatus {
        <<enumeration>>
        RESERVED
        CANCELLED
    }

    AbstractEntity <|-- Establishment
    AbstractEntity <|-- Consumer
    AbstractEntity <|-- Product
    AbstractEntity <|-- Sale
    AbstractEntity <|-- DemandForecast
    AbstractEntity <|-- AiRecommendation
    AbstractEntity <|-- Offer
    AbstractEntity <|-- OfferOrder

    Product "*" --> "1" Establishment : -establishment
    Sale "*" --> "1" Product : -product
    DemandForecast "*" --> "1" Product : -product
    AiRecommendation "*" --> "1" Product : -product
    Offer "*" --> "1" Product : -product
    OfferOrder "*" --> "1" Offer : -offer
    OfferOrder "*" --> "1" Consumer : -consumer

    Establishment ..> EstablishmentCategory
    Product ..> Money
    Sale ..> Money
    Offer ..> Money
    Money ..> Percentage
    AiRecommendation ..> Percentage
    AiRecommendation ..> RecommendationType
    AiRecommendation ..> RecommendationStatus
    DemandForecast ..> ForecastConfidence
    Offer ..> OfferStatus
    OfferOrder ..> OfferOrderStatus
```

## 2. Camada de negócio

![Camada de negócio](diagrama_classes_negocio.png)

```mermaid
classDiagram
    direction TB

    class GenericService~E, D~ {
        <<abstract>>
        #repository : GenericRepository~E~
        #dtoMapper : DTOMapper~E, D~
        #validator : Validator
        #messageUtils : MessageUtils
        +save(dto : D) D
        +update(id : Long, dto : D) D
        +saveAll(dtos : List~D~) List~D~
        +findById(id : Long) D
        +findByIdAndActive(id : Long, active : Boolean) D
        +findAll() List~D~
        +findAll(pageable : Pageable) Page~D~
        +delete(entity : D) void
        +deleteById(id : Long) void
        +reactive(id : Long) void
    }

    class EstablishmentService {
        +save(dto : EstablishmentDTO) EstablishmentDTO
        +login(request : LoginRequest) EstablishmentDTO
        +getById(id : Long) EstablishmentDTO
        +updateProfile(id : Long, dto : EstablishmentUpdateDTO) EstablishmentDTO
    }

    class ConsumerService {
        +save(dto : ConsumerDTO) ConsumerDTO
        +login(request : LoginRequest) ConsumerDTO
    }

    class ProductService {
        +registerProduct(dto : RegisterProductDTO, establishmentId : Long) ProductDTO
        +findAllForEstablishment(establishmentId : Long) List~ProductDTO~
        +findByIdForEstablishment(id : Long, establishmentId : Long) ProductDTO
        +updateInventory(id : Long, establishmentId : Long, request : UpdateProductInventoryRequest) ProductInventoryUpdateDTO
        +findProductOwnedBy(id : Long, establishmentId : Long) Product
        +deductStock(id : Long, establishmentId : Long, quantity : int) Product
        +applyDiscount(id : Long, establishmentId : Long, percentage : Percentage) Product
    }

    class SaleService {
        +registerSale(dto : RegisterSaleDTO, establishmentId : Long) SaleDTO
        +findSalesByProductAndPeriod(productId : Long, establishmentId : Long, startDate : LocalDateTime, endDate : LocalDateTime) List~SaleDTO~
        +findByIdForEstablishment(id : Long, establishmentId : Long) SaleDTO
    }

    class DemandForecastService {
        -closingTime : LocalTime
        -lookbackWeeks : int
        +predictDemand(productId : Long, establishmentId : Long) DemandForecastResponse
        +findLatest(productId : Long, establishmentId : Long) DemandForecastResponse
    }

    class WasteRiskService {
        -threshold : Percentage
        +assess(productId : Long, establishmentId : Long) WasteRiskDTO
        +findAllForEstablishment(establishmentId : Long, atRiskOnly : boolean) List~WasteRiskDTO~
        +getThreshold() Percentage
    }

    class AiRecommendationService {
        -closingTime : LocalTime
        -ttlHours : long
        -reassessmentWindowHours : long
        -reassessmentCooldownMinutes : long
        +recommendDiscount(productId : Long, establishmentId : Long) DiscountRecommendationDTO
        +respondToRecommendation(id : Long, establishmentId : Long, request : RespondToDiscountRecommendationRequest) DiscountRecommendationDTO
        +findPendingForEstablishment(establishmentId : Long) List~DiscountRecommendationDTO~
        +findHistoryForProduct(productId : Long, establishmentId : Long) List~DiscountRecommendationDTO~
        +reassessSurplusDestination() List~DiscountRecommendationDTO~
        +findChainForProduct(productId : Long, establishmentId : Long) List~DiscountRecommendationDTO~
    }

    class OfferService {
        -closingTime : LocalTime
        +createOffer(request : CreateOfferRequest, establishmentId : Long) OfferDTO
        +createFromAcceptedDiscount(productId : Long, establishmentId : Long) Optional~OfferDTO~
        +markAsPriority(offerId : Long, establishmentId : Long) OfferDTO
        +markOrPublishPriorityOfferForProduct(productId : Long, establishmentId : Long) Optional~OfferDTO~
        +closeOffer(id : Long, establishmentId : Long) OfferDTO
        +decreaseQuantity(offerId : Long, quantity : int) Offer
        +closeOffersForDepletedProduct(productId : Long) int
        +findAllForEstablishment(establishmentId : Long) List~OfferDTO~
        +findByIdForEstablishment(id : Long, establishmentId : Long) OfferDTO
        +findOrderable() List~OfferDTO~
    }

    class OfferOrderService {
        +reserve(request : ReserveOfferRequest, consumerId : Long) OfferOrderDTO
        +reserve(offerId : Long, consumerId : Long, quantity : int) OfferOrderDTO
        +findAllForConsumer(consumerId : Long) List~OfferOrderDTO~
        +findByIdForConsumer(id : Long, consumerId : Long) OfferOrderDTO
    }

    class IndicatorsService {
        +getIndicators(establishmentId : Long, period : IndicatorPeriod, startDate : LocalDate, endDate : LocalDate, compare : boolean) WasteAndSavingsIndicatorsDTO
    }

    class IndicatorsAggregator {
        +aggregate(period : PeriodDTO, sales : List~Sale~, recommendations : List~AiRecommendation~) WasteAndSavingsIndicatorsDTO
        +aggregate(period : PeriodDTO, sales : List~Sale~, recommendations : List~AiRecommendation~, comparisonPeriod : WasteAndSavingsIndicatorsDTO) WasteAndSavingsIndicatorsDTO
    }

    class OfferRankingPolicy {
        +compare(o1 : Offer, o2 : Offer) int
    }

    class RiskReassessmentScheduler {
        +reassess() void
    }

    class DemandForecastStrategy {
        <<interface>>
        +forecast(context : ForecastContext) ForecastResult
    }
    class WeekdayHourlyAverageForecastStrategy {
        +SOURCE : String$
        +forecast(context : ForecastContext) ForecastResult
    }
    class GeminiDemandForecastStrategy {
        +forecast(context : ForecastContext) ForecastResult
    }
    class ForecastEligibilityChecker {
        -minimumSales : int
        +isEligible(salesHistory : List~Sale~) boolean
        +getMinimumSales() int
    }
    class ForecastContext {
        <<record>>
        +productName : String
        +productCategory : String
        +salesHistory : List~Sale~
        +currentStock : int
        +now : LocalDateTime
        +closingAt : LocalDateTime
    }
    class ForecastResult {
        <<record>>
        +predictedQuantity : int
        +confidence : ForecastConfidence
        +sampleSize : int
        +source : String
        +rationale : String
    }

    class GeminiClient {
        -apiKey : String
        -model : String
        -timeout : Duration
        +isConfigured() boolean
        +generateJson(prompt : String, responseSchema : Map) JsonNode
    }

    class RiskCalculator {
        <<interface>>
        +calculate(stockQuantity : int, predictedQuantity : int) Percentage
        +expectedSurplus(stockQuantity : int, predictedQuantity : int) int
    }
    class SurplusRatioRiskCalculator {
        +calculate(stockQuantity : int, predictedQuantity : int) Percentage
    }

    class DiscountRecommendationStrategy {
        <<interface>>
        +suggest(context : DiscountContext) Percentage
    }
    class RiskWeightedDiscountStrategy {
        -riskFactor : BigDecimal
        -urgencyBonus : BigDecimal
        -urgentHours : long
        -maxDiscount : BigDecimal
        +suggest(context : DiscountContext) Percentage
    }
    class DiscountContext {
        <<record>>
        +riskPercentage : Percentage
        +stockQuantity : int
        +expectedSurplus : int
        +hoursUntilClosing : long
        +daysUntilExpiration : Long
    }

    class SurplusDestinationStrategy {
        <<interface>>
        +decide(context : SurplusContext) SurplusDecision
    }
    class DiscountThenPriorityStrategy {
        -step : BigDecimal
        -maxDiscount : BigDecimal
        +decide(context : SurplusContext) SurplusDecision
    }
    class SurplusContext {
        <<record>>
        +riskPercentage : Percentage
        +stockQuantity : int
        +expectedSurplus : int
        +hoursUntilClosing : long
        +currentDiscount : Percentage
        +previousType : RecommendationType
    }
    class SurplusDecision {
        <<record>>
        +action : SurplusAction
        +percentage : Percentage
        +additionalDiscount(percentage : Percentage)$ SurplusDecision
        +prioritize()$ SurplusDecision
    }
    class SurplusAction {
        <<enumeration>>
        ADDITIONAL_DISCOUNT
        PRIORITIZE
    }

    class DomainEventPublisher {
        <<interface>>
        +publish(event : Object) void
    }
    class InProcessDomainEventPublisher {
        +publish(event : Object) void
    }
    class DiscountRecommendationRespondedEvent {
        <<record>>
        +recommendationId : Long
        +productId : Long
        +establishmentId : Long
        +status : RecommendationStatus
        +appliedPercentage : BigDecimal
        +recommendationType : RecommendationType
        +respondedAt : LocalDateTime
    }
    class ProductStockDepletedEvent {
        <<record>>
        +productId : Long
        +establishmentId : Long
    }
    class DiscountAcceptedListener {
        +onDiscountRecommendationResponded(event : DiscountRecommendationRespondedEvent) void
    }
    class StockDepletedListener {
        +onProductStockDepleted(event : ProductStockDepletedEvent) void
    }

    class TimeProvider {
        <<interface>>
        +now() LocalDateTime
    }
    class SystemTimeProvider {
        +now() LocalDateTime
    }

    GenericService <|-- EstablishmentService : «bind» E→Establishment
    GenericService <|-- ConsumerService : «bind» E→Consumer
    GenericService <|-- ProductService : «bind» E→Product
    GenericService <|-- SaleService : «bind» E→Sale
    GenericService <|-- DemandForecastService : «bind» E→DemandForecast
    GenericService <|-- AiRecommendationService : «bind» E→AiRecommendation
    GenericService <|-- OfferService : «bind» E→Offer
    GenericService <|-- OfferOrderService : «bind» E→OfferOrder

    SaleService --> "1" ProductService : -productService
    OfferService --> "1" ProductService : -productService
    OfferService ..> OfferRankingPolicy : «create»
    OfferOrderService --> "1" OfferService : -offerService
    IndicatorsService --> "1" IndicatorsAggregator : -aggregator

    ProductService --> "1" DomainEventPublisher : -eventPublisher
    ProductService ..> ProductStockDepletedEvent : «create»

    AiRecommendationService --> "1" ProductService : -productService
    AiRecommendationService --> "1" WasteRiskService : -wasteRiskService
    AiRecommendationService --> "1" DiscountRecommendationStrategy : -discountStrategy
    AiRecommendationService --> "1" SurplusDestinationStrategy : -surplusStrategy
    AiRecommendationService --> "1" DomainEventPublisher : -eventPublisher
    AiRecommendationService ..> DiscountRecommendationRespondedEvent : «create»
    AiRecommendationService ..> DiscountContext : «create»
    AiRecommendationService ..> SurplusContext : «create»

    RiskReassessmentScheduler --> "1" AiRecommendationService : -aiRecommendationService

    DiscountAcceptedListener --> "1" OfferService : -offerService
    DiscountAcceptedListener ..> DiscountRecommendationRespondedEvent
    StockDepletedListener --> "1" OfferService : -offerService
    StockDepletedListener ..> ProductStockDepletedEvent

    WasteRiskService --> "1" RiskCalculator : -riskCalculator
    DemandForecastService --> "1" DemandForecastStrategy : -forecastStrategy
    DemandForecastService --> "1" ForecastEligibilityChecker : -eligibilityChecker
    DemandForecastService ..> ForecastContext : «create»

    DemandForecastStrategy <|.. WeekdayHourlyAverageForecastStrategy
    DemandForecastStrategy <|.. GeminiDemandForecastStrategy
    GeminiDemandForecastStrategy --> "1" WeekdayHourlyAverageForecastStrategy : -fallback
    GeminiDemandForecastStrategy --> "1" GeminiClient : -geminiClient
    DemandForecastStrategy ..> ForecastContext
    DemandForecastStrategy ..> ForecastResult

    RiskCalculator <|.. SurplusRatioRiskCalculator
    DiscountRecommendationStrategy <|.. RiskWeightedDiscountStrategy
    DiscountRecommendationStrategy ..> DiscountContext

    SurplusDestinationStrategy <|.. DiscountThenPriorityStrategy
    SurplusDestinationStrategy ..> SurplusContext
    SurplusDestinationStrategy ..> SurplusDecision
    SurplusDecision --> "1" SurplusAction : +action

    DomainEventPublisher <|.. InProcessDomainEventPublisher
    TimeProvider <|.. SystemTimeProvider

    ProductService --> "1" TimeProvider : -timeProvider
    SaleService --> "1" TimeProvider : -timeProvider
    DemandForecastService --> "1" TimeProvider : -timeProvider
    AiRecommendationService --> "1" TimeProvider : -timeProvider
    OfferService --> "1" TimeProvider : -timeProvider
    IndicatorsService --> "1" TimeProvider : -timeProvider
```

## 3. Camada REST e segurança

![Camada REST](diagrama_classes_rest.png)

```mermaid
classDiagram
    direction TB

    class EstablishmentController {
        +register(dto : EstablishmentDTO) ResponseEntity
        +login(request : LoginRequest) ResponseEntity
        +findAll() ResponseEntity
        +findById(id : Long) ResponseEntity
        +update(id : Long, dto : EstablishmentUpdateDTO) ResponseEntity
        +delete(id : Long) ResponseEntity
    }
    class ConsumerController {
        +register(dto : ConsumerDTO) ResponseEntity
        +login(request : LoginRequest) ResponseEntity
    }
    class ProductController {
        +create(dto : RegisterProductDTO, principal : AuthenticatedPrincipal) ResponseEntity
        +list(principal : AuthenticatedPrincipal) ResponseEntity
        +findById(id : Long, principal : AuthenticatedPrincipal) ResponseEntity
        +updateInventory(id : Long, request : UpdateProductInventoryRequest, principal : AuthenticatedPrincipal) ResponseEntity
    }
    class SaleController {
        +create(dto : RegisterSaleDTO, principal : AuthenticatedPrincipal) ResponseEntity
        +findById(id : Long, principal : AuthenticatedPrincipal) ResponseEntity
        +list(productId : Long, startDate : LocalDateTime, endDate : LocalDateTime, principal : AuthenticatedPrincipal) ResponseEntity
    }
    class DemandForecastController {
        +predict(productId : Long, principal : AuthenticatedPrincipal) ResponseEntity
        +findLatest(productId : Long, principal : AuthenticatedPrincipal) ResponseEntity
    }
    class WasteRiskController {
        +list(atRiskOnly : boolean, principal : AuthenticatedPrincipal) ResponseEntity
        +assess(productId : Long, principal : AuthenticatedPrincipal) ResponseEntity
    }
    class DiscountRecommendationController {
        +recommend(productId : Long, principal : AuthenticatedPrincipal) ResponseEntity
        +history(productId : Long, principal : AuthenticatedPrincipal) ResponseEntity
        +chain(productId : Long, principal : AuthenticatedPrincipal) ResponseEntity
        +pending(principal : AuthenticatedPrincipal) ResponseEntity
        +respond(id : Long, request : RespondToDiscountRecommendationRequest, principal : AuthenticatedPrincipal) ResponseEntity
    }
    class OfferController {
        +create(request : CreateOfferRequest, principal : AuthenticatedPrincipal) ResponseEntity
        +list(principal : AuthenticatedPrincipal) ResponseEntity
        +available() ResponseEntity
        +findById(id : Long, principal : AuthenticatedPrincipal) ResponseEntity
        +markAsPriority(id : Long, principal : AuthenticatedPrincipal) ResponseEntity
        +close(id : Long, principal : AuthenticatedPrincipal) ResponseEntity
    }
    class OfferOrderController {
        +reserve(request : ReserveOfferRequest, principal : AuthenticatedPrincipal) ResponseEntity
        +list(principal : AuthenticatedPrincipal) ResponseEntity
        +findById(id : Long, principal : AuthenticatedPrincipal) ResponseEntity
    }
    class IndicatorsController {
        +getIndicators(period : IndicatorPeriod, startDate : LocalDate, endDate : LocalDate, compare : boolean, principal : AuthenticatedPrincipal) ResponseEntity
    }

    class EstablishmentAuthenticationService {
        +register(dto : EstablishmentDTO) EstablishmentAuthResponse
        +login(request : LoginRequest) EstablishmentAuthResponse
    }
    class JwtTokenProvider {
        -key : SecretKey
        -expirationMs : long
        +generateToken(id : Long, role : UserRole) String
        +parseToken(token : String) Optional~AuthenticatedPrincipal~
    }
    class JwtAuthenticationFilter {
        #doFilterInternal(request, response, chain) void
    }
    class OncePerRequestFilter {
        <<abstract>>
    }
    class AuthenticatedPrincipal {
        <<record>>
        +id : Long
        +role : UserRole
    }
    class UserRole {
        <<enumeration>>
        ESTABLISHMENT
        CONSUMER
    }

    class EstablishmentService
    class ConsumerService
    class ProductService
    class SaleService
    class DemandForecastService
    class WasteRiskService
    class AiRecommendationService
    class OfferService
    class OfferOrderService
    class IndicatorsService

    EstablishmentController --> "1" EstablishmentService : -establishmentService
    EstablishmentController --> "1" EstablishmentAuthenticationService : -establishmentAuthenticationService
    EstablishmentAuthenticationService --> "1" EstablishmentService : -establishmentService
    EstablishmentAuthenticationService --> "1" JwtTokenProvider : -jwtTokenProvider
    ConsumerController --> "1" ConsumerService : -consumerService
    ConsumerController --> "1" JwtTokenProvider : -jwtTokenProvider
    ProductController --> "1" ProductService : -productService
    SaleController --> "1" SaleService : -saleService
    DemandForecastController --> "1" DemandForecastService : -demandForecastService
    WasteRiskController --> "1" WasteRiskService : -wasteRiskService
    DiscountRecommendationController --> "1" AiRecommendationService : -aiRecommendationService
    OfferController --> "1" OfferService : -offerService
    OfferOrderController --> "1" OfferOrderService : -offerOrderService
    IndicatorsController --> "1" IndicatorsService : -indicatorsService

    OncePerRequestFilter <|-- JwtAuthenticationFilter
    JwtAuthenticationFilter --> "1" JwtTokenProvider : -jwtTokenProvider
    JwtTokenProvider ..> AuthenticatedPrincipal : «create»
    AuthenticatedPrincipal --> "1" UserRole : +role
```

## Como ler

- **Navegabilidade das associações**: as setas apontam de quem guarda a referência para
  quem é referenciado. `Product` tem o atributo `establishment` (`products.establishment_id`),
  então a seta vai de `Product` para `Establishment` com multiplicidade `* → 1`; o
  `Establishment` não tem uma coleção de produtos. O mesmo vale para `Sale`,
  `DemandForecast`, `AiRecommendation` e `Offer` (→ `Product`) e para `OfferOrder`
  (→ `Offer` e → `Consumer`).
- **Enumerações e value objects**: aparecem como tipos de atributo (`-category :
  EstablishmentCategory`, `-currentPrice : Money`) e ligados por dependência, pois são
  embutidos na própria tabela da entidade (`@Enumerated` / `@Convert`), sem identidade
  própria.
- **Padrão Strategy** (vista 2): quatro pontos de variação, cada um atrás de uma interface:
  - `DemandForecastStrategy` (UC05): `WeekdayHourlyAverageForecastStrategy` (média por dia
    da semana/hora) e `GeminiDemandForecastStrategy`, que consulta o Gemini e usa a primeira
    como `fallback`;
  - `RiskCalculator` (UC06): `SurplusRatioRiskCalculator` (excedente previsto / estoque);
  - `DiscountRecommendationStrategy` (UC07): `RiskWeightedDiscountStrategy`;
  - `SurplusDestinationStrategy` (UC10): `DiscountThenPriorityStrategy` (aprofunda o desconto
    enquanto houver margem até o teto; caso contrário, recomenda destacar com prioridade).
  Os *records* `ForecastContext`, `ForecastResult`, `DiscountContext`, `SurplusContext` e
  `SurplusDecision` são os objetos de entrada/saída das estratégias.
- **Encadeamento dos casos de uso e Eventos de Domínio**:
  - `AiRecommendationService` (UC07/UC10) usa `WasteRiskService` (UC06), que lê a última
    `DemandForecast` gerada pelo `DemandForecastService` (UC05) a partir das vendas
    registradas pelo `SaleService` (UC04).
  - Ao responder uma recomendação (`DISCOUNT` ou `SURPLUS_DESTINATION`),
    `AiRecommendationService` publica `DiscountRecommendationRespondedEvent` via
    `DomainEventPublisher` (`InProcessDomainEventPublisher`). O `DiscountAcceptedListener`
    reage após o commit criando/atualizando a oferta ou destacando-a como prioritária via
    `OfferService` (UC08/UC11).
  - Quando o estoque de um produto zera (`ProductService`), `ProductStockDepletedEvent` é
    publicado e o `StockDepletedListener` fecha automaticamente ofertas ativas via
    `OfferService` (UC08).
  - `RiskReassessmentScheduler` dispara periodicamente a reavaliação de produtos cujo risco
    persiste próximo ao fechamento (`reassessSurplusDestination` em `AiRecommendationService`,
    UC10).
  - `OfferOrderService` (UC09) reserva unidades de uma `Offer` atomicamente via
    `OfferService.decreaseQuantity(...)` (protegido por `@Version` em `Offer`).
  - `IndicatorsService` e `IndicatorsAggregator` (UC12) consolidam métricas de impacto e
    redução de desperdício por período (`IndicatorPeriod`).
- **`TimeProvider`**: interface de relógio (`core`) implementada por `SystemTimeProvider` e
  injetada nos serviços que dependem de "agora", para tornar as regras de tempo testáveis.
- **`JwtTokenProvider`** (vista 3) é usado de dois jeitos: o `ConsumerController` o chama
  direto, enquanto o `EstablishmentController` passa por `EstablishmentAuthenticationService`
  (criado porque `business` não pode depender de uma classe da camada REST). Os demais
  controllers recebem a identidade pronta como `AuthenticatedPrincipal`, criado pelo
  `JwtAuthenticationFilter` a cada requisição.
