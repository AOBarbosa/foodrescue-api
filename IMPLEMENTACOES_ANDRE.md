# Documentação Técnica: Implementações de André Barbosa (`@AOBarbosa`) e Arquitetura de Exceções

Este documento detalha **exatamente o que foi feito e como foi construído** em cada uma das entregas implementadas por **André de Oliveira Barbosa (`@AOBarbosa`)** no projeto **FoodRescue API**, além de explicar de ponta a ponta **como as exceções são lançadas, propagadas e tratadas em cada camada**.

> [!NOTE]
> **Atualização da Fase 2 (framework PerishRescue).** Este documento foi escrito antes da
> refatoração em framework + instância. Os links já apontam para os arquivos atuais, mas o
> texto mantém os nomes originais. Correspondência:
>
> | Nome antigo | Nome atual |
> |---|---|
> | módulos `core`, `domain`, `persistence`, `business`, `rest` | `framework/perishrescue-*` (+ instância em `instances/foodrescue`) |
> | pacote `br.com.seudominio.foodrescue.*` | `br.com.seudominio.perishrescue.*` |
> | `Establishment*` | `Offerer*` |
> | `Consumer*` | `Beneficiary*` |
> | `OfferOrder*` | `Reservation*` |
> | `Product` / `ProductService` | `PerishableResource` (instância: `FoodItem`) / `ResourceService` |
> | `WeekdayHourlyAverageForecastStrategy` | `HistoricalAverageForecastStrategy` |
> | `GeminiClient`, `GeminiException`, `GeminiDemandForecastStrategy`, `HistoricalAverageForecastStrategy` no módulo `business` | movidos para a instância (`instances/foodrescue`, pacotes `foodrescue.ai` e `foodrescue.forecast`): o framework só define a interface `DemandForecastStrategy` (E8) |
> | `@Primary` + `@ConditionalOnProperty(app.forecast.provider)` | `FoodRescueStrategiesConfiguration` escolhe a estratégia por `foodrescue.forecast.provider` (`gemini`, com a histórica de reserva, ou `historical`) |
> | `app.ai.gemini.*` / `app.forecast.*` / `app.discount.*` / `app.surplus.*` | `foodrescue.gemini.*`, `foodrescue.forecast.provider`, `foodrescue.recommendation.*`, `foodrescue.surplus.*` (instância) e `perishrescue.forecast.*`, `perishrescue.recommendation.ttl-hours`, `perishrescue.surplus.*` (núcleo) |
>
> Veja o [CHANGELOG](CHANGELOG.md) para o resumo das mudanças.

---

## Parte 1: Arquitetura de Tratamento de Exceções (Por Camada)

O projeto é dividido em **5 módulos Maven** com direção estrita de dependência:
`rest → business → persistence → domain → core`

> [!IMPORTANT]
> **Regra de Ouro da Arquitetura:** Nenhum Controller possui blocos `try/catch`. As exceções nascem nas camadas internas (`core`, `domain`, `business`, `persistence`) com semântica de negócio ou validação, e são traduzidas para HTTP **exclusivamente** na camada `rest` pelo [`RestExceptionHandler`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/exception/RestExceptionHandler.java) (ou pelos filtros de segurança antes de chegar ao Spring MVC).

```mermaid
flowchart TD
    subgraph Core["Camada 1: core"]
        VE["ValidationException (acumula ValidationError)"]
    end

    subgraph Domain["Camada 2: domain"]
        DE["DomainException (abstrata)"]
        ENF["EntityNotFoundException"]
        DUP["DuplicateEntityException"]
        BRV["BusinessRuleViolationException"]
        DE --> ENF
        DE --> DUP
        DE --> BRV
    end

    subgraph Business["Camada 4: business"]
        GE["GeminiException (capturada internamente com fallback)"]
        BV["BusinessValidator -> lança ValidationException"]
        SVC["Services -> lançam DomainException / ValidationException"]
    end

    subgraph Persistence["Camada 3: persistence / JPA"]
        OPT["ObjectOptimisticLockingFailureException (@Version)"]
    end

    subgraph Rest["Camada 5: rest"]
        SEC["RestAuthenticationEntryPoint (401) / RestAccessDeniedHandler (403)"]
        REH["RestExceptionHandler (@RestControllerAdvice)"]
        ENV["Envelope JSON: ApiResponse + ApiError + ApiSubError"]
    end

    VE --> REH
    ENF --> REH
    DUP --> REH
    BRV --> REH
    OPT --> REH
    REH --> ENV
```

### 1.1. Onde cada Exceção vive, onde é lançada e onde é tratada

| Camada onde a classe da Exceção está definida | Classe da Exceção | Onde ela é lançada (Quem dispara) | Onde ela é capturada / tratada | Status HTTP e `MessageCode` |
| :--- | :--- | :--- | :--- | :--- |
| **`core`** | [`ValidationException`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/validation/exception/ValidationException.java) | Lançada na camada **`business`** pelos validadores que herdam de [`AbstractValidator`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/validation/AbstractValidator.java) (ex.: [`EstablishmentBusinessValidator`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/validation/validators/OffererBusinessValidator.java), [`ConsumerBusinessValidator`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/validation/validators/BeneficiaryBusinessValidator.java), [`OfferOrderBusinessValidator`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/validation/validators/ReservationBusinessValidator.java)) e também na camada **`core`** pelos Value Objects ([`Money`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/money/Money.java), [`Percentage`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/percentage/Percentage.java)). | Camada **`rest`**: [`RestExceptionHandler.handleValidationException`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/exception/RestExceptionHandler.java) | **422 Unprocessable Entity** (`VALIDATION_ERROR`) + lista de [`ApiSubError`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/dtos/ApiSubError.java) com cada campo inválido e código específico |
| **`domain`** | [`EntityNotFoundException`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/exception/EntityNotFoundException.java) *(estende [`DomainException`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/exception/DomainException.java))* | Lançada na camada **`business`** pelos Services quando um ID não existe, está inativo (`active = false`) ou pertence a outro estabelecimento/consumidor (isolamento multi-tenant). | Camada **`rest`**: [`RestExceptionHandler.handleEntityNotFound`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/exception/RestExceptionHandler.java) | **404 Not Found** (`ENTITY_NOT_FOUND`) |
| **`domain`** | [`DuplicateEntityException`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/exception/DuplicateEntityException.java) *(estende [`DomainException`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/exception/DomainException.java))* | Disponível na camada **`domain`** para conflitos diretos de unicidade em serviços. | Camada **`rest`**: [`RestExceptionHandler.handleDuplicateEntity`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/exception/RestExceptionHandler.java) | **409 Conflict** (`DUPLICATE_ENTITY`) |
| **`domain`** | [`BusinessRuleViolationException`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/exception/BusinessRuleViolationException.java) *(estende [`DomainException`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/exception/DomainException.java))* | Lançada na camada **`business`** quando uma pré-condição ou invariante de fluxo falha (ex.: credenciais de login inválidas, histórico de vendas insuficiente para prever demanda, oferta expirada ou sem saldo). | Camada **`rest`**: [`RestExceptionHandler.handleBusinessRuleViolation`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/exception/RestExceptionHandler.java) | **422 Unprocessable Entity** (`BUSINESS_RULE_VIOLATION`) |
| **`business`** | [`GeminiException`](instances/foodrescue/src/main/java/br/com/seudominio/foodrescue/ai/GeminiException.java) | Lançada por [`GeminiClient.generateJson`](instances/foodrescue/src/main/java/br/com/seudominio/foodrescue/ai/GeminiClient.java) quando a API do Google Gemini falha (timeout, erro HTTP 4xx/5xx ou JSON inválido). | **Capturada na própria camada `business`** dentro das Strategies de IA (ex.: [`GeminiDemandForecastStrategy.forecast`](instances/foodrescue/src/main/java/br/com/seudominio/foodrescue/forecast/GeminiDemandForecastStrategy.java)), acionando o *fallback* estatístico sem derrubar a requisição do usuário! | **Não vaza para HTTP** (degradação graciosa com log `WARN` e retorno `200 OK` via algoritmo determinístico) |
| **Spring / Jakarta (`rest` & `business`)** | `MethodArgumentNotValidException` | Lançada pelo Spring MVC na camada **`rest`** quando um DTO de entrada anotado com `@Valid @RequestBody` falha nas anotações `@NotBlank`, `@Email`, `@Positive`, etc. | Camada **`rest`**: [`RestExceptionHandler.handleMethodArgumentNotValid`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/exception/RestExceptionHandler.java) | **400 Bad Request** (`VALIDATION_ERROR`) + `subErrors` por campo (sem vazar o valor rejeitado) |
| **Jakarta Validation** | `ConstraintViolationException` | Lançada na camada **`business`** pelo método [`GenericService.validate`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/services/GenericService.java) quando a validação Bean Validation é invocada diretamente na entidade. | Camada **`rest`**: [`RestExceptionHandler.handleConstraintViolation`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/exception/RestExceptionHandler.java) | **400 Bad Request** (`CONSTRAINT_VIOLATION`) |
| **Spring Web (`rest`)** | `HttpMessageNotReadableException` | Lançada na camada **`rest`** pelo Jackson quando o corpo JSON está malformado, vazio ou possui valor de Enum desconhecido. | Camada **`rest`**: [`RestExceptionHandler.handleHttpMessageNotReadable`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/exception/RestExceptionHandler.java) | **400 Bad Request** (`INVALID_PAYLOAD`) — omite `ex.getMessage()` por segurança para não refletir payload malicioso |
| **Spring ORM / JPA (`persistence`)** | `ObjectOptimisticLockingFailureException` | Lançada na camada **`persistence`** pelo Hibernate/JPA quando duas transações concorrentes tentam atualizar a mesma linha versionada com `@Version` (ex.: duas reservas simultâneas para a última unidade de uma [`Offer`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/entities/Offer.java)). | Camada **`rest`**: [`RestExceptionHandler.handleOptimisticLockingFailure`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/exception/RestExceptionHandler.java) | **409 Conflict** (`OPTIMISTIC_LOCK_CONFLICT`) |
| **Spring Security (`rest`)** | `AuthenticationException` / `AccessDeniedException` | 1) **Nos filtros (antes do Controller):** token JWT ausente/inválido/expirado ou falta de permissão na rota.<br>2) **No método do Controller:** falha na expressão `@PreAuthorize(...)` (ex.: tentar editar outro estabelecimento ou acessar rota de `ROLE_CONSUMER` sendo `ROLE_ESTABLISHMENT`). | 1) Filtro: [`RestAuthenticationEntryPoint`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/security/RestAuthenticationEntryPoint.java) (401) e [`RestAccessDeniedHandler`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/security/RestAccessDeniedHandler.java) (403).<br>2) Controller: [`RestExceptionHandler.handleAccessDenied`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/exception/RestExceptionHandler.java) (403) / `handleAuthentication` (401). | **401 Unauthorized** (`UNAUTHORIZED`) / **403 Forbidden** (`ACCESS_DENIED`) |
| **Qualquer camada** | `Exception` (Fallback Geral) | Qualquer erro inesperado não mapeado acima (`NullPointerException`, queda de banco, etc.). | Camada **`rest`**: [`RestExceptionHandler.handleGenericException`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/exception/RestExceptionHandler.java) | **500 Internal Server Error** (`INTERNAL_ERROR`) — grava stacktrace no log de erro do servidor, mas retorna mensagem genérica segura ao cliente |

### 1.2. Como funciona o Envelope Padronizado de Erro (`ApiResponse` + `ApiError` + `ApiSubError`)

Toda resposta da API (sucesso ou erro) usa o record [`ApiResponse<T>`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/dtos/ApiResponse.java):
- **Em caso de sucesso:** `data` contém o DTO de resposta, `success = true`, `message` descritiva e `code = null`.
- **Em caso de erro:** `success = false`, `code` recebe o enum [`MessageCode`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/helpers/MessageCode.java) correspondente, e `data` recebe um objeto [`ApiError`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/dtos/ApiError.java) contendo `status`, `timestamp`, `message`, `messageCode` e, quando aplicável, a lista `subErrors` ([`ApiSubError`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/dtos/ApiSubError.java)).

> [!TIP]
> **Por que `ValidationException` acumula erros em vez de parar no primeiro?**
> Nos validadores de negócio que estendem [`AbstractValidator<T>`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/validation/AbstractValidator.java), o método `doValidate(entity)` executa **todas** as regras (Bean Validation + formato de CNPJ + unicidade de CNPJ + unicidade de e-mail) adicionando falhas na lista `errors` via `addError(...)`. Ao final, se `!errors.isEmpty()`, uma única [`ValidationException`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/validation/exception/ValidationException.java) é lançada carregando todos os [`ValidationError`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/validation/ValidationError.java) de uma só vez. Assim, o cliente recebe todos os campos problemáticos em uma única resposta HTTP 422.

---

## Parte 2: Detalhamento por Entrega (O que foi feito e Como foi feito)

---

### Entrega 0: PR #14 — Bootstrap de CI/CD e Fluxo de Branches (`develop` → `main`)

* **O que foi feito:**
  Configuração inicial do pipeline de Integração Contínua no GitHub Actions (`.github/workflows/ci.yml`) e definição da estratégia de branches (`feature/*` → `develop` → `main`) em [`CONTRIBUTING.md`](CONTRIBUTING.md).
* **Como foi feito:**
  Foi configurado um workflow automatizado que executa o build Maven (`mvn clean verify`) com Java 21 a cada Push ou Pull Request, garantindo que nenhum código com falha de compilação ou teste quebrado seja integrado.

---

### Entrega 1: Issue #1 (PR #15) — `[ARCH]` Fundação Arquitetural: Camadas, Portas e Convenções SOLID

Esta foi a maior entrega estrutural do projeto (**104 arquivos, +6.137 linhas**), responsável por criar o alicerce para todos os Casos de Uso (`UC01` a `UC12`), além de entregar uma fatia vertical completa de ponta a ponta (cadastro e login de **Consumidor**).

#### O que foi feito e como foi implementado em cada camada:

1. **Módulo `core` (Blocos básicos independentes de domínio):**
   * **Value Objects Imutáveis:**
     * [`Money`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/money/Money.java): encapsula `BigDecimal` com escala fixa de 2 casas decimais (`RoundingMode.HALF_UP`), operações aritméticas seguras (`add`, `subtract`, `multiply`, `applyDiscount`) e validação de não-negatividade.
     * [`Percentage`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/percentage/Percentage.java): representa percentuais entre `0` e `100` e converte para fator decimal.
   * **Abstração de Tempo ([`TimeProvider`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/time/TimeProvider.java) e [`SystemTimeProvider`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/time/SystemTimeProvider.java)):** permite injetar o relógio nos serviços para que regras dependentes de horário (como validade de ofertas e janelas de previsão de demanda) sejam 100% determinísticas nos testes unitários.
   * **Framework de Validação ([`Validator`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/validation/Validator.java), [`AbstractValidator`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/validation/AbstractValidator.java), [`BusinessOperation`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/validation/BusinessOperation.java), [`ValidationError`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/validation/ValidationError.java), [`ValidationException`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/validation/exception/ValidationException.java)):** implementa o padrão *Notification* para acumular múltiplos erros de validação antes de lançar a exceção.

2. **Módulo `domain` (Entidades, Builders, Conversores JPA, Mappers e Exceções):**
   * **Superclasse [`AbstractEntity`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/entities/AbstractEntity.java):** define `creationDate`, `modificationDate` (preenchidos via `@PrePersist` / `@PreUpdate`), flag `active = true` para **Soft Delete** (exclusão lógica) e `equals`/`hashCode` baseados em `getId()`.
   * **Entidades e Builders Fluentes:** foram modeladas todas as entidades centrais ([`Establishment`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/entities/Offerer.java), [`Product`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/entities/PerishableResource.java), [`Sale`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/entities/Sale.java), [`Offer`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/entities/Offer.java), [`Consumer`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/entities/Beneficiary.java), [`OfferOrder`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/entities/Reservation.java), [`AiRecommendation`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/entities/AiRecommendation.java)) anotadas com `@Audited` do Hibernate Envers, junto com seus respectivos Builders em `domain.builders` e conversores JPA ([`MoneyConverter`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/converter/MoneyConverter.java) e [`PercentageConverter`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/converter/PercentageConverter.java)).
   * **Contrato [`DTOMapper<E, D>`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/mappers/DTOMapper.java):** interface genérica para conversão bidirecional `toEntity` / `toDto` sem dependência de bibliotecas de reflexão/geração de código.

3. **Módulo `persistence` (Repositório Genérico com Soft Delete e Migrações Liquibase + Envers):**
   * **[`GenericRepository<T>`](framework/perishrescue-persistence/src/main/java/br/com/seudominio/perishrescue/persistence/repositories/GenericRepository.java):** estende `JpaRepository<T, Long>` e sobrescreve `findAll`, `findById`, `deleteById` e `delete` com queries JPQL customizadas (`UPDATE #{#entityName} e SET e.active = false WHERE e.id = ?1`). Assim, nenhuma exclusão apaga fisicamente registros do banco, preservando integridade histórica.
   * **Migrações Liquibase (`0001` a `0010`):** criação versionada de todas as sequences, tabelas de domínio, tabela `revinfo` e todas as tabelas de auditoria `*_aud` do Hibernate Envers compatíveis com `spring.jpa.hibernate.ddl-auto=validate`.

4. **Módulo `business` (Serviço Genérico, Validador de Negócio e `ConsumerService`):**
   * **[`GenericService<E, D>`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/services/GenericService.java):** encapsula operações padrão de CRUD (`save`, `update`, `findById`, `findAll`, `deleteById`, `reactive`) integrando repositório, mapper e validação.
   * **[`ConsumerService`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/services/BeneficiaryService.java) e [`ConsumerBusinessValidator`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/validation/validators/BeneficiaryBusinessValidator.java):** implementação completa do registro (com hash BCrypt da senha e validação de e-mail único) e login de consumidor.

5. **Módulo `rest` (Segurança JWT Stateless, Tratamento Global de Erros e Swagger):**
   * **Autenticação JWT ([`JwtTokenProvider`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/security/JwtTokenProvider.java), [`JwtAuthenticationFilter`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/security/JwtAuthenticationFilter.java), [`SecurityConfig`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/security/SecurityConfig.java)):** geração e validação de tokens HMAC-SHA256 carregando o ID do usuário, e-mail e `UserRole` (`ESTABLISHMENT` ou `CONSUMER`) no [`AuthenticatedPrincipal`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/security/AuthenticatedPrincipal.java).

---

### Entrega 2: Issue #2 (PR #16) — `[UC01]` Cadastrar Estabelecimento

Implementação completa do ciclo de vida do **Estabelecimento** (registro, autenticação JWT, listagem pública, consulta por ID, atualização do próprio perfil e desativação de conta).

#### O que foi feito:
1. Criação dos DTOs [`EstablishmentDTO`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/dtos/OffererDTO.java) e [`EstablishmentUpdateDTO`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/dtos/OffererUpdateDTO.java) e do [`EstablishmentMapper`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/mappers/OffererMapper.java).
2. Implementação das consultas `findByCnpj` e `findByEmail` no [`EstablishmentRepository`](framework/perishrescue-persistence/src/main/java/br/com/seudominio/perishrescue/persistence/repositories/OffererRepository.java).
3. Implementação do [`EstablishmentBusinessValidator`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/validation/validators/OffererBusinessValidator.java) e do [`EstablishmentService`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/services/OffererService.java).
4. Extração da orquestração de token JWT para o [`EstablishmentAuthenticationService`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/security/OffererAuthenticationService.java) e exposição dos endpoints no [`EstablishmentController`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/controller/OffererController.java).

#### Como foi feito:
* **Normalização e Proteção de Segredos no [`EstablishmentMapper`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/mappers/OffererMapper.java):**
  * Ao converter DTO → Entidade, o CNPJ é automaticamente higienizado (`cnpj.replaceAll("\\D", "")`), removendo pontos, barras e traços antes de validar ou persistir.
  * Ao converter Entidade → DTO (`toDto`), o campo `password` é sempre preenchido com `null`, garantindo que o hash da senha jamais saia na resposta JSON.
* **Algoritmo Módulo 11 de CNPJ e Unicidade no [`EstablishmentBusinessValidator`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/validation/validators/OffererBusinessValidator.java):**
  * Valida se o CNPJ contém exatamente 14 dígitos numéricos, rejeita sequências repetidas (como `00000000000000` ou `11111111111111`) e calcula os 2 dígitos verificadores usando os pesos oficiais do Módulo 11 (`FIRST_CHECK_DIGIT_WEIGHTS` e `SECOND_CHECK_DIGIT_WEIGHTS`). Se inválido, adiciona o erro `INVALID_CNPJ_FORMAT`.
  * Verifica unicidade de CNPJ (`CNPJ_ALREADY_EXISTS`) e e-mail (`EMAIL_ALREADY_EXISTS`) usando `.filter(existing -> !Objects.equals(existing.getId(), establishment.getId()))`, permitindo que o próprio estabelecimento atualize seu perfil (`UPDATE`) mantendo seu CNPJ/e-mail sem acusar falso positivo de duplicidade e sem risco de `NullPointerException` quando `id == null` (`CREATE`).
* **Controle de Acesso por Ownership no [`EstablishmentController`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/controller/OffererController.java):**
  * Rotas `POST /establishments`, `POST /establishments/login`, `GET /establishments` e `GET /establishments/{id}` são públicas.
  * Rotas `PUT /establishments/{id}` e `DELETE /establishments/{id}` são protegidas por `@PreAuthorize("hasRole('ESTABLISHMENT') and authentication.principal.id == #id")`, garantindo no nível de método que um estabelecimento autenticado só possa alterar ou desativar a sua própria conta (caso tente alterar outro ID, o Spring Security lança `AccessDeniedException` → **HTTP 403**).

---

### Entrega 3: Issue #6 (PR #19) — `[UC05]` Prever Demanda com IA (Gemini)

Implementação do motor de previsão de demanda de produtos até o horário de fechamento do estabelecimento, combinando **cálculo estatístico por faixa horária/dia da semana** com **Inteligência Artificial generativa (Google Gemini)** e mecanismo de *fallback* transparente.

```mermaid
sequenceDiagram
    participant C as DemandForecastController
    participant S as DemandForecastService
    participant E as ForecastEligibilityChecker
    participant G as GeminiDemandForecastStrategy (@Primary)
    participant W as WeekdayHourlyAverageForecastStrategy
    participant AI as GeminiClient (Google Gemini API)
    participant R as DemandForecastRepository

    C->>S: predictDemand(productId, establishmentId)
    S->>S: findProductOwnedBy(productId, establishmentId)
    S->>E: isEligible(salesHistory últimas N semanas)
    alt Histórico < mínimo (ex: < 3 vendas)
        E-->>S: false
        S-->>C: lança BusinessRuleViolationException (HTTP 422)
    end
    S->>G: forecast(ForecastContext)
    G->>W: forecast(context) [Calcula baseline estatístico]
    W-->>G: ForecastResult (baseline)
    alt Gemini configurado e antes do horário de fechamento
        G->>AI: generateJson(prompt + baseline, RESPONSE_SCHEMA)
        alt Sucesso na API Gemini
            AI-->>G: JSON {predictedQuantity, confidence, rationale}
            G-->>S: ForecastResult (source: "gemini:<model>", clamped [0..stock])
        else Erro / Timeout / 5xx na API Gemini (GeminiException)
            AI-->>G: lança GeminiException
            G-->>S: Retorna baseline estatístico (Fallback seguro!)
        end
    else Sem chave Gemini ou após fechamento
        G-->>S: Retorna baseline estatístico
    end
    S->>R: save(DemandForecast)
    S-->>C: DemandForecastResponse (HTTP 200)
```

#### O que foi feito:
1. Modelagem da entidade auditada [`DemandForecast`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/entities/DemandForecast.java), builder [`DemandForecastBuilder`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/builders/DemandForecastBuilder.java), enum [`ForecastConfidence`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/enums/ForecastConfidence.java) (`LOW`, `MEDIUM`, `HIGH`), DTO [`DemandForecastResponse`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/dtos/DemandForecastResponse.java), mapper [`DemandForecastMapper`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/mappers/DemandForecastMapper.java) e migração Liquibase `0011-create-demand-forecasts-table.xml` (incluindo tabela de auditoria `demand_forecasts_aud`).
2. Criação do cliente HTTP reutilizável [`GeminiClient`](instances/foodrescue/src/main/java/br/com/seudominio/foodrescue/ai/GeminiClient.java) (projetado para servir também aos casos de uso futuros de IA, como UC07 e UC10).
3. Implementação do padrão **Strategy** via [`DemandForecastStrategy`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/forecast/DemandForecastStrategy.java) com duas implementações: [`WeekdayHourlyAverageForecastStrategy`](instances/foodrescue/src/main/java/br/com/seudominio/foodrescue/forecast/HistoricalAverageForecastStrategy.java) e [`GeminiDemandForecastStrategy`](instances/foodrescue/src/main/java/br/com/seudominio/foodrescue/forecast/GeminiDemandForecastStrategy.java).
4. Criação do verificador de elegibilidade [`ForecastEligibilityChecker`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/forecast/ForecastEligibilityChecker.java), do orquestrador [`DemandForecastService`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/services/DemandForecastService.java) e do [`DemandForecastController`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/controller/DemandForecastController.java).

#### Como foi feito:
* **Verificação de Elegibilidade ([`ForecastEligibilityChecker`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/forecast/ForecastEligibilityChecker.java)):**
  * Antes de calcular a previsão, o [`DemandForecastService`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/services/DemandForecastService.java) busca as vendas do produto nas últimas `lookbackWeeks` (padrão: 4 semanas). Se o número de vendas for menor que o mínimo exigido (padrão: 3 vendas), lança [`BusinessRuleViolationException`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/exception/BusinessRuleViolationException.java) (retornando **HTTP 422**).
* **Estratégia Estatística ([`WeekdayHourlyAverageForecastStrategy`](instances/foodrescue/src/main/java/br/com/seudominio/foodrescue/forecast/HistoricalAverageForecastStrategy.java)):**
  * Filtra os dias passados que caíram no **mesmo dia da semana de hoje** (ex.: todas as terças-feiras anteriores) e soma apenas as unidades vendidas dentro da **mesma janela de horário restante hoje** (de `now` até `closingAt`, padrão `22:00`), incluindo dias sem venda no cálculo da média como zero.
  * Define a confiança automaticamente pela amostra de dias observados (`>= 4` dias → `HIGH`, `>= 2` dias → `MEDIUM`, `< 2` → `LOW`) e limita (`Math.min`) a previsão ao estoque disponível atual.
* **Estratégia com IA e Fallback Resiliente ([`GeminiDemandForecastStrategy`](instances/foodrescue/src/main/java/br/com/seudominio/foodrescue/forecast/GeminiDemandForecastStrategy.java)):**
  * Anotada com `@Primary` e `@ConditionalOnProperty(name = "app.forecast.provider", havingValue = "gemini")`.
  * Executa primeiro a estratégia estatística para obter a estimativa de referência (`baseline`).
  * Monta um prompt estruturado em português contendo o resumo diário de vendas do produto e a referência estatística, exigindo do Gemini uma saída JSON estrita validada via `responseSchema` (`predictedQuantity`, `confidence`, `rationale`).
  * Faz o *clamp* do valor retornado pela IA para o intervalo `[0, currentStock]` (`Math.clamp`) e, caso `GeminiClient` lance [`GeminiException`](instances/foodrescue/src/main/java/br/com/seudominio/foodrescue/ai/GeminiException.java) ou retorne dados inválidos, captura a exceção, registra um `LOGGER.warn` e retorna o `baseline` estatístico sem interromper a operação.

#### Por que o padrão Strategy foi escolhido para o `DemandForecast`?

A adoção do padrão de projeto comportamental **Strategy** através da interface [`DemandForecastStrategy`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/forecast/DemandForecastStrategy.java) (recebendo um [`ForecastContext`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/forecast/ForecastContext.java) e devolvendo um [`ForecastResult`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/forecast/ForecastResult.java)) atende diretamente a **5 requisitos arquiteturais e princípios SOLID**:

1. **Inversão de Dependência (DIP) e Responsabilidade Única (SRP):**
   * O [`DemandForecastService`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/services/DemandForecastService.java) tem apenas a responsabilidade de **orquestrar** o caso de uso (validar ownership do produto, buscar o histórico no `SaleRepository`, checar elegibilidade no `ForecastEligibilityChecker` e persistir a entidade `DemandForecast`).
   * Ele **não sabe como** a previsão é calculada nem se existe chamada HTTP externa para o Google Gemini ou cálculo matemático local. Ele depende apenas da abstração `DemandForecastStrategy`.
2. **Princípio Aberto-Fechado (OCP — Open/Closed Principle):**
   * O sistema fica **aberto para extensão e fechado para modificação**: se no futuro for necessário adicionar um novo algoritmo (por exemplo, média móvel ponderada, regressão linear ou outro provedor de LLM como OpenAI/Claude), basta criar uma nova classe implementando `DemandForecastStrategy` sem alterar uma única linha do `DemandForecastService`.
3. **Troca Dinâmica via Configuração (`@ConditionalOnProperty` + `@Primary`):**
   * Em ambientes sem chave de API (como CI/CD, testes automatizados ou desenvolvimento local offline), basta configurar `app.forecast.provider=weekday-hourly-average` (ou omitir a chave) e o Spring injeta automaticamente a [`WeekdayHourlyAverageForecastStrategy`](instances/foodrescue/src/main/java/br/com/seudominio/foodrescue/forecast/HistoricalAverageForecastStrategy.java).
   * Em produção/demonstração (`app.forecast.provider=gemini`), o Spring ativa o bean [`GeminiDemandForecastStrategy`](instances/foodrescue/src/main/java/br/com/seudominio/foodrescue/forecast/GeminiDemandForecastStrategy.java) anotado com `@Primary`.
4. **Composição de Estratégias (Baseline + Fallback Transparente):**
   * Como ambas seguem o mesmo contrato (`ForecastContext` → `ForecastResult`), a `GeminiDemandForecastStrategy` consegue **compor/encapsular** a `WeekdayHourlyAverageForecastStrategy` com duas finalidades simultâneas:
     * **Ancoragem do Prompt (Reference Baseline):** a estimativa estatística é calculada primeiro e enviada dentro do prompt para o Gemini como linha de base numérica, reduzindo alucinações do modelo;
     * **Circuit Breaker / Fallback Gracioso:** se a API do Gemini estiver fora do ar, demorar além do timeout ou devolver erro HTTP 5xx, a estratégia de IA devolve imediatamente o `ForecastResult` estatístico já calculado, garantindo 100% de disponibilidade no endpoint.
5. **Testabilidade Isolada e Determinística:**
   * No [`DemandForecastServiceTest`](framework/perishrescue-business/src/test/java/br/com/seudominio/perishrescue/business/services/DemandForecastServiceTest.java), a estratégia é facilmente mockada para testar a orquestração do serviço.
   * No [`WeekdayHourlyAverageForecastStrategyTest`](instances/foodrescue/src/test/java/br/com/seudominio/foodrescue/forecast/HistoricalAverageForecastStrategyTest.java) e no [`GeminiDemandForecastStrategyTest`](instances/foodrescue/src/test/java/br/com/seudominio/foodrescue/forecast/GeminiDemandForecastStrategyTest.java), cada algoritmo é testado de forma pura e independente, sem precisar subir banco de dados ou contexto Spring.

---

### Entrega 4: Issue #11 (PR #26) — `[UC09]` Reservar/Comprar Produto em Oferta

Implementação do fluxo pelo qual um **Consumidor** autenticado reserva/compra unidades de uma oferta de excedente ativa (`Offer`), garantindo atomicidade transacional e proteção contra condição de corrida (*race condition* / *overselling*) sob alta concorrência.

#### O que foi feito:
1. Criação dos records [`ReserveOfferRequest`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/dtos/ReserveOfferRequest.java) e [`OfferOrderDTO`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/dtos/ReservationDTO.java) e do [`OfferOrderMapper`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/mappers/ReservationMapper.java).
2. Adição da query `findByConsumerIdAndActiveTrueOrderByCreationDateDesc` no [`OfferOrderRepository`](framework/perishrescue-persistence/src/main/java/br/com/seudominio/perishrescue/persistence/repositories/ReservationRepository.java).
3. Implementação do [`OfferOrderBusinessValidator`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/validation/validators/ReservationBusinessValidator.java) e do [`OfferOrderService`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/services/ReservationService.java), integrado ao [`OfferService.decreaseQuantity`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/services/OfferService.java).
4. Exposição dos endpoints `POST /offer-orders`, `GET /offer-orders` e `GET /offer-orders/{id}` no [`OfferOrderController`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/controller/ReservationController.java) (exclusivos para `ROLE_CONSUMER`).
5. Criação de testes unitários e de um teste de concorrência real com banco H2 e múltiplas threads ([`OfferOrderConcurrencyTest`](framework/perishrescue-business/src/test/java/br/com/seudominio/perishrescue/business/services/ReservationConcurrencyTest.java)).

#### Como foi feito:
* **Decremento Atômico e Encerramento Automático da Oferta:**
  * Ao chamar [`OfferOrderService.reserve`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/services/ReservationService.java), o serviço valida a existência do consumidor e delega a baixa de estoque para [`OfferService.decreaseQuantity(offerId, quantity)`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/services/OfferService.java) dentro da mesma transação `@Transactional`.
  * `decreaseQuantity` verifica:
    1. Se a oferta existe (senão lança [`EntityNotFoundException`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/exception/EntityNotFoundException.java) → **404**);
    2. Se `quantity > 0`, se `status == ACTIVE`, se `expiresAt > now` e se `availableQuantity >= quantity` (se qualquer um falhar, lança [`BusinessRuleViolationException`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/exception/BusinessRuleViolationException.java) → **422**);
    3. Subtrai a quantidade reservada e, caso `availableQuantity == 0`, muda imediatamente o status da oferta para `OfferStatus.CLOSED` (garantindo a invariante de que nenhuma oferta permanece ativa com saldo zero).
* **Controle de Concorrência com Optimistic Locking (`@Version`):**
  * A entidade [`Offer`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/entities/Offer.java) possui o campo `@Version private Long version`.
  * Quando dois consumidores tentam reservar simultaneamente as últimas unidades da mesma oferta em threads paralelas (testado em [`OfferOrderConcurrencyTest`](framework/perishrescue-business/src/test/java/br/com/seudominio/perishrescue/business/services/ReservationConcurrencyTest.java) usando `CountDownLatch`), a primeira transação incrementa a coluna `version` no commit. A segunda transação detecta a divergência de versão no banco e o Spring/JPA lança `ObjectOptimisticLockingFailureException`, fazendo rollback automático da segunda reserva e retornando **HTTP 409 Conflict** (`OPTIMISTIC_LOCK_CONFLICT`) via [`RestExceptionHandler`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/exception/RestExceptionHandler.java).
* **Isolamento de Dados do Consumidor:**
  * Em [`OfferOrderService.findByIdForConsumer`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/services/ReservationService.java), se um consumidor tentar consultar uma reserva cujo `consumer.id` não seja o seu próprio ID extraído do token JWT (`principal.id()`), o método lança [`EntityNotFoundException`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/exception/EntityNotFoundException.java) (**HTTP 404**), impedindo enumeração de pedidos de terceiros.
