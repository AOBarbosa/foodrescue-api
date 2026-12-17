# Diagramas de Classes (UML 2.5) — PerishRescue

A fonte de cada diagrama é um arquivo PlantUML (`.puml`) nesta pasta; as imagens (PNG e SVG)
são geradas a partir dele.

## Visão final: o framework e as três instâncias (V3)

Mostram a arquitetura atual: o núcleo **PerishRescue** e as instâncias **FoodRescue**,
**FloRescue** e **PharmaRescue**. Cada classe tem uma cor e um estereótipo pelo papel que
cumpre (`style-v3.iuml`):

| Cor | Estereótipo | Papel |
|---|---|---|
| verde | `«ponto fixo»` | frozen spot: o núcleo controla o fluxo e chama os pontos flexíveis |
| dourado | `«ponto flexível»` | hot spot: interface ou classe abstrata que cada instância completa |
| pêssego | `«FoodRescue»` | implementação da instância FoodRescue (alimentos) |
| rosa | `«FloRescue»` | implementação da instância FloRescue (floricultura) |
| azul | `«PharmaRescue»` | implementação da instância PharmaRescue (farmácia) |

| Vista | Conteúdo | Fonte |
|---|---|---|
| V3a — Visão geral | Núcleo (pontos fixos e pontos flexíveis) e as três instâncias com as suas implementações | `v3a-visao-geral.puml` |
| V3b — Ponto flexível 1 | Recurso perecível: `PerishableResource`, `ResourceTypeMapper` e as subclasses `FoodItem`, `FlowerItem` e `MedicineItem` | `v3b-ponto-flexivel-1-recurso.puml` |
| V3c — Ponto flexível 2 | Precificação: quem chama o `PriceCalculator`, a `PricingPolicy` e as três políticas | `v3c-ponto-flexivel-2-preco.puml` |
| V3d — Ponto flexível 3 | Regras de resgate: o Template Method `ReservationService.reserve()`, a `RescueRule` e as 7 regras das instâncias | `v3d-ponto-flexivel-3-regras-de-resgate.puml` |
| V3e — Ponto flexível 4 | Horizonte de previsão: `ForecastHorizon`, quem o chama e os três horizontes | `v3e-ponto-flexivel-4-horizonte.puml` |
| V3f — Estratégias | Previsão, risco, desconto e destino do excedente, com as implementações de cada instância | `v3f-estrategias.puml` |

![V3a — Visão geral](v3a-visao-geral.png)

![V3b — Ponto flexível 1: recurso perecível](v3b-ponto-flexivel-1-recurso.png)

![V3c — Ponto flexível 2: precificação](v3c-ponto-flexivel-2-preco.png)

![V3d — Ponto flexível 3: regras de resgate](v3d-ponto-flexivel-3-regras-de-resgate.png)

![V3e — Ponto flexível 4: horizonte de previsão](v3e-ponto-flexivel-4-horizonte.png)

![V3f — Estratégias](v3f-estrategias.png)

## Visões da refatoração (V1, V2 e M), centradas no FoodRescue

Diagramas feitos durante a reestruturação em framework (E1 a E8), com o FoodRescue como única
instância. Continuam válidos para o núcleo e para o FoodRescue e ficam como histórico da
migração. O `DIAGRAMA_CLASSES.md` da raiz descreve o modelo anterior (`Establishment`,
`Consumer`, `Product`, `OfferOrder`).

| Vista | Conteúdo | Fonte |
|---|---|---|
| V1 — Modelo de domínio | Entidades do kernel, enumerações, value objects (`Money`, `Percentage`), máquina de estados do ciclo de vida e o recurso concreto da instância (`FoodItem`) | `v1-dominio.puml` |
| V2a — Hot spot 1 | Recurso perecível: subclasse concreta (`FoodItem`) e vinculação de `ResourceTypeMapper<R, Q, D>` e `AbstractResourceController<R, Q, D>` | `v2a-hot-spot-1-recurso.puml` |
| V2b — Hot spots 2 e 3 | Precificação (`PricingPolicy`) e regras de resgate (`RescueRule`), seus clientes congelados e as implementações da FoodRescue | `v2b-hot-spots-2-3-preco-resgate.puml` |
| V2c — Hot spot 4 e estratégias | Horizonte de previsão (`ForecastHorizon`), estratégias de previsão, risco, desconto e destino do excedente, e eventos de domínio | `v2c-hot-spot-4-previsao-estrategias-eventos.puml` |

A numeração dos hot spots segue a `ARCHITECTURE.md`. Cada imagem existe em PNG e SVG.

### Diagramas de mudança (versão 1 → framework)

Mostram o que mudou em relação à aplicação 1 (FoodRescue monolítica, cujo domínio está em
`diagrama_classes.png`, na raiz). Usam os estereótipos de mudança `«novo»`, `«renomeado»`,
`«alterado»` e `«removido»` (definidos em `style-mudancas.iuml`), além de `{novo}` e
`{antes: …}` nos membros.

| Vista | Conteúdo | Fonte |
|---|---|---|
| M1 — Domínio | Product → PerishableResource + FoodItem, atores renomeados, Reservation e máquina de estados | `m1-mudancas-dominio.puml` |
| M2a — Serviços, REST e inicialização | ReservationService, cadastro genérico de recursos, `@EnablePerishRescue` | `m2a-mudancas-servicos-rest.puml` |
| M2b — Hot spots 2–4 | PricingPolicy, RescueRule, ForecastHorizon, contextos alterados e eventos | `m2b-mudancas-hot-spots.puml` |

![M1 — Mudanças no domínio](m1-mudancas-dominio.png)

![M2a — Mudanças em serviços, REST e inicialização](m2a-mudancas-servicos-rest.png)

![M2b — Mudanças nos hot spots 2–4](m2b-mudancas-hot-spots.png)

## V1 — Modelo de domínio

![V1 — Modelo de domínio](v1-dominio.png)

## V2a — Hot spot 1: recurso perecível

![V2a — Hot spot 1](v2a-hot-spot-1-recurso.png)

## V2b — Hot spots 2 e 3: precificação e regras de resgate

![V2b — Hot spots 2 e 3](v2b-hot-spots-2-3-preco-resgate.png)

## V2c — Hot spot 4 e estratégias: previsão, risco, recomendação e eventos

![V2c — Hot spot 4 e estratégias](v2c-hot-spot-4-previsao-estrategias-eventos.png)

## Notação UML 2.5 adotada

| Elemento | Notação |
|---|---|
| Visibilidade | `+` público · `-` privado · `#` protegido · `~` pacote |
| Atributo | `visibilidade nome : Tipo [multiplicidade] = padrão {propriedades}`; multiplicidade omitida = `[1]` |
| Operação | `visibilidade nome(parâmetro : Tipo) : Retorno [multiplicidade]`; sem `: Retorno` = não retorna valor |
| Classificador abstrato | nome em *itálico*; operação abstrata em *itálico* |
| Membro estático | sublinhado |
| Propriedades | `{readOnly}` (final/imutável), `{id}` (identificador), `{ordered}` (coleção ordenada) |
| Interface | palavra-chave `«interface»` |
| Enumeração | palavra-chave `«enumeration»`; literais no primeiro compartimento, operações no segundo |
| Tipo de dado | palavra-chave `«dataType»`: tipos de valor sem identidade (value objects, `record`s Java) |
| Classe utilitária | estereótipo `«utility»` (perfil padrão UML): só membros estáticos |
| Template | parâmetros no retângulo tracejado do canto (`ResourceTypeMapper<R, Q, D>`) |
| Vinculação de template | elemento vinculado anônimo (`LifecycleState<S → OfferStatus>`) ligado ao template por dependência `«bind»` com as substituições |
| Generalização | linha cheia com triângulo vazado apontando para a superclasse |
| Realização | linha tracejada com triângulo vazado apontando para a interface |
| Associação | linha cheia; seta aberta = navegável; nome do papel e multiplicidade na extremidade |
| Composição | losango cheio no lado do todo |
| Classe aninhada | linha com círculo e cruz (⊕) no lado da classe externa |
| Dependência | linha tracejada com seta aberta; `«use»` (usa) ou `«instantiate»` (cria instâncias) |
| Pacote | pasta com aba; os pacotes externos são os módulos Maven / a instância |
| Nota | retângulo com canto dobrado |

### Mapeamento de tipos Java → UML

| Java | UML |
|---|---|
| `int`, `long`, `Integer`, `Long` | `Integer` |
| `boolean`, `Boolean` | `Boolean` |
| `double`, `BigDecimal` | `Real` |
| `String` | `String` |
| `Optional<T>` / referência anulável | `T [0..1]` |
| `List<T>`, `Set<T>` | `T [0..*]` (`{ordered}` para listas) |
| `Map<K, V>`, `Class<T>`, `NavigableMap<K, V>` | tipo vinculado `Map<K → …, V → …>` |
| `LocalDateTime`, `LocalDate`, `LocalTime`, `Duration`, `ChronoUnit`, `JsonNode` | tipos externos (bibliotecas), usados pelo nome |

Campos que viram extremidade de associação (por exemplo `Offer.resource`) não são
repetidos no compartimento de atributos, como recomenda a UML.

## Omitido de propósito

- Getters/setters simples, construtores, métodos privados, `equals`/`hashCode`/`toString`
  e `builder()` estáticos.
- Quando uma associação deixaria o diagrama ilegível (por exemplo, quatro serviços
  apontando para `DomainEventPublisher` na V2c), a propriedade aparece como atributo
  (`-eventPublisher : DomainEventPublisher`). As duas formas são equivalentes na UML.
- DTOs de entrada/saída (exceto os da instância, só pelo nome, na V2a), builders, mappers
  (exceto `ResourceTypeMapper`/`FoodItemMapper`, que fazem parte do hot spot 1),
  conversores JPA, repositórios, validadores de negócio, `AuditRevisionEntity` e a
  realização de `java.io.Serializable` por `AbstractEntity`.
- Classes de serviço aparecem na V2 só pelo nome, como **clientes** dos hot spots.
- Na V2, entidades do domínio aparecem só pelo nome ou como tipos de atributos; o
  detalhe delas está na V1.

## Como gerar as imagens

Com o PlantUML instalado (`brew install plantuml`, que também instala o Graphviz):

```bash
cd docs/uml
# PNGs acima de 4096 px são cortados por padrão; aumente o limite:
PLANTUML_LIMIT_SIZE=16384 plantuml -tpng *.puml
# SVG (vetorial, melhor para relatórios):
plantuml -tsvg *.puml
```

Também funciona com a extensão *PlantUML* do VS Code/IntelliJ. `style.iuml` contém o
estilo comum (incluído por `!include`) e não gera imagem.
