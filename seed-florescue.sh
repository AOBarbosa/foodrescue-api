#!/usr/bin/env bash
#
# Seed de demonstração da instância Floricultura (FloRescue).
#
# Cadastra, pela API (as mesmas validações do sistema), os dados do roteiro do
# vídeo (ROTEIRO-VIDEO-FLORICULTURA.md): uma floricultura aberta 24h, três
# itens com datas de corte relativas a HOJE e um consumidor. As ofertas NÃO
# são publicadas: publicar e reservar é o que se mostra ao vivo.
#
# Uso:
#   ./seed-florescue.sh                 cadastra os dados (API rodando)
#   ./seed-florescue.sh --reset         recria o banco da Floricultura antes
#   ./seed-florescue.sh --with-sales    também registra vendas antigas dos
#                                       girassóis (para mostrar a previsão)
#
# Sem --reset, o banco precisa estar vazio: a API recusa CNPJ e e-mails repetidos.
#
# As opções podem ser combinadas. Com --reset, a API precisa ser (re)iniciada
# depois que o banco for recriado, porque o esquema é criado na subida dela; o
# script espera até ela responder.
#
# Variáveis: FLORESCUE_API_URL (padrão http://localhost:8081).

set -euo pipefail

API_URL="${FLORESCUE_API_URL:-http://localhost:8081}"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
COMPOSE_FILE="${SCRIPT_DIR}/docker-compose.yml"
DB_SERVICE="florescue-db"
PASSWORD="Flores@123"
OFFERER_EMAIL="primavera@florescue.local"
CONSUMER_EMAIL="joana@florescue.local"
CONSUMER_CPF="52998224725"

RESET=false
WITH_SALES=false
for arg in "$@"; do
    case "$arg" in
        --reset) RESET=true ;;
        --with-sales) WITH_SALES=true ;;
        -h|--help) sed -n '2,22p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
        *) printf 'Opção desconhecida: %s (use --help)\n' "$arg" >&2; exit 1 ;;
    esac
done

for cmd in curl python3; do
    command -v "$cmd" >/dev/null 2>&1 || { printf 'Erro: o comando "%s" é obrigatório.\n' "$cmd" >&2; exit 1; }
done

# --- helpers -------------------------------------------------------------

# Data relativa a hoje, no formato da API: days_ago 10 -> 2026-12-06
days_ago() { python3 -c "import datetime,sys; print(datetime.date.today()-datetime.timedelta(days=int(sys.argv[1])))" "$1"; }

# Data e hora relativas a hoje: datetime_days_ago 3 10:30 -> 2026-12-13T10:30:00
datetime_days_ago() { printf '%sT%s:00' "$(days_ago "$1")" "$2"; }

# Lê um campo (caminho com pontos) de um JSON vindo pelo stdin: json_get data.token
json_get() {
    python3 -c '
import json, sys
value = json.load(sys.stdin)
for key in sys.argv[1].split("."):
    value = value[key]
print(value)' "$1"
}

# Chama a API; falha com a mensagem do backend se o status não for 2xx.
# api METHOD PATH [JSON] [TOKEN]
api() {
    local method="$1" path="$2" body="${3:-}" token="${4:-}"
    local args=(-sS -X "$method" -H 'Content-Type: application/json' -w '\n%{http_code}')
    [[ -n "$token" ]] && args+=(-H "Authorization: Bearer ${token}")
    [[ -n "$body" ]] && args+=(--data "$body")
    local response status
    response="$(curl "${args[@]}" "${API_URL}${path}")"
    status="${response##*$'\n'}"
    response="${response%$'\n'*}"
    if [[ "$status" != 2* ]]; then
        printf '\nErro %s em %s %s:\n%s\n' "$status" "$method" "$path" "$response" >&2
        exit 1
    fi
    printf '%s' "$response"
}

wait_for_api() {
    printf 'Esperando a API em %s ' "$API_URL"
    for _ in $(seq 1 120); do
        # 200 só com o esquema criado: uma API antiga ligada a um banco vazio responde 500.
        if [[ "$(curl -s -o /dev/null -w '%{http_code}' "${API_URL}/offerers" || true)" == "200" ]]; then
            printf 'ok\n'
            return
        fi
        printf '.'
        sleep 2
    done
    printf '\nErro: a API não respondeu. Ela está rodando em %s?\n' "$API_URL" >&2
    exit 1
}

# --- 1. banco ------------------------------------------------------------

if $RESET; then
    command -v docker >/dev/null 2>&1 || { printf 'Erro: o comando "docker" é obrigatório para --reset.\n' >&2; exit 1; }
    printf 'Recriando o banco da Floricultura (%s)...\n' "$DB_SERVICE"
    docker compose --file "$COMPOSE_FILE" rm --stop --force "$DB_SERVICE" >/dev/null 2>&1
    volume="$(docker volume ls -q --filter name=florescue-db-data)"
    [[ -n "$volume" ]] && docker volume rm $volume >/dev/null
    docker compose --file "$COMPOSE_FILE" up -d "$DB_SERVICE" >/dev/null 2>&1
    until [[ "$(docker inspect -f '{{.State.Health.Status}}' "$DB_SERVICE" 2>/dev/null)" == "healthy" ]]; do sleep 1; done
    printf 'Banco recriado. Agora (re)inicie a API da Floricultura, por exemplo:\n'
    printf '  java -jar instances/florescue/target/florescue.jar\n'
fi

wait_for_api

# --- 2. floricultura -----------------------------------------------------

printf 'Cadastrando a floricultura... '
offerer="$(api POST /offerers "$(cat <<JSON
{"name": "Floricultura Primavera", "cnpj": "11444777000161",
 "address": "Rua das Rosas, 120 - Natal/RN", "category": "FLOWER_SHOP",
 "openingTime": "00:00", "closingTime": "23:59",
 "email": "${OFFERER_EMAIL}", "password": "${PASSWORD}"}
JSON
)")"
token="$(printf '%s' "$offerer" | json_get data.token)"
printf 'ok\n'

# --- 3. itens ------------------------------------------------------------
#
# Datas escolhidas para dar o mesmo desconto a qualquer hora do dia (a API mede
# a vida em vaso do início do dia do corte até as 23:59 do último dia):
#   rosas:    cortadas há 10 dias, 10 de vida -> último dia, > 90% -> 60%
#   girassóis: há 6 dias, 10 de vida          -> 54% a 64%       -> 20%
#   orquídea: há 2 dias, 30 de vida           -> < 10%           -> sem desconto

# create_flower NOME CATEGORIA PRECO ESPECIE TIPO DIAS_DESDE_O_CORTE VIDA_EM_VASO -> id
create_flower() {
    local body
    body="$(cat <<JSON
{"name": "$1", "category": "$2", "originalPrice": $3, "species": "$4",
 "flowerType": "$5", "harvestDate": "$(days_ago "$6")", "vaseLifeDays": $7}
JSON
)"
    api POST /flowers "$body" "$token" | json_get data.id
}

set_stock() { api PATCH "/flowers/$1/inventory" "{\"stockQuantity\": $2}" "$token" >/dev/null; }

printf 'Cadastrando flores e plantas... '
roses_id="$(create_flower 'Rosas vermelhas' 'Rosas' 3.00 'Rosa gallica' CUT_FLOWER 10 10)"
sunflowers_id="$(create_flower 'Girassóis' 'Girassóis' 5.00 'Helianthus annuus' CUT_FLOWER 6 10)"
orchid_id="$(create_flower 'Orquídea em vaso' 'Plantas em vaso' 80.00 'Phalaenopsis' POTTED_PLANT 2 30)"
printf 'ok\n'

# --- 4. vendas antigas (opcional, para a previsão) -------------------------
#
# A previsão de demanda exige pelo menos 5 vendas (perishrescue.forecast.min-sales).
# Uma venda por dia nos últimos 6 dias, sempre depois do corte. Cada venda
# baixa o estoque, então o estoque final é definido depois.

if $WITH_SALES; then
    printf 'Registrando vendas antigas dos girassóis... '
    set_stock "$sunflowers_id" 40
    for day in 6 5 4 3 2 1; do
        api POST /sales "{\"resourceId\": ${sunflowers_id}, \"quantity\": 2, \"soldAt\": \"$(datetime_days_ago "$day" '15:00')\"}" "$token" >/dev/null
    done
    printf 'ok (6 vendas)\n'
fi

printf 'Definindo o estoque (20 de cada)... '
set_stock "$roses_id" 20
set_stock "$sunflowers_id" 20
set_stock "$orchid_id" 20
printf 'ok\n'

# --- 5. consumidor -------------------------------------------------------

printf 'Cadastrando o consumidor... '
api POST /beneficiaries "$(cat <<JSON
{"name": "Joana Souza", "document": "${CONSUMER_CPF}",
 "email": "${CONSUMER_EMAIL}", "password": "${PASSWORD}"}
JSON
)" >/dev/null
printf 'ok\n'

# --- resumo --------------------------------------------------------------

cat <<EOF

Pronto. Dados da demonstração (frontend: http://localhost:3001):

  Floricultura  ${OFFERER_EMAIL}  /  ${PASSWORD}   (aberta das 00:00 às 23:59)
  Consumidor    ${CONSUMER_EMAIL}      /  ${PASSWORD}   (CPF 529.982.247-25)

  Item               Corte          Vida em vaso  Ao publicar a oferta
  Rosas vermelhas    $(days_ago 10)     10 dias       R\$ 3,00 -> R\$ 1,20 (60%), chip "Último dia"
  Girassóis          $(days_ago 6)     10 dias       R\$ 5,00 -> R\$ 4,00 (20%), chip "4 dias restantes"
  Orquídea em vaso   $(days_ago 2)     30 dias       R\$ 80,00, sem desconto, chip "28 dias restantes"

  Estoque: 20 unidades de cada. Nenhuma oferta publicada.
EOF
if $WITH_SALES; then
    printf '  Girassóis com 6 vendas antigas: a previsão de demanda já pode ser calculada.\n'
fi
