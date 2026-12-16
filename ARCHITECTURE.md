# Architecture

Foundation laid by issue #1. This document describes the conventions every
UC issue (#2–#13) builds on — read it before adding a new entity, service,
repository or endpoint.

> **Phase 2 (done):** the code base is now the **PerishRescue Framework**,
> with FoodRescue as its first instance. Steps E1–E7 are in place: the
> module layout, the universal actors, the lifecycle state machine and the
> four hot spots (perishable resource, pricing, rescue rules, forecast
> horizon). See [CHANGELOG.md](CHANGELOG.md) for what changed in each step
> and [docs/DOCUMENTACAO_SISTEMA.md](docs/DOCUMENTACAO_SISTEMA.md) for the
> full system documentation.

## Modules and what lives where

```
framework/            the PerishRescue kernel (no instance-specific code may import from instances/)
  perishrescue-core
  perishrescue-domain
  perishrescue-persistence
  perishrescue-business
  perishrescue-rest
instances/
  foodrescue          instance 1: food (runnable Spring Boot application, port 8080)
  florescue           instance 2: flowers and plants (runnable Spring Boot application, port 8081)
  pharmarescue        instance 3: medicines close to expiry (runnable Spring Boot application, port 8082)
```

| Module | Package | Contains |
|---|---|---|
| `perishrescue-core` | `br.com.seudominio.perishrescue.core` | Framework-light building blocks with no domain knowledge: `Money`/`Percentage` value objects, `TimeProvider`, `MessageUtils` (i18n), the `core.validation` framework (`Validator<T>`, `AbstractValidator<T>`, `BusinessOperation`, `ValidationError`, `ValidationException`). |
| `perishrescue-domain` | `br.com.seudominio.perishrescue.domain` | JPA entities (`entities`), their builders (`builders`), enums (`enums`), DTOs (`dtos`), entity↔DTO mappers (`mappers`), JPA converters for `core` value objects (`converter`), the domain exception hierarchy (`exception`). |
| `perishrescue-persistence` | `br.com.seudominio.perishrescue.persistence` | `GenericRepository<T>` and one concrete Spring Data repository per aggregate (`repositories`), Liquibase changelogs. |
| `perishrescue-business` | `br.com.seudominio.perishrescue.business` | `GenericService<E,D>` and one concrete service per aggregate (`services`), business validators (`validation`), cross-cutting error codes (`helpers.MessageCode`), shared beans like `PasswordEncoder` (`config`). |
| `perishrescue-rest` | `br.com.seudominio.perishrescue.rest` | Controllers, the `ApiResponse`/`ApiError`/`ApiSubError` response envelope (`dtos`), JWT security (`security`), the global exception handler (`exception`), Swagger config (`config`), and `@EnablePerishRescue` (`boot`). A plain library jar: it is not runnable on its own. |
| `foodrescue` | `br.com.seudominio.foodrescue` | `FoodRescueApplication` (`@SpringBootApplication` + `@EnablePerishRescue`), the `FoodItem` resource type (`domain`, `dtos`, `mappers`, `rest`), its Liquibase changelog, `application.properties`, the executable jar. |

Dependency direction: `foodrescue → rest → business → persistence → domain → core`.
A module never depends on one above it in this list.

### How an instance plugs the framework in

The instance's main class carries `@EnablePerishRescue`, which imports
`PerishRescueConfiguration`. That class component-scans
`br.com.seudominio.perishrescue`, registers the same package as an
auto-configuration package (so Spring Boot finds the framework's JPA entities
and repositories **in addition to** the instance's own package) and enables
scheduling. Don't add `@EntityScan`/`@EnableJpaRepositories` to an instance:
they replace the scanned packages instead of adding to them.
`FoodRescueApplicationTest` boots the whole context against H2 and fails if
this wiring breaks.

### Universal actors (frozen spot)

`Offerer` (the establishment: CNPJ, address, free-text `category`, daily
`openingTime`/`closingTime`) and `Beneficiary` (who reserves and rescues:
CPF in `document`, unique and check-digit validated) are kernel entities used
as-is by every instance. JWT roles are `OFFERER` and `BENEFICIARY`; routes are
`/offerers` and `/beneficiaries`.

### Hot spot 1: the perishable resource

`PerishableResource` is an **abstract** entity (`@Inheritance(JOINED)`, table
`resources`) with what every perishable item shares. An instance adds one
concrete subclass per kind of item, with:

1. **Entity**: `extends PerishableResource`, own table, own attributes, and
   `criticalDeadline(LocalDateTime now)` (the end of the item's useful life).
   A static `builder()` returning `new ResourceBuilder<>(MyItem::new)` gives
   it the common fluent builder.
2. **DTOs**: a registration request and a response.
3. **Mapper**: a `@Component` implementing `ResourceTypeMapper<R, Q, D>`.
4. **Controller**: a `@RestController` with its own `@RequestMapping` that
   `extends AbstractResourceController<R, Q, D>` and only calls `super(...)`.
   Register/list/find/inventory, authorization and validation are inherited.
5. **Changelog**: the subclass table (PK = FK to `resources(id)`) and its
   `_aud` table (no `revtype`; FK `(rev, id)` → `resources_aud`).

`FoodItem` / `FoodItemController` in the FoodRescue instance are the
reference implementation. The kernel's own tests use
`domain.testsupport.TestResource`, published by `perishrescue-domain` as a
test-jar, so the framework is tested without any instance.

### Lifecycle and reservation flow (frozen spot)

`domain.lifecycle.LifecycleStateMachine` enforces the transitions declared by
the status enums; entities move only through `transitionTo(...)`:

- `OfferStatus`: `AVAILABLE ⇄ SOLD_OUT` (units reserved / returned), both →
  `EXPIRED` (deadline passed) or `WITHDRAWN` (closed by hand, superseded by a
  new price, stock ran out). An offer's default deadline is its resource's
  `criticalDeadline(now)`.
- `ReservationStatus`: `RESERVED` → `RESCUED` (offerer confirms the pickup code
  at `POST /reservations/{id}/pickup`; units leave the stock), `CANCELLED`
  (`POST /reservations/{id}/cancel`) or `EXPIRED` (pickup window passed); the
  last two give the units back to the offer.

`ReservationService.reserve(...)` is the Template Method: load → check every
`RescueRule` (hot spot 3) → price the unit with `PriceCalculator` (hot spot 2)
and freeze it → take the units (`@Version`) → create the reservation with a
pickup code and `pickupDeadline = min(now + pickup tolerance, offer deadline)`
→ publish `ReservationStatusChangedEvent`. `ExpirationMonitor` and
`RepricingScheduler` run the automatic transitions and repricing. Every
transition publishes `OfferStatusChangedEvent` / `ReservationStatusChangedEvent`:
instances react to those events instead of changing the flow.

### Hot spots 2, 3 and 4: implemented by every instance

The framework ships **no implementation** of its hot spots: each one is an
interface the instance must implement and declare as a bean, otherwise the
application does not start (rescue rules are a list, so none means no extra
restriction).

| Hot spot | Interface | FoodRescue |
|---|---|---|
| 2. Pricing | `business.pricing.PricingPolicy` | `FoodItemPricingPolicy`: 75% for surprise bags, else 30%/70% from 4h/1h before the critical deadline |
| 3. Rescue rules | `business.rescue.RescueRule` (every bean is checked) | `FoodRescueRulesConfiguration` with `QuotaPerBeneficiaryRule` (3 units per CPF per day) and `PickupWindowRule` (pickup within business hours) |
| 4. Forecast | `business.forecast.ForecastHorizon` (until when) and `business.forecast.DemandForecastStrategy` (how) | `FoodItemForecastHorizon`: until the offerer's closing time today, in hours; `GeminiDemandForecastStrategy` with `HistoricalAverageForecastStrategy` as fallback (or the historical one alone with `foodrescue.forecast.provider=historical`) |
| Waste-risk flow | `business.risk.RiskCalculator`, `business.strategy.DiscountRecommendationStrategy`, `business.strategy.SurplusDestinationStrategy` | `SurplusRatioRiskCalculator`, `RiskWeightedDiscountStrategy`, `DiscountThenPriorityStrategy`, declared in `FoodRescueStrategiesConfiguration` |

Kernel rules around pricing (`PriceCalculator`): the policy discount is capped
at `perishrescue.pricing.max-discount` (default 90), the larger of the policy's
discount and the one already in the asking price wins, and repricing never
raises a price. Rescue rules all run and their violations are reported
together (422); the kernel's own invariants are not rules and always apply.

The only defaults the kernel ships are infrastructure: the clock
(`TimeProvider`) and the event publisher (`DomainEventPublisher`), in
`business.autoconfigure.PerishRescueDefaultsAutoConfiguration`. It is
registered in `META-INF/spring/...AutoConfiguration.imports` and excluded from
the kernel's component scan, so `@ConditionalOnMissingBean` is evaluated after
the instance's beans: an instance replaces them just by declaring its own.

The kernel's settings are bound from `perishrescue.*`
(`business.autoconfigure.PerishRescueProperties`, and the web layer's
`perishrescue.api.*`, `perishrescue.security.jwt.*` in
`rest.boot.PerishRescueWebProperties`); they tune frozen spots only. The JWT
secret has no default, so an instance without one fails at startup.

| Property | Default | Meaning |
|---|---|---|
| `perishrescue.pricing.max-discount` | `90` | Largest discount the instance's pricing policy may grant (%) |
| `perishrescue.pricing.repricing-interval-ms` | `300000` | Repricing period |
| `perishrescue.reservation.pickup-tolerance-minutes` | `120` | How long a reservation waits for pickup |
| `perishrescue.lifecycle.check-interval-ms` | `60000` | Expiration check period |
| `perishrescue.forecast.business-description` | generic | How the business is described to the forecast strategy |
| `perishrescue.forecast.min-sales` / `.lookback-weeks` | `5` / `4` | Sales history needed and considered |
| `perishrescue.waste-risk.threshold` | `70` | Risk (%) above which a resource is flagged |
| `perishrescue.recommendation.ttl-hours` | `24` | Lifetime of a discount recommendation |
| `perishrescue.surplus.window` / `.cooldown-minutes` | `3` / `60` | When and how often a persisting surplus is reassessed |
| `perishrescue.offerer.categories` | empty (any) | Categories an offerer may declare |
| `perishrescue.api.title` / `.description` | `PerishRescue API` | Swagger UI title and description |
| `perishrescue.security.jwt.secret` / `.expiration-ms` | none / `3600000` | JWT signing secret and token lifetime |

FoodRescue's own implementations are configured under `foodrescue.*`
(`config.FoodRescueProperties`): `foodrescue.forecast.provider`,
`foodrescue.gemini.*` (API key from `GEMINI_API_KEY`),
`foodrescue.recommendation.*` (risk factor, urgency bonus and hours, maximum
suggested discount) and `foodrescue.surplus.*` (discount step, donation).

### Liquibase

The kernel ships `db/changelog/perishrescue-master.xml`. An instance points
`spring.liquibase.change-log` at its own master, which includes the kernel
master first and then its own changesets (FoodRescue:
`db/changelog/foodrescue-master.xml`).

## Entities

Every entity extends `domain.entities.AbstractEntity`, which provides:

- `Long id` — **not** declared in `AbstractEntity` itself (each concrete
  entity declares its own `@Id` field with its own `@SequenceGenerator`,
  since the sequence name differs per entity), but `getId()`/`setId()` are
  abstract on `AbstractEntity` so generic code (`GenericRepository`,
  `GenericService`) can work with any entity type.
- `creationDate` / `modificationDate` — set automatically via `@PrePersist`/
  `@PreUpdate`. Don't add your own `createdAt`-style field; use these.
- `active` (`Boolean`, defaults `true`) — the soft-delete flag `GenericRepository`
  filters on. `deleteById`/`delete` flip it to `false` instead of issuing a
  real `DELETE`.
- `equals`/`hashCode` based on `getId()` — don't override per entity.

Each entity is `@Audited` (Hibernate Envers): every insert/update/delete is
recorded in a `<table>_aud` row linked to `revinfo`. If you add a new
`@Audited` entity, you must also add its `_aud` table and sequence to a
Liquibase changeset — Envers does **not** create it automatically under
`ddl-auto=validate` (see `framework/perishrescue-persistence/src/main/resources/db/changelog/changes/0010-*`
for the pattern, and the commit history for how the exact column set was
derived from a real Hibernate schema dump rather than guessed).

Entities are plain JavaBeans (getters + setters) — they do **not** validate
their own invariants. That's a deliberate split from earlier drafts of this
project: structural/format checks belong to a `BusinessValidator` (see
below), not to the entity or its builder.

## Builders

Each entity has a companion builder in `domain.builders` (e.g.
`ConsumerBuilder` for `Consumer`), a plain fluent assembler with **no
validation** — it only calls setters. `Entity.builder()` is a static factory
delegating to it. When a field needs a sensible default (e.g. `Product`'s
`currentPrice` defaulting to `originalPrice`), that default lives in the
builder's `build()` method as a plain conditional, not as thrown validation.

## DTOs and mappers

- DTOs live in `domain.dtos`, one per aggregate (e.g. `ConsumerDTO`), plus
  standalone request/response shapes when an operation doesn't map 1:1 to
  an entity (e.g. `LoginRequest`). Bean-validation annotations
  (`@NotBlank`, `@Email`, …) go directly on the DTO's record components —
  that's what `@Valid @RequestBody` in a controller validates.
- A DTO never carries a secret back out. `ConsumerDTO.password()` carries
  the *raw* password on the way in (register); `ConsumerMapper.toDto()`
  always sets it to `null` on the way out. Follow this pattern for any
  future secret-bearing field.
- Mappers live in `domain.mappers`, implement `DTOMapper<E, D>`
  (`toEntity`/`toDto`), and are hand-written `@Component`s — no MapStruct.

## Repositories

`persistence.repositories.GenericRepository<T extends AbstractEntity>`
extends Spring Data's `JpaRepository<T, Long>` and overrides the read/delete
methods to respect the `active` soft-delete flag (`findAll`, `findById`,
`deleteById`, `delete`, `deleteAll`), plus adds `findByIdAndActive`,
`findAllActiveAndInactive`, `reactive`, `countActive`.

A concrete repository (e.g. `ConsumerRepository`) is a one-liner:

```java
@Repository
public interface ConsumerRepository extends GenericRepository<Consumer> {
    Optional<Consumer> findByEmail(String email); // add only what you actually use
}
```

Don't pre-declare finder methods nobody calls yet — add them when the
service that needs them is written.

## Services

`business.services.GenericService<E, D>` wraps a `GenericRepository<E>` +
`DTOMapper<E, D>` + a bean `Validator` + `MessageUtils`, giving
`save`/`update`/`saveAll`/`delete`/`deleteById`/`findById`/
`findByIdAndActive`/`findAll` (with and without paging)/`reactive` for free.

A concrete service (e.g. `ConsumerService`) extends it, injects the
concrete repository/mapper/business validator it needs, and **overrides**
`save`/`update`/etc. whenever the operation needs more than "map DTO →
validate → persist" — see `ConsumerService.save()` for the pattern (hash
the password, then delegate to the validator, then persist) and
`ConsumerService.login()` for a bespoke method that isn't part of the
generic CRUD surface at all.

## Business validators

`business.validation.BusinessValidator<T extends AbstractEntity>` extends
`core.validation.Validator<T>`, adding `validateOperation(T entity, BusinessOperation operation)`.
A concrete validator (e.g. `ConsumerBusinessValidator`) extends
`core.validation.AbstractValidator<T>`:

- `doValidate(entity)` runs the bean validator over the entity and turns
  every `ConstraintViolation` into an `addError(...)` call, then runs
  whatever cross-entity checks need a repository (e.g. email uniqueness).
- `validate(entity)` (inherited) and `validateOperation(entity, operation)`
  both clear accumulated errors, call `doValidate`, and throw a
  `core.validation.exception.ValidationException` carrying every error at
  once if any were recorded.
- Uniqueness checks that exclude the entity's own row use
  `Objects.equals(existing.getId(), entity.getId())` — **never**
  `existing.getId().equals(...)` directly, which throws `NullPointerException`
  for an entity that hasn't been persisted yet (`id == null`).

## REST layer

- **Response envelope**: every endpoint returns
  `ApiResponse<T>(T data, String message, boolean success, MessageCode code)`.
  On failure, `data` is an `ApiError` (`status`, `message`, `messageCode`,
  `subErrors`, `timestamp`).
- **Errors**: `rest.exception.RestExceptionHandler` (`@RestControllerAdvice`)
  maps every exception type in play to this shape — the domain hierarchy
  (`EntityNotFoundException`→404, `DuplicateEntityException`→409,
  `BusinessRuleViolationException`→422), `ValidationException`→422 (with
  one `ApiSubError` per failed rule), bean-validation failures (`@Valid` →
  `MethodArgumentNotValidException`→400, thrown directly →
  `ConstraintViolationException`→400), `ObjectOptimisticLockingFailureException`→409,
  and the generic 401/403/500 fallbacks. Add a handler here for any new
  exception type a use case introduces — never `try/catch` in a controller.
- **Security**: stateless JWT only (`rest.security`). `JwtAuthenticationFilter`
  populates the `SecurityContext` from a valid `Authorization: Bearer <token>`;
  `SecurityConfig` `permitAll()`s registration/login/Swagger routes and
  requires authentication everywhere else; per-route role checks
  (`hasRole("ESTABLISHMENT")`/`hasRole("CONSUMER")`) belong on each
  controller method via `@PreAuthorize` (`@EnableMethodSecurity` is on),
  not centralized in `SecurityConfig`. `RestAuthenticationEntryPoint`/
  `RestAccessDeniedHandler` write the 401/403 JSON directly — they run at
  the filter level, before Spring MVC, so they build their **own**
  `ObjectMapper` (with `JavaTimeModule` registered and
  `WRITE_DATES_AS_TIMESTAMPS` disabled to match the rest of the API) rather
  than injecting one — no `ObjectMapper` bean is available for injection in
  this Spring Boot version.
- **Documentation**: every controller/DTO carries `@Tag`/`@Operation`/
  bean-validation annotations; Swagger UI authenticates via the `bearerAuth`
  JWT scheme configured in `rest.config.OpenApiConfig`.
- **Locale**: `FoodRescueApplication.main()` (in the instance) forces `Locale.setDefault(Locale.US)`
  so bean-validation messages stay in English regardless of the host
  machine's locale — don't remove it.

## How to add a new use case

1. **Entity** (if new): add it under `domain.entities` extending
   `AbstractEntity`, with its own `@Id`/`@SequenceGenerator`, `@Audited`.
   Add its builder under `domain.builders`.
2. **Migration**: add a Liquibase changeset for the table + sequence, and
   another for its `_aud` table (see §Entities above).
3. **Repository**: add a `GenericRepository<Entity>` subinterface under
   `persistence.repositories`, with only the finder methods you need now.
4. **DTO + mapper**: add the DTO under `domain.dtos` (bean-validation
   annotations on its fields) and the mapper under `domain.mappers`.
5. **Business validator** (if the entity has real invariants beyond bean
   validation, e.g. uniqueness): add it under `business.validation.validators`.
6. **Service**: add it under `business.services`, extending `GenericService`,
   overriding whatever operations need custom logic.
7. **Controller**: add it under `rest.controller`, with Swagger annotations
   and `@PreAuthorize` where a role check applies.
8. **Exceptions**: if a new failure mode doesn't map to an existing
   exception, add the exception (reuse the `domain.exception` hierarchy
   where it fits) and a handler in `RestExceptionHandler`.
9. **Tests**: unit-test the business validator and service (mock the
   repository), and the controller's new exception mappings if you added any.
