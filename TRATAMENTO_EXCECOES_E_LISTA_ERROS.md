# Guia Detalhado: Arquitetura de Tratamento de Exceções e Funcionamento da Lista de Erros

Este documento explica em profundidade **como todas as exceções são criadas, lançadas, propagadas e tratadas** em cada camada do **FoodRescue API**, e detalha passo a passo **como funciona o mecanismo de acumulação na lista de erros (`errors` → `ValidationError` → `ValidationException` → `ApiSubError`)**.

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

## 1. Filosofia e Fluxo Geral de Exceções entre as Camadas

O projeto segue o princípio de **Tratamento Centralizado de Exceções** combinado com **Exceções de Domínio Semânticas**:

1. **Zero `try/catch` nos Controllers:** Nenhum Controller na camada `rest` faz tratamento manual de erro. Os Controllers apenas delegam a chamada para o Service e empacotam o retorno em um [`ApiResponse`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/dtos/ApiResponse.java).
2. **Rollback Transacional Automático:** Todas as exceções customizadas do sistema herdam de `RuntimeException` (*unchecked*). Como todos os Services da camada `business` possuem `@Transactional`, qualquer exceção lançada interrompe imediatamente o fluxo e instrui o Spring/Hibernate a fazer **rollback completo** da transação no banco de dados.
3. **Envelope Único de Resposta:** Tanto respostas de sucesso (`200`/`201`) quanto respostas de erro (`400`/`401`/`403`/`404`/`409`/`422`/`500`) retornam exatamente a mesma estrutura JSON raiz: [`ApiResponse<T>`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/dtos/ApiResponse.java).

```mermaid
flowchart LR
    subgraph Envelope["ApiResponse&lt;T&gt; (Envelope Único)"]
        direction TB
        S["Sucesso (2xx):<br/>success = true<br/>code = null<br/>data = DTO do Caso de Uso"]
        E["Erro (4xx / 5xx):<br/>success = false<br/>code = MessageCode<br/>data = ApiError"]
    end
    subgraph ApiErrorBox["Dentro de ApiError"]
        AE["timestamp: LocalDateTime<br/>status: HttpStatus<br/>message: String<br/>messageCode: MessageCode<br/>subErrors: List&lt;ApiSubError&gt;"]
    end
    E --> AE
```

---

## 2. Como Funciona a Lista de Erros (`errors`) — Passo a Passo

Em validações tradicionais, o código costuma lançar uma exceção logo na primeira regra que falha (obrigando o usuário a corrigir um erro por tentativa). Para evitar isso, o **FoodRescue API** implementa o **Padrão Notification** na camada `core`, acumulando **todos os erros de uma entidade em uma lista** antes de lançar a exceção.

### 2.1. As 5 Classes que Compõem o Mecanismo da Lista de Erros

| Ordem | Classe / Record | Camada | Papel no Fluxo da Lista de Erros |
| :--- | :--- | :--- | :--- |
| **1º** | [`ValidationError`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/validation/ValidationError.java) | `core` | Record imutável que representa **1 erro individual** encontrado durante a validação: `(String message, String field, Object invalidValue, String code)`. |
| **2º** | [`AbstractValidator<T>`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/validation/AbstractValidator.java) | `core` | Classe base que mantém a lista `protected final List<ValidationError> errors = new ArrayList<>()` e fornece o método auxiliar `addError(...)`. |
| **3º** | [`ValidationException`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/validation/exception/ValidationException.java) | `core` | Exceção (`RuntimeException`) lançada quando `!errors.isEmpty()`. Ela carrega dentro de si o `List<ValidationError> errors` completo. |
| **4º** | [`ApiSubError`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/dtos/ApiSubError.java) | `rest` | DTO de saída que representa **1 item da lista `subErrors`** no JSON de erro enviado ao cliente HTTP. |
| **5º** | [`ApiError`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/dtos/ApiError.java) | `rest` | Objeto principal de erro colocado no campo `data` do `ApiResponse`, contendo o atributo `private List<ApiSubError> subErrors`. |

---

### 2.2. O Ciclo de Vida da Lista `errors` no Código

Veja exatamente o que acontece quando um Service chama `validator.validateOperation(entity, BusinessOperation.CREATE)` (por exemplo, no [`EstablishmentBusinessValidator`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/validation/validators/OffererBusinessValidator.java)):

```mermaid
sequenceDiagram
    participant S as EstablishmentService
    participant V as EstablishmentBusinessValidator<br/>(estende AbstractValidator)
    participant BV as Jakarta Bean Validator
    participant R as EstablishmentRepository
    participant H as RestExceptionHandler

    S->>V: validateOperation(establishment, CREATE)
    Note over V: Passo 1: errors.clear()<br/>Limpa a lista para iniciar a validação
    V->>V: doValidate(establishment)

    Note over V,BV: Passo 2: Valida anotações JPA/Jakarta (@NotBlank, @Email)
    V->>BV: validator.validate(establishment)
    BV-->>V: Set<ConstraintViolation>
    loop Para cada violação de anotação
        V->>V: addError(msg, propertyPath, invalidValue, "CONSTRAINT_VIOLATION")
    end

    Note over V: Passo 3: Regras de formato algorítmico (ex: Módulo 11 CNPJ)
    V->>V: validateCnpjFormat(establishment)
    opt CNPJ inválido
        V->>V: addError("invalid CNPJ", "cnpj", cnpj, "INVALID_CNPJ_FORMAT")
    end

    Note over V,R: Passo 4: Regras de unicidade no banco
    V->>R: findByCnpj(cnpj)
    opt CNPJ já pertence a outro ID
        V->>V: addError("CNPJ already registered", "cnpj", cnpj, "CNPJ_ALREADY_EXISTS")
    end
    V->>R: findByEmail(email)
    opt E-mail já pertence a outro ID
        V->>V: addError("email already registered", "email", email, "EMAIL_ALREADY_EXISTS")
    end

    Note over V: Passo 5: Verificação final da lista errors
    alt errors está vazia (errors.isEmpty())
        V-->>S: Retorna normalmente (entidade válida!)
    else errors NÃO está vazia (!errors.isEmpty())
        V->>V: getMessagesErrors() (concatena mensagens com "; ")
        V-->>H: throw new ValidationException("Validation failed: ...", errors)
        Note over H: Passo 6: Converte List<ValidationError> em List<ApiSubError>
        H-->>H: Retorna HTTP 422 com todos os subErrors no JSON
    end
```

#### Detalhe de cada etapa dentro de [`AbstractValidator`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/validation/AbstractValidator.java):

1. **Limpeza (`errors.clear()`):** Garante que a lista comece vazia no início da validação.
2. **Coleta sem interrupção (`doValidate` + `addError`):**
   Cada verificação chama:
   ```java
   protected void addError(String message, String field, Object invalidValue, String code) {
       errors.add(new ValidationError(message, field, invalidValue, code));
   }
   ```
   Repare que `addError` **não dá `throw`**. Assim, mesmo que o CNPJ seja inválido na linha 57 do [`EstablishmentBusinessValidator`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/validation/validators/OffererBusinessValidator.java), o validador **continua executando** a linha 58 (`validateCnpjUnique`) e a linha 59 (`validateEmailUnique`).
3. **Concatenação do Resumo (`getMessagesErrors()`):**
   Se a lista `errors` tiver 2 itens (`"invalid CNPJ"` e `"email already registered"`), o método `getMessagesErrors()` une todos com `"; "`:
   ```java
   protected String getMessagesErrors() {
       return errors.stream().map(ValidationError::message).collect(Collectors.joining("; "));
   }
   // Resultado: "Validation failed: invalid CNPJ; email already registered"
   ```
4. **Disparo Único (`throw new ValidationException`):**
   A [`ValidationException`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/validation/exception/ValidationException.java) é lançada carregando tanto a mensagem concatenada quanto a `List<ValidationError> errors`.
5. **Tradução para `subErrors` no [`RestExceptionHandler`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/exception/RestExceptionHandler.java):**
   Quando a `ValidationException` chega na camada `rest`, o método `handleValidationException` percorre `ex.getErrors()` e transforma cada `ValidationError` em um [`ApiSubError`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/dtos/ApiSubError.java):
   ```java
   @ExceptionHandler(ValidationException.class)
   public ResponseEntity<ApiResponse<Object>> handleValidationException(ValidationException ex, HttpServletRequest request) {
       ApiError apiError = new ApiError(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), MessageCode.VALIDATION_ERROR);
       apiError.setSubErrors(ex.getErrors().stream()
               .map(error -> ApiSubError.withCode(error.field(), error.message(), error.code()))
               .toList());
       logWarn(ex, request);
       return build(apiError);
   }
   ```

#### Exemplo Real do JSON Gerado com Múltiplos Erros na Lista (`HTTP 422`):
Se um estabelecimento tentar se cadastrar com um CNPJ inválido (`11.111.111/1111-11`) **e** um e-mail que já existe no banco (`contato@padaria.com`), o JSON retornado será:
```json
{
  "data": {
    "timestamp": "2026-10-22T00:15:30.123456",
    "status": "UNPROCESSABLE_ENTITY",
    "message": "Validation failed: invalid CNPJ; email already registered",
    "messageCode": "VALIDATION_ERROR",
    "subErrors": [
      {
        "object": null,
        "field": "cnpj",
        "rejectedValue": null,
        "message": "invalid CNPJ",
        "code": "INVALID_CNPJ_FORMAT"
      },
      {
        "object": null,
        "field": "email",
        "rejectedValue": null,
        "message": "email already registered",
        "code": "EMAIL_ALREADY_EXISTS"
      }
    ]
  },
  "message": "Validation failed: invalid CNPJ; email already registered",
  "success": false,
  "code": "VALIDATION_ERROR"
}
```

---

### 2.3. As 3 Origens Possíveis de `subErrors` na API

A lista `subErrors` dentro de [`ApiError`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/dtos/ApiError.java) não é usada apenas pela `ValidationException`. Existem **3 situações** em que o [`RestExceptionHandler`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/exception/RestExceptionHandler.java) popula `subErrors`, cada uma usando um construtor/fábrica diferente de [`ApiSubError`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/dtos/ApiSubError.java):

| Origem da Falha | Exceção Capturada | Status HTTP | Construtor de `ApiSubError` usado | Campos preenchidos em cada item de `subErrors` |
| :--- | :--- | :--- | :--- | :--- |
| **1. Payload de Entrada no Controller** (`@Valid @RequestBody` falha no DTO antes de entrar no Service) | `MethodArgumentNotValidException` | **400 Bad Request** | `new ApiSubError(field, message)` | `field`, `message` *(omite `rejectedValue` para nunca refletir senhas/dados sensíveis no JSON)* |
| **2. Validação Direta de Constraints JPA** (chamada pelo [`GenericService.save/update`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/services/GenericService.java)) | `ConstraintViolationException` | **400 Bad Request** | `new ApiSubError(object, field, rejectedValue, message)` | `object`, `field`, `rejectedValue`, `message` |
| **3. Validador de Negócio (`BusinessValidator`) ou Value Object ([`Money`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/money/Money.java), [`Percentage`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/percentage/Percentage.java))** | [`ValidationException`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/validation/exception/ValidationException.java) | **422 Unprocessable Entity** | `ApiSubError.withCode(field, message, code)` | `field`, `message`, `code` *(ex: `INVALID_CNPJ_FORMAT`, `EMAIL_ALREADY_EXISTS`, `NEGATIVE_AMOUNT`)* |

---

## 3. Como Todas as Exceções São Tratadas em Cada Camada

Existem **3 pontos de interceptação** de exceções no sistema, dependendo de onde o erro ocorre:

### Ponto de Interceptação A: Camada `business` (Tratamento Interno de Falhas de IA)
* **Exceção:** [`GeminiException`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/ai/GeminiException.java)
* **Quem lança:** [`GeminiClient`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/ai/GeminiClient.java) quando a chave de API não está configurada, quando ocorre erro de rede/timeout (`IOException` / `InterruptedException`), quando a API do Google responde status diferente de `200` ou quando o JSON retornado pela IA é inválido.
* **Onde e como é tratada:** Dentro da própria camada `business` (por exemplo, em [`GeminiDemandForecastStrategy.forecast`](framework/perishrescue-business/src/main/java/br/com/seudominio/perishrescue/business/forecast/GeminiDemandForecastStrategy.java)). O bloco `catch (GeminiException | IllegalArgumentException e)` intercepta o erro, registra um `LOGGER.warn(...)` e retorna imediatamente o resultado da estratégia estatística (`fallback`). **Essa exceção nunca chega à camada `rest`.**

---

### Ponto de Interceptação B: Filtros do Spring Security na Camada `rest` (Antes do Controller)
Quando uma requisição chega sem token JWT ou com um JWT inválido/expirado em uma rota protegida, ela é barrada na cadeia de filtros do Spring Security **antes de entrar no DispatcherServlet / Spring MVC**. Por isso, o `@RestControllerAdvice` não é acionado nesses casos; quem trata são dois componentes dedicados:

1. **[`RestAuthenticationEntryPoint`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/security/RestAuthenticationEntryPoint.java) (`401 Unauthorized`):**
   * Acionado quando o usuário não está autenticado (sem header `Authorization: Bearer ...` ou token inválido).
   * Constrói um `ApiError(HttpStatus.UNAUTHORIZED, "Authentication required", MessageCode.UNAUTHORIZED)` e serializa diretamente no `HttpServletResponse` usando um `ObjectMapper` próprio configurado com `JavaTimeModule`.
2. **[`RestAccessDeniedHandler`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/security/RestAccessDeniedHandler.java) (`403 Forbidden`):**
   * Acionado quando um usuário autenticado tenta acessar uma rota bloqueada no nível de filtro de segurança.
   * Serializa diretamente no `HttpServletResponse` um `ApiError(HttpStatus.FORBIDDEN, "Access denied", MessageCode.ACCESS_DENIED)`.

---

### Ponto de Interceptação C: [`RestExceptionHandler`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/exception/RestExceptionHandler.java) (`@RestControllerAdvice`)
Qualquer exceção lançada a partir do momento em que a requisição entra no Spring MVC (desserialização do JSON, validação `@Valid`, avaliação de `@PreAuthorize`, execução do Service ou commit do repositório JPA) é capturada pelo [`RestExceptionHandler`](framework/perishrescue-rest/src/main/java/br/com/seudominio/perishrescue/rest/exception/RestExceptionHandler.java):

1. **Exceções de Domínio (`domain.exception`):**
   * [`EntityNotFoundException`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/exception/EntityNotFoundException.java) → **HTTP 404 (`NOT_FOUND`)** com `MessageCode.ENTITY_NOT_FOUND`. Usada tanto quando um ID não existe no banco quanto quando o registro pertence a outro estabelecimento/consumidor (para não revelar a existência de recursos de terceiros).
   * [`DuplicateEntityException`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/exception/DuplicateEntityException.java) → **HTTP 409 (`CONFLICT`)** com `MessageCode.DUPLICATE_ENTITY`.
   * [`BusinessRuleViolationException`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/exception/BusinessRuleViolationException.java) → **HTTP 422 (`UNPROCESSABLE_ENTITY`)** com `MessageCode.BUSINESS_RULE_VIOLATION`. Usada para regras de fluxo e estado (ex.: senha incorreta no login, produto sem histórico mínimo de vendas para previsão, oferta já encerrada ou expirada, quantidade solicitada maior que o saldo disponível).
2. **Exceção da Lista de Validação (`core.validation.exception`):**
   * [`ValidationException`](framework/perishrescue-core/src/main/java/br/com/seudominio/perishrescue/core/validation/exception/ValidationException.java) → **HTTP 422 (`UNPROCESSABLE_ENTITY`)** com `MessageCode.VALIDATION_ERROR` e a lista `subErrors` preenchida.
3. **Exceções de Entrada e Bean Validation (`jakarta.validation` / `spring.web`):**
   * `MethodArgumentNotValidException` → **HTTP 400 (`BAD_REQUEST`)** com `MessageCode.VALIDATION_ERROR` e `subErrors` por campo do DTO.
   * `ConstraintViolationException` → **HTTP 400 (`BAD_REQUEST`)** com `MessageCode.CONSTRAINT_VIOLATION` e `subErrors`.
   * `HttpMessageNotReadableException` → **HTTP 400 (`BAD_REQUEST`)** com `MessageCode.INVALID_PAYLOAD` (JSON malformado ou Enum inválido).
   * `IllegalArgumentException` → **HTTP 400 (`BAD_REQUEST`)**.
4. **Exceção de Concorrência Otimista no Banco (`spring.orm` / JPA):**
   * `ObjectOptimisticLockingFailureException` → **HTTP 409 (`CONFLICT`)** com `MessageCode.OPTIMISTIC_LOCK_CONFLICT` (disparada quando duas transações concorrentes colidem no `@Version` de [`Offer`](framework/perishrescue-domain/src/main/java/br/com/seudominio/perishrescue/domain/entities/Offer.java)).
5. **Exceções de Segurança em Método (`@PreAuthorize`):**
   * `AccessDeniedException` → **HTTP 403 (`FORBIDDEN`)** com `MessageCode.ACCESS_DENIED`.
   * `AuthenticationException` → **HTTP 401 (`UNAUTHORIZED`)** com `MessageCode.UNAUTHORIZED`.
6. **Fallback de Segurança (`Exception.class`):**
   * Qualquer erro não previsto cai em `handleGenericException`, que grava o stacktrace completo via `log.error(...)` para diagnóstico interno, mas devolve ao cliente apenas `"An unexpected error occurred"` com **HTTP 500 (`INTERNAL_SERVER_ERROR`)** e `MessageCode.INTERNAL_ERROR`, nunca vazando detalhes de infraestrutura ou SQL.
