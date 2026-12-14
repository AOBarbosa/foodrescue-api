# Auditoria Técnica: Lançamento de Exceções, Concorrência e Correções Propostas

Este documento registra a análise do comportamento do **FoodRescue API** sob **requisições concorrentes** e no **lançamento/tratamento de exceções**, destacando o que já está protegido e detalhando **4 problemas arquiteturais/concorrentes identificados**, com suas respectivas propostas de correção.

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
>
> Veja o [CHANGELOG](CHANGELOG.md) para o resumo das mudanças.

---

## 1. Visão Geral: O que já está protegido hoje

1. **Rollback Transacional Automático (`@Transactional` + `RuntimeException`):**
   * Todas as exceções de validação e domínio ([`ValidationException`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/validation/exception/ValidationException.java), [`EntityNotFoundException`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/exception/EntityNotFoundException.java), [`DuplicateEntityException`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/exception/DuplicateEntityException.java) e [`BusinessRuleViolationException`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/exception/BusinessRuleViolationException.java)) estendem `RuntimeException`.
   * Qualquer falha no meio de um método `@Transactional` nos Services desfaz todas as alterações pendentes no banco de dados.
2. **Reserva Concorrente de Ofertas (`UC09` — [`Offer`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/entities/Offer.java)):**
   * Possui `@Version private long version` mapeado no banco e testado com múltiplas threads em [`OfferOrderConcurrencyTest`](framework/perishrescue-business/src/test/java/br/com/seudominio/perishrescue/business/services/ReservationConcurrencyTest.java).
   * Conflitos simultâneos lançam `ObjectOptimisticLockingFailureException`, que o [`RestExceptionHandler`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/exception/RestExceptionHandler.java) converte em **HTTP 409 Conflict** (`OPTIMISTIC_LOCK_CONFLICT`).
3. **Falhas de Comunicação com a IA (`GeminiException`):**
   * Confinadas na camada `business` com *fallback* automático para o algoritmo estatístico, sem expor erros 500 ao cliente.

---

## 2. Problemas Identificados e Correções Propostas

> [!NOTE]
> **Situação atual:** os problemas 1, 2 e 4 foram corrigidos no commit `69f08f5`
> (erros do `AbstractValidator` isolados por thread, `DataIntegrityViolationException` → HTTP 409,
> `GenericService` lança `EntityNotFoundException` → HTTP 404), com testes de regressão.
> O **problema 3 (baixa de estoque sem `@Version` em `PerishableResource`) continua em aberto.**

---

### Problema 1 (Crítico): Condição de Corrida (Race Condition) em `AbstractValidator` e Duplicação em `validateOperation`

#### Onde ocorre:
* [`AbstractValidator.java`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/validation/AbstractValidator.java)
* [`EstablishmentBusinessValidator.java`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/validation/validators/OffererBusinessValidator.java)
* [`ConsumerBusinessValidator.java`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/validation/validators/BeneficiaryBusinessValidator.java)

#### Evidência do Problema:
A classe base [`AbstractValidator`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/validation/AbstractValidator.java) declara uma lista mutável como atributo de instância:
```java
public abstract class AbstractValidator<T> implements Validator<T> {

    protected final List<ValidationError> errors = new ArrayList<>();

    @Override
    public void validate(T entity) {
        errors.clear();
        doValidate(entity);
        if (!errors.isEmpty()) {
            throw new ValidationException("Validation failed: " + getMessagesErrors(), errors);
        }
    }
```
Como todas as subclasses concretas (`EstablishmentBusinessValidator`, `ConsumerBusinessValidator`, `OfferOrderBusinessValidator`, `OfferBusinessValidator`, `ProductBusinessValidator`, `SaleBusinessValidator`) são anotadas com `@Component` (escopo **Singleton** padrão do Spring), **todas as requisições HTTP concorrentes compartilham a mesma instância de `ArrayList` (`errors`)**.

```mermaid
sequenceDiagram
    participant T1 as Thread HTTP 1 (CNPJ Inválido)
    participant V as EstablishmentBusinessValidator (Singleton)
    participant T2 as Thread HTTP 2 (Dados Válidos)

    T1->>V: validateOperation(est1) -> errors.clear()
    T1->>V: doValidate(est1) -> addError("invalid CNPJ")
    Note over V: errors = [INVALID_CNPJ_FORMAT]
    T2->>V: validateOperation(est2) -> errors.clear()
    Note over V: Thread 2 limpou a lista compartilhada! errors = []
    T1->>V: if (!errors.isEmpty()) -> FALSE!
    Note over T1: BUG 1: Thread 1 NÃO lança exceção e salva CNPJ inválido!
```

Além disso:
1. Se a **Thread 1** chamar `addError(...)` enquanto a **Thread 2** (com dados válidos) estiver entre `doValidate()` e `if (!errors.isEmpty())`, a **Thread 2 falhará com o erro da Thread 1**.
2. `new ValidationException(..., errors)` passa a referência direta do `this.errors` do singleton; se outra requisição chamar `errors.clear()` enquanto o [`RestExceptionHandler`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/exception/RestExceptionHandler.java) estiver montando a resposta JSON da primeira requisição, a lista `subErrors` será esvaziada ou lançará `ConcurrentModificationException`.
3. Em [`EstablishmentBusinessValidator.validateOperation`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/validation/validators/OffererBusinessValidator.java) e [`ConsumerBusinessValidator.validateOperation`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/validation/validators/BeneficiaryBusinessValidator.java), o corpo de `validate(entity)` foi duplicado em vez de apenas chamar `validate(entity)`.

#### Correção Proposta:
Isolar a lista de erros por thread usando `ThreadLocal<List<ValidationError>>` em [`AbstractValidator`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/validation/AbstractValidator.java), passar uma cópia imutável (`List.copyOf(...)`) para a [`ValidationException`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/validation/exception/ValidationException.java) e delegar `validateOperation` para `validate(entity)`:

```java
// Em AbstractValidator.java
public abstract class AbstractValidator<T> implements Validator<T> {

    private final ThreadLocal<List<ValidationError>> currentErrors =
            ThreadLocal.withInitial(ArrayList::new);

    protected abstract void doValidate(T entity);

    @Override
    public void validate(T entity) {
        List<ValidationError> errors = currentErrors.get();
        errors.clear();
        try {
            doValidate(entity);
            if (!errors.isEmpty()) {
                List<ValidationError> snapshot = List.copyOf(errors);
                throw new ValidationException("Validation failed: " + getMessagesErrors(), snapshot);
            }
        } finally {
            currentErrors.remove();
        }
    }

    protected void addError(String message, String field, Object invalidValue, String code) {
        currentErrors.get().add(new ValidationError(message, field, invalidValue, code));
    }

    protected String getMessagesErrors() {
        return currentErrors.get().stream()
                .map(ValidationError::message)
                .collect(Collectors.joining("; "));
    }
}
```
E em [`EstablishmentBusinessValidator`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/validation/validators/OffererBusinessValidator.java) e [`ConsumerBusinessValidator`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/validation/validators/BeneficiaryBusinessValidator.java):
```java
@Override
public void validateOperation(Establishment entity, BusinessOperation operation) {
    validate(entity);
}
```

---

### Problema 2 (Alto): Concorrência TOCTOU em Unicidade (`DataIntegrityViolationException` retorna HTTP 500 em vez de 409)

#### Onde ocorre:
* [`EstablishmentBusinessValidator.java`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/validation/validators/OffererBusinessValidator.java) (`findByCnpj` e `findByEmail`)
* [`ConsumerBusinessValidator.java`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/validation/validators/BeneficiaryBusinessValidator.java) (`findByEmail`)
* [`RestExceptionHandler.java`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/exception/RestExceptionHandler.java)

#### Evidência do Problema:
A verificação de unicidade de CNPJ e e-mail segue o padrão *Check-Then-Act* (TOCTOU — *Time-of-Check to Time-of-Use*):
1. A aplicação faz um `SELECT` via `findByEmail` / `findByCnpj`.
2. Se duas requisições concorrentes tentarem cadastrar o **mesmo CNPJ ou e-mail simultaneamente**, ambas executam o `SELECT` antes que a outra tenha comitado a transação. Ambas recebem `Optional.empty()` e passam pela validação de negócio.
3. No commit da transação, o banco de dados aplica a constraint física `UNIQUE` (`establishments_cnpj_key`, `establishments_email_key`, `consumers_email_key`) e rejeita a segunda transação, lançando `org.springframework.dao.DataIntegrityViolationException`.
4. Como o [`RestExceptionHandler`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/exception/RestExceptionHandler.java) não possui um `@ExceptionHandler(DataIntegrityViolationException.class)`, a exceção cai no fallback genérico `handleGenericException(Exception.class)`, registrando um stacktrace de erro no log e respondendo **HTTP 500 Internal Server Error** em vez de **HTTP 409 Conflict**.

#### Correção Proposta:
Adicionar um handler específico para `DataIntegrityViolationException` no [`RestExceptionHandler`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/exception/RestExceptionHandler.java), traduzindo violações de integridade/unicidade concorrentes para **HTTP 409 Conflict** (`MessageCode.DUPLICATE_ENTITY`):

```java
// Em RestExceptionHandler.java
@ExceptionHandler(DataIntegrityViolationException.class)
public ResponseEntity<ApiResponse<Object>> handleDataIntegrityViolation(
        DataIntegrityViolationException ex, HttpServletRequest request) {
    logWarn(ex, request);
    return build(new ApiError(
            HttpStatus.CONFLICT,
            "Resource conflict or duplicate constraint violation",
            MessageCode.DUPLICATE_ENTITY));
}
```

---

### Problema 3 (Médio): Baixa Concorrente de Estoque em `Product` sem `@Version` (*Lost Update* em Vendas — `UC04`)

#### Onde ocorre:
* [`Product.java`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/entities/PerishableResource.java)
* [`ProductService.java`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/services/ResourceService.java) (`deductStock`)

#### Evidência do Problema:
Enquanto a entidade [`Offer`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/entities/Offer.java) possui `@Version private long version` para impedir que duas reservas concorrentes (`UC09`) vendam mais unidades do que o disponível, a entidade [`Product`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/entities/PerishableResource.java) **não possui `@Version`**.

Em [`ProductService.deductStock`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/services/ResourceService.java):
```java
public Product deductStock(Long id, Long establishmentId, int quantity) {
    Product product = findProductOwnedBy(id, establishmentId);

    if (product.getStockQuantity() < quantity) {
        throw new BusinessRuleViolationException("Insufficient stock for product id " + id);
    }

    product.setStockQuantity(product.getStockQuantity() - quantity);
    Product saved = productRepository.save(product);
    announceIfDepleted(saved);

    return saved;
}
```
Se dois caixas do mesmo estabelecimento registrarem simultaneamente uma venda (`POST /sales`) para um produto com `stockQuantity = 5` (ex.: venda A de 4 unidades e venda B de 4 unidades):
1. Ambas as transações leem `stockQuantity = 5`.
2. Ambas passam pelo `if (5 < 4)` e calculam `5 - 4 = 1`.
3. Ambas gravam `stockQuantity = 1` no banco (*Lost Update*): foram vendidas 8 unidades de um estoque de 5, e o saldo final ficou em 1.

#### Correção Proposta:
1. **Opção A (Optimistic Locking — consistente com `Offer`):** Adicionar `@Version @Column(nullable = false) private long version;` em [`Product`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/entities/PerishableResource.java) com um changeset Liquibase adicionando a coluna `version` em `products` (e `products_aud`). Assim, vendas concorrentes disparam `ObjectOptimisticLockingFailureException` → **HTTP 409 Conflict** já tratado no `RestExceptionHandler`.
2. **Opção B (Update Atômico no Banco):** Executar um `@Modifying @Query("UPDATE Product p SET p.stockQuantity = p.stockQuantity - :qty WHERE p.id = :id AND p.stockQuantity >= :qty")` no `ProductRepository`.

---

### Problema 4 (Baixo / Padronização): `GenericService` lança `IllegalArgumentException` (HTTP 400) em vez de `EntityNotFoundException` (HTTP 404)

#### Onde ocorre:
* [`GenericService.java`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/services/GenericService.java) (`update` e `deleteById`)

#### Evidência do Problema:
Em [`GenericService`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/services/GenericService.java):
```java
public void deleteById(Long id) {
    E entity = repository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException(messageUtils.getMessage("error.entity.not.found", id)));
    entity.setActive(false);
    repository.save(entity);
}
```
Como o [`RestExceptionHandler`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/exception/RestExceptionHandler.java) mapeia `IllegalArgumentException` para **HTTP 400 Bad Request**, qualquer endpoint que utilize `deleteById` ou `update` herdado de `GenericService` retorna **400** quando o ID não existe, enquanto todos os métodos específicos dos Services lançam [`EntityNotFoundException`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/exception/EntityNotFoundException.java) (**HTTP 404 Not Found**).

#### Correção Proposta:
Substituir `IllegalArgumentException` por [`EntityNotFoundException`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/exception/EntityNotFoundException.java) em `GenericService.update` e `GenericService.deleteById`:
```java
public void deleteById(Long id) {
    E entity = repository.findById(id)
            .orElseThrow(() -> new EntityNotFoundException(messageUtils.getMessage("error.entity.not.found", id)));
    entity.setActive(false);
    repository.save(entity);
}
```

---

## 3. Resumo de Prioridade das Correções

| # | Problema | Severidade | Camada Afetada | Impacto se não corrigido |
| :--- | :--- | :--- | :--- | :--- |
| **1** | Lista `errors` mutável compartilhada em [`AbstractValidator`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/validation/AbstractValidator.java) | **Crítica** | `core` / `business` | Em requisições simultâneas, dados inválidos podem passar sem erro ou um usuário pode receber erros de validação de outro usuário. |
| **2** | Falta de handler para `DataIntegrityViolationException` no [`RestExceptionHandler`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/exception/RestExceptionHandler.java) | **Alta** | `rest` | Cadastros concorrentes com mesmo CNPJ/e-mail retornam **HTTP 500** em vez de **HTTP 409**. |
| **3** | Entidade [`Product`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/entities/PerishableResource.java) sem `@Version` em `deductStock` | **Média** | `domain` / `persistence` | Duas vendas simultâneas do mesmo produto podem causar *lost update* no saldo de estoque. |
| **4** | `IllegalArgumentException` em `GenericService` quando ID não existe | **Baixa** | `business` | Retorna **HTTP 400** em vez de **HTTP 404** em `deleteById`/`update` genéricos. |
