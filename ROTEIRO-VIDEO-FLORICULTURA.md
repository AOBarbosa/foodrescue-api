# Roteiro do vídeo: instância Floricultura (FloRescue)

**Duração:** 5 a 6 minutos · **Narrador:** André · **Tela:** só o frontend (o código é citado na fala,
não mostrado).

| Ponto flexível | Interface no framework | Implementação na Floricultura |
|---|---|---|
| 1. Recurso | `PerishableResource` | `FlowerItem` |
| 2. Precificação | `PricingPolicy` | `FlowerPricingPolicy` |
| 3. Regras de resgate | `RescueRule` | `BunchSizeRule`, `PickupBeforeClosingRule`, `BusinessHoursRule` |

## Antes de gravar

1. No `foodrescue-api`: `./seed-florescue.sh --reset`. Quando o script pedir, inicie a API em outro
   terminal com `java -jar instances/florescue/target/florescue.jar`.
2. No `foodrescue-web`: `npm run dev:florescue`.
3. No navegador (http://localhost:3001):
   - janela normal com a floricultura: `primavera@florescue.local` / `Flores@123`;
   - janela anônima com a consumidora: `joana@florescue.local` / `Flores@123`.

O seed deixa três itens com 20 unidades cada e nenhuma oferta publicada:

| Item | Ao publicar a oferta |
|---|---|
| Rosas vermelhas (cortadas há 10 dias, 10 de vida) | R$ 3,00 → **R$ 1,20** (60%), chip "Último dia" |
| Girassóis (há 6 dias, 10 de vida) | R$ 5,00 → R$ 4,00 (20%) |
| Orquídea em vaso (há 2 dias, 30 de vida) | R$ 80,00, sem desconto |

Para regravar, rode o seed com `--reset` de novo e reinicie a API.

---

## 1. Abertura (≈ 30 s)

**Tela:** landing da Floricultura.

> "Eu sou o André e vou mostrar a instância Floricultura do framework PerishRescue. O framework
> controla cadastro, oferta, reserva e retirada; cada aplicação implementa só os pontos flexíveis.
> Vou mostrar os três da Floricultura: o recurso, a precificação e as regras de resgate. Nenhuma
> linha do framework foi alterada para criar esta instância."

## 2. Recurso (≈ 1 min 15 s)

**Tela:** como a floricultura, abrir **Produtos** e depois **Novo produto**; mostrar os campos
espécie, tipo, data de corte e vida em vaso. Cancelar e voltar à lista com os chips de vida em vaso.

> "O framework conhece só a classe abstrata `PerishableResource` e deixa aberto o método
> `criticalDeadline`, que diz até quando o item pode ser resgatado. Na Floricultura, o recurso é o
> `FlowerItem`: a vida começa no dia do corte, e o prazo é o último dia da vida em vaso. O núcleo usa
> esse prazo sem saber que é uma flor; por exemplo, o `OfferService` o usa como prazo padrão da
> oferta. Na lista, cada item mostra quanto falta para murchar."

## 3. Precificação (≈ 1 min 30 s)

**Tela:** abrir as **Rosas**, publicar a oferta com os campos em branco e mostrar R$ 3,00 → **R$
1,20**. Depois publicar a oferta da **Orquídea** e mostrar que ela fica em R$ 80,00.

> "O framework define a interface `PricingPolicy`, chamada pelo `PriceCalculator` ao publicar uma
> oferta, ao reprecificar a cada hora e ao reservar. O `PriceCalculator` garante o teto de desconto
> e que o preço nunca sobe.
>
> A `FlowerPricingPolicy` calcula dois descontos e fica com o maior. O primeiro segue a fração da
> vida em vaso já consumida: 20%, 40% e 60%. As rosas estão no último dia e saem com 60%; a orquídea
> acabou de chegar e mantém o preço. O segundo é de 50% no dia seguinte a datas como o Dia das Mães,
> que hoje não se aplica."

## 4. Regras de resgate (≈ 1 min 30 s)

**Tela:** como a consumidora, abrir **Ofertas** e tentar reservar **3** rosas: aparece "Flores de
corte só são reservadas em maços completos". Reservar **5**: aparece o código de retirada.

> "O framework define a interface `RescueRule`. O `ReservationService` executa sempre os mesmos
> passos e, no passo das regras, chama todas as regras que a aplicação declarou. A Floricultura
> declara três: maços de cinco hastes, reserva de flor de corte até uma hora antes do fechamento e
> reserva só no horário da loja. Três hastes são recusadas; cinco passam, e a consumidora recebe o
> código de retirada."

**Tela:** como a floricultura, abrir **Reservas**, **Confirmar retirada**, digitar o código e mostrar
**Retirado**.

> "Na loja, a floricultura confirma com o código, e o framework registra a venda pelo preço
> reservado."

## 5. Fechamento (≈ 20 s)

**Tela:** lista de produtos.

> "Resumindo: o framework chama os pontos flexíveis, e a Floricultura implementou o recurso, a
> precificação e as regras de resgate do jeito dela, sem mudar o núcleo. Obrigado."
