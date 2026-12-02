#!/usr/bin/env bash
#
# Punto de entrada único de verificación.
# Humanos y agentes ejecutan exactamente esto antes de dar una tarea por terminada.
#
set -euo pipefail
cd "$(dirname "$0")/.."

MVN="./mvnw"
if [ ! -x "$MVN" ]; then
  MVN="mvn"
fi

if [ "${1:-}" = "--ci" ]; then
  echo "▸ Formateo (Spotless check, sin mutar archivos)"
  "$MVN" -q spotless:check
else
  echo "▸ Formateo (Spotless apply)"
  "$MVN" -q spotless:apply
fi

echo "▸ Backend: compilación, tests y análisis"
"$MVN" -q verify

if [ -f web/package.json ]; then
  echo "▸ Frontend: dependencias"
  if [ ! -d web/node_modules ]; then
    if [ -f web/package-lock.json ]; then
      npm --prefix web ci --no-audit --no-fund
    else
      npm --prefix web install --no-audit --no-fund
    fi
  fi

  echo "▸ Frontend: tipos generados desde OpenAPI"
  npm --prefix web run api:types --if-present

  echo "▸ Frontend: formato, lint, duplicación, tipos y tests"
  npm --prefix web run format:check --if-present
  npm --prefix web run lint --if-present
  npm --prefix web run duplication --if-present
  npm --prefix web run typecheck --if-present
  npm --prefix web run test --if-present
fi

echo "✔ verify OK"
