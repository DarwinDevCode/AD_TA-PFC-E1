#!/usr/bin/env bash
set -euo pipefail

: "${SGAC_TOKEN_COORDINADOR:?Define el token del coordinador de pruebas}"
: "${SGAC_TOKEN_ESTUDIANTE:?Define el token de un estudiante de pruebas}"

base="${SGAC_URL:-http://127.0.0.1:8080}"
base="${base%/}/api/v1"
tmp=$(mktemp -d)
trap 'rm -rf -- "$tmp"' EXIT

fail() {
  printf 'ERROR: %s\n' "$*" >&2
  exit 1
}

request() {
  local expected=$1 method=$2 endpoint=$3 token=$4 data=${5:-}
  local actual
  local -a flags=(--silent --show-error --max-time 10 --output "$tmp/body"
                  --dump-header "$tmp/headers" --write-out '%{http_code}'
                  --request "$method")
  if [[ -n "$token" ]]; then flags+=(--header "Authorization: Bearer $token"); fi
  if [[ -n "$data" ]]; then
    flags+=(--header 'Content-Type: application/json' --data-binary @-)
    actual=$(printf '%s' "$data" | curl "${flags[@]}" "$base$endpoint")
  else
    actual=$(curl "${flags[@]}" "$base$endpoint")
  fi
  [[ "$actual" == "$expected" ]] || fail "$method $endpoint esperaba HTTP $expected y obtuvo $actual"
  if (( expected >= 400 )); then
    grep -qi '^Content-Type: application/problem+json' "$tmp/headers" || fail "Error sin application/problem+json"
    jq -e --argjson estado "$expected" \
      '.status == $estado and ([.type, .title, .detail, .instance] | all(type == "string" and length > 0))' \
      "$tmp/body" >/dev/null || fail "Respuesta de error incompleta"
  else
    grep -Eqi '^Content-Type: application/json([;[:space:]]|$)' "$tmp/headers" || fail "Respuesta sin application/json"
  fi
}

verificar_pagina() {
  jq -e '(.contenido | type == "array") and
    ([.pagina, .tamano, .totalElementos, .totalPaginas] | all(type == "number" and . >= 0))' \
    "$tmp/body" >/dev/null || fail "Respuesta paginada incompleta"
}

crear_convocatoria() {
  local inicio=$1 fin=$2
  local datos
  datos=$(jq -cn --argjson inicio "$inicio" --argjson fin "$fin" \
    '{asignatura: "QA E2 (datos sintéticos)", requisitos: ["Certificado"], cupos: 2,
      fechaInicio: ($inicio | todateiso8601), fechaFin: ($fin | todateiso8601)}')
  request 201 POST /convocatorias "$SGAC_TOKEN_COORDINADOR" "$datos"
  grep -qi '^Location: ' "$tmp/headers" || fail "Convocatoria sin cabecera Location"
  jq -er '.id | strings | select(length > 0)' "$tmp/body"
}

datos_postulacion() {
  jq -cn --arg convocatoria "$1" \
    '{convocatoriaId: $convocatoria, documentos: [{nombre: "Certificado", referencia: "evidencia-qa"}]}'
}

request 401 GET /convocatorias ""
request 200 GET '/convocatorias?page=0&size=1' "$SGAC_TOKEN_ESTUDIANTE"
verificar_pagina
ahora=$(date -u +%s)
abierta=$(crear_convocatoria "$((ahora - 60))" "$((ahora + 600))")
cerrada=$(crear_convocatoria "$((ahora - 180))" "$((ahora - 120))")
datos=$(datos_postulacion "$abierta")
request 201 POST /postulaciones "$SGAC_TOKEN_ESTUDIANTE" "$datos"
grep -qi '^Location: ' "$tmp/headers" || fail "Postulación sin cabecera Location"
id=$(jq -er '.id | strings | select(length > 0)' "$tmp/body")
request 200 GET "/postulaciones/$id" "$SGAC_TOKEN_ESTUDIANTE"
jq -e --arg id "$id" --arg convocatoria "$abierta" \
  '.id == $id and .convocatoriaId == $convocatoria and .estado == "ENVIADA" and .validacion == "PENDIENTE"
   and ([.estudianteId, .fechaRegistro] | all(type == "string" and length > 0))
   and (.documentos | type == "array" and length > 0)' "$tmp/body" >/dev/null || fail "Postulación incompleta"
request 409 POST /postulaciones "$SGAC_TOKEN_ESTUDIANTE" "$datos"
request 422 POST /postulaciones "$SGAC_TOKEN_ESTUDIANTE" "$(datos_postulacion "$cerrada")"
request 404 POST /postulaciones "$SGAC_TOKEN_ESTUDIANTE" \
  "$(datos_postulacion '00000000-0000-4000-8000-000000000000')"

for intento in {1..20}; do
  request 200 GET '/notificaciones?page=0&size=100' "$SGAC_TOKEN_ESTUDIANTE"
  verificar_pagina
  if jq -e --arg id "$id" 'any(.contenido[];
      .referencia == $id
      and .estadoEntrega == "ENVIADO_SIMULADO"
      and ([.id, .tipo, .titulo, .mensaje, .fecha] | all(type == "string" and length > 0)))' "$tmp/body" >/dev/null; then
    printf 'PoC verificada: 401, 200, 201, 404, 409, 422 y aviso de la postulación %s.\n' "$id"
    exit 0
  fi
  sleep 2
done
fail "No se observó el aviso de la postulación $id"
