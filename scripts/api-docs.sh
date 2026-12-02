#!/usr/bin/env bash
#
# Regenera docs/api/openapi.json desde los controllers y los tipos TS del frontend.
#
set -euo pipefail
cd "$(dirname "$0")/.."

MVN="./mvnw"
if [ ! -x "$MVN" ]; then
  MVN="mvn"
fi

OPENAPI_UPDATE=true "$MVN" -q test -Dtest=OpenApiSnapshotTest
npm --prefix web run api:format --if-present
npm --prefix web run api:types --if-present

echo "✔ docs/api/openapi.json y web/src/api/schema.d.ts actualizados"
