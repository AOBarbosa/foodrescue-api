# Changelog

Registro das mudanças do projeto. A documentação completa do sistema está em
[`docs/DOCUMENTACAO_SISTEMA.md`](docs/DOCUMENTACAO_SISTEMA.md) e as convenções de código em
[`ARCHITECTURE.md`](ARCHITECTURE.md).

---

## Fase 3 — Novas instâncias

### FloRescue (floricultura)

Segunda instância do framework, em `instances/florescue` (pacote `br.com.seudominio.florescue`,
rota `/flowers`, porta 8081, banco próprio `florescue-db` na porta 5434). Resgata flores de corte,
plantas em vaso e arranjos antes de murcharem. Nenhuma linha do framework mudou.

- **Recurso:** `FlowerItem` (espécie, tipo, data de corte, vida em vaso). A vida começa no corte e o
  prazo crítico é o fechamento da loja no último dia da vida em vaso.
- **Preço:** `FlowerPricingPolicy`, com desconto pela fração da vida em vaso já consumida (20%, 40%
  e 60%) e 50% no dia seguinte a datas comemorativas (`FlowerHolidays`). Vale o maior.
- **Regras:** `BunchSizeRule` (maços de 5 hastes), `PickupBeforeClosingRule` (flor de corte
  reservada até 1h antes do fechamento) e `BusinessHoursRule`.
- **Horizonte:** `FlowerForecastHorizon`, dia a dia até o fim da vida em vaso.
- **Estratégias:** `DailyAverageForecastStrategy`, `SurplusShareRiskCalculator`,
  `VaseLifeDiscountStrategy` e `DonateFirstStrategy` (o excedente vai para doação, sem a fase de
  destaque prioritário).
- **Configuração:** `FloRescueProperties` (`florescue.*`).
- **Banco:** changelog `0001-create-flower-item-tables.xml` (`flower_items` e `flower_items_aud`).
  Conferido subindo a aplicação com Liquibase e `ddl-auto=validate` em H2 no modo PostgreSQL.
- **Testes:** 41 novos (entidade, datas comemorativas, preço, regras, horizonte, estratégias,
  contexto, controller e fluxo de reserva ponta a ponta). O projeto passa a ter 411 testes, todos
  passando.

Detalhes e comparação com o FoodRescue: seção 14.1 de
[`docs/DOCUMENTACAO_SISTEMA.md`](docs/DOCUMENTACAO_SISTEMA.md).

### PharmaRescue (farmácia)

Terceira instância do framework, em `instances/pharmarescue` (pacote `br.com.seudominio.pharmarescue`,
rota `/medicines`, porta 8082, banco próprio `pharmarescue-db` na porta 5435). Repassa medicamentos
perto do vencimento. Cada hot spot usa um mecanismo que as outras instâncias não usam.

- **Recurso:** `MedicineItem` (princípio ativo, lote, validade em mês/ano e tarja). O prazo é o fim
  do mês da validade menos 30 dias, sem depender do horário da farmácia. Medicamento controlado
  (tarja preta) é recusado no cadastro, por Bean Validation.
- **Preço:** `MedicinePricingPolicy`, uma curva contínua de 0% (120 dias ou mais) a 40% (no prazo),
  mais 10 pontos para lotes com 30 unidades ou mais.
- **Regras:** `PrescriptionRequiredRule` (tarja vermelha exige o número da receita nos `attributes`
  da reserva) e `OnePerActiveIngredientRule` (uma reserva aberta por princípio ativo por CPF, com
  consulta JPA própria).
- **Horizonte:** `MedicineForecastHorizon`, janela rolante das próximas 4 semanas, em semanas.
- **Estratégias:** `WeightedWeeklyForecastStrategy` (média semanal ponderada),
  `SafetyStockRiskCalculator` (estoque de segurança não conta como excedente),
  `RiskBandDiscountStrategy` (desconto por faixa de risco) e `PriorityFirstStrategy` (destaque
  primeiro, desconto só nas últimas 2 semanas e nunca doação).
- **Configuração:** `PharmaRescueProperties` (`pharmarescue.*`).
- **Banco:** changelog `0001-create-medicine-item-tables.xml` (`medicine_items` e
  `medicine_items_aud`). O `PharmaRescueSchemaTest` aplica os changelogs reais em H2 no modo
  PostgreSQL e sobe o contexto com `ddl-auto=validate`.
- **Correção no framework:** `ForecastWindow.lengthOf(n)`. `Duration.of(n, WEEKS)` lança exceção
  (a semana é uma unidade estimada no Java), o que quebrava `isWithin` e a reavaliação do excedente
  com uma janela em semanas.
- **Testes:** 35 novos (34 da instância e 1 do núcleo). O projeto passa a ter 446 testes,
  todos passando.

Detalhes e comparação com as outras instâncias: seção 14.2 de
[`docs/DOCUMENTACAO_SISTEMA.md`](docs/DOCUMENTACAO_SISTEMA.md).

---

## Fase 2 — Framework PerishRescue com FoodRescue como instância

O código foi reorganizado em um **framework** (PerishRescue), que resolve o resgate de qualquer
recurso perecível, e uma **instância** (FoodRescue), que o especializa para alimentos. O núcleo do
framework não contém mais lógica específica de comida.

```
framework/
  perishrescue-core          value objects, TimeProvider, i18n, framework de validação
  perishrescue-domain        entidades, builders, DTOs, mappers, ciclo de vida, exceções
  perishrescue-persistence   repositórios e changelogs Liquibase do núcleo
  perishrescue-business      serviços, hot spots (preço, resgate, previsão), agendadores
  perishrescue-rest          controllers, segurança JWT, tratamento de erros
instances/
  foodrescue                 aplicação Spring Boot executável (foodrescue.jar)
```

### E1 — Estrutura em módulos (sem mudança de comportamento)
- Módulos movidos para `framework/perishrescue-*`; pacotes renomeados de
  `br.com.seudominio.foodrescue.*` para `br.com.seudominio.perishrescue.*`.
- Novo módulo `instances/foodrescue` com `FoodRescueApplication`, `application.properties` e o jar
  executável.
- `@EnablePerishRescue` / `PerishRescueConfiguration` registram as entidades e os repositórios do
  framework junto com os da instância.
- `perishrescue-rest` passou a ser uma biblioteca comum (o empacotamento foi para a instância).
- Dockerfile atualizado; `FoodRescueApplicationTest` sobe o contexto completo da instância em H2.

### E2 — Atores universais (frozen spot)
- `Establishment` → **`Offerer`** e `Consumer` → **`Beneficiary`** em todas as camadas.
  Rotas: `/offerers` e `/beneficiaries`. Papéis JWT: `OFFERER` e `BENEFICIARY`.
- `Offerer` ganhou horário de funcionamento (`openingTime` antes de `closingTime`); a categoria
  virou texto livre, validado contra `perishrescue.offerer.categories`.
- `Beneficiary` ganhou CPF único (`document`), com validação dos dígitos verificadores.

### E3 — Recurso perecível (hot spot 1)
- `Product` → **`PerishableResource`** abstrato (herança `JOINED`, tabela `resources`), com
  `criticalDeadline(now)` e `lifecycleStart()`.
- Genéricos `ResourceBuilder<R>`, `ResourceTypeMapper<R, Q, D>` e
  `AbstractResourceController<R, Q, D>` (Template Method); `ResourceService` com `register()`
  genérico.
- Instância: **`FoodItem`** (alergênicos, temperatura de armazenamento, sacola-surpresa), seus
  DTOs, `FoodItemMapper` e `FoodItemController` em `/food-items`.

### E4 — Ciclo de vida e fluxo de reserva (frozen spot)
- `LifecycleStateMachine`:
  - `OfferStatus`: `AVAILABLE`, `SOLD_OUT`, `EXPIRED`, `WITHDRAWN`
  - `ReservationStatus`: `RESERVED`, `RESCUED`, `EXPIRED`, `CANCELLED`
  - As entidades só mudam de estado por `transitionTo()`.
- `OfferOrder` → **`Reservation`** (`/reservations`), com preço unitário congelado, código de
  retirada, prazo de retirada e horário do resgate.
- `ReservationService.reserve()` é um Template Method. Também cobre a confirmação de retirada, o
  cancelamento (unidades voltam e ofertas esgotadas reabrem) e o `ExpirationMonitor`, que expira
  reservas e ofertas vencidas.
- Eventos `OfferStatusChangedEvent` e `ReservationStatusChangedEvent` a cada transição.

### E5 — Precificação (hot spot 2)
- `PricingPolicy` com o padrão `StepwiseDepreciationPolicy` (configurável por properties).
- `PriceCalculator`: o maior desconto vence, com teto; o preço nunca sobe; o preço da reserva fica
  congelado por beneficiário. Inclui o `RepricingScheduler`.
- Instância: `FoodItemPricingPolicy` (75% em sacolas-surpresa; 30% a partir de 4h e 70% a partir
  de 1h antes do fechamento).

### E6 — Regras de resgate (hot spot 3)
- Cadeia de `RescueRule` que relata todas as violações juntas, mais o `ReservationHistory`.
- Regras reutilizáveis: `QuotaPerBeneficiaryRule`, `PickupWindowRule` e `MinimumLotRule`.
- Instância: 3 unidades por CPF por dia e retirada dentro do horário de funcionamento.

### E7 — Horizonte de previsão (hot spot 4) e monitoramento genérico
- `ForecastHorizon` / `ForecastWindow` substituem o `app.forecast.closing-time` global. Previsão,
  urgência de desconto e reavaliação de excedente usam a janela de cada recurso.
- Padrão `DeadlineForecastHorizon` (até o `criticalDeadline`). Na instância,
  **`FoodItemForecastHorizon`** prevê hora a hora até o fechamento do estabelecimento naquele dia.
- `WeekdayHourlyAverageForecastStrategy` → **`HistoricalAverageForecastStrategy`**, que aceita
  janelas no mesmo dia e em vários dias. O prompt do Gemini recebe a descrição do negócio e o
  horizonte da instância.
- Doação opcional após a exposição prioritária (`SurplusAction.DONATE`,
  `app.surplus.donate-when-exhausted`).
- Título e descrição do Swagger configuráveis por instância.

Todos os padrões (políticas, regras, horizonte) são registrados por auto-configuration, e um bean
da instância substitui o padrão do framework (até a E8, que os removeu).

### E8 — Configuração tipada e hot spots sem implementação padrão
- As configurações do núcleo passam a ser lidas de `perishrescue.*` por `PerishRescueProperties`
  e `PerishRescueWebProperties`, no lugar dos `@Value` espalhados. As chaves `app.*` foram
  renomeadas (as variáveis de ambiente continuam as mesmas).
- O framework **não traz mais implementação de nenhum hot spot**: cada instância implementa
  `PricingPolicy`, `RescueRule`, `ForecastHorizon`, `DemandForecastStrategy`, `RiskCalculator`,
  `DiscountRecommendationStrategy` e `SurplusDestinationStrategy`; sem elas a aplicação não sobe.
  Só ficam no núcleo os padrões de infraestrutura (relógio e publicador de eventos).
- Removidos do framework: `StepwiseDepreciationPolicy`, `DeadlineForecastHorizon` e
  `MinimumLotRule`.
- Movidos para a FoodRescue: `HistoricalAverageForecastStrategy`, `GeminiDemandForecastStrategy`,
  `GeminiClient`, `SurplusRatioRiskCalculator`, `RiskWeightedDiscountStrategy`,
  `DiscountThenPriorityStrategy`, `QuotaPerBeneficiaryRule` e `PickupWindowRule`, declarados em
  `FoodRescueStrategiesConfiguration` e configurados por `FoodRescueProperties` (`foodrescue.*`).
- `FoodItemPricingPolicy` calcula o desconto sozinha, sem outra `PricingPolicy` dentro dela, e
  desembrulha o proxy do Hibernate antes de checar a sacola-surpresa.

### Correções após revisão
- `RescueContext` ignora atributos nulos em vez de falhar com HTTP 500.
- A linha do beneficiário é travada (`PESSIMISTIC_WRITE`) durante a reserva, para que requisições
  concorrentes não furem a cota por CPF. Há um teste de concorrência para isso.
- O `ExpirationMonitor` expira cada reserva e oferta na própria transação; um conflito em uma não
  desfaz o lote inteiro.
- Reservas seguram as unidades no estoque (liberadas ao cancelar ou expirar), então a venda no
  balcão não vende unidades reservadas.
- Uma retirada confirmada é registrada como venda pelo preço congelado; os indicadores e o
  histórico de demanda passam a incluir os resgates.
- `AbstractValidator` guarda os erros por thread em vez de uma lista compartilhada.
- `DataIntegrityViolationException` agora devolve **HTTP 409**.
- `GenericService` lança `EntityNotFoundException` (**HTTP 404**) em vez de
  `IllegalArgumentException` (HTTP 400).

### Documentação
- [`docs/DOCUMENTACAO_SISTEMA.md`](docs/DOCUMENTACAO_SISTEMA.md): documentação completa do
  framework e da instância.
- [`docs/uml/`](docs/uml): diagramas UML (PlantUML, PNG e SVG), incluindo os hot spots.
- [`docs/apresentacao/`](docs/apresentacao): material de apresentação.
- [`DIAGRAMA_CLASSES.md`](DIAGRAMA_CLASSES.md) e os `diagrama_classes*.png`.
- `seed.sh`: popula a API com dados de exemplo.
- Os documentos escritos antes da Fase 2 (`IMPLEMENTACOES_ANDRE.md`,
  `ANALISE_CONCORRENCIA_E_EXCECOES.md`, `TRATAMENTO_EXCECOES_E_LISTA_ERROS.md`) tiveram os links
  atualizados para o novo layout e ganharam uma tabela de correspondência de nomes.

### Banco de dados
Os changelogs do núcleo mudaram (o master virou `perishrescue-master.xml`) e a instância acrescenta
as tabelas de `FoodItem`. **É preciso recriar o banco:** `docker compose down -v`.

### Testes
370 testes, todos passando (`mvn test`).

### Pendências conhecidas
- **Baixa concorrente de estoque:** `PerishableResource` ainda não tem `@Version`, então duas
  vendas no balcão ao mesmo tempo podem perder uma atualização (problema 3 em
  [`ANALISE_CONCORRENCIA_E_EXCECOES.md`](ANALISE_CONCORRENCIA_E_EXCECOES.md)).
- **`seed.sh` desatualizado:** o script ainda insere nas tabelas da Fase 1 (`establishments`,
  `consumers`, `products`), que viraram `offerers`, `beneficiaries` e `resources`/`food_items`.
  Ele falha no banco atual até ser reescrito para o novo esquema.
- Avisos não bloqueantes: `@Temporal` obsoleto nas entidades, `spring.jpa.open-in-view` ativo por
  padrão e senha de segurança gerada pelo Spring.

---

## Fase 1 — FoodRescue API

Casos de uso UC01 a UC12: cadastro de estabelecimento e consumidor, produtos, estoque e validade,
vendas, previsão de demanda, risco de desperdício, preço dinâmico com IA, ofertas de excedente,
reserva, reavaliação de destino, destaque de ofertas prioritárias e indicadores de impacto.
