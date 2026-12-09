#!/usr/bin/env bash
# CodeFactory gate for the simulator (Java 25 / Maven backend + Vite / TypeScript frontend in web/).
#
# Contract (the gate depends on it):
#   - exit 0 only when the branch is fit for review;
#   - non-interactive, deterministic, no watch modes;
#   - never rewrite tracked files (no --fix, no spotless:apply, no prettier --write);
#   - runs from the job's worktree; the base checkout's copy of this file is the one that runs.
#
# Mirrors `./scripts/verify.sh --ci`, but the commands are inlined on purpose: the worktree's
# scripts/verify.sh belongs to the branch under review and could be weakened by it.
# Only build outputs are written: target/, web/node_modules/ and the gitignored
# web/src/api/schema.d.ts generated from docs/api/openapi.json.
set -euo pipefail

export CI=true
export MAVEN_OPTS="${MAVEN_OPTS:-} -Djava.awt.headless=true"

MVN="./mvnw"
if [ ! -x "$MVN" ]; then
  MVN="mvn"
fi
MVN_FLAGS=(--batch-mode --no-transfer-progress -q)

echo "▸ Backend: format check (Spotless, read-only)"
"$MVN" "${MVN_FLAGS[@]}" spotless:check

echo "▸ Backend: compile, tests, ArchUnit, OpenAPI snapshot, JaCoCo coverage, enforcer"
"$MVN" "${MVN_FLAGS[@]}" verify

echo "▸ Frontend: dependencies (clean install from package-lock.json)"
npm --prefix web ci --no-audit --no-fund --prefer-offline

echo "▸ Frontend: TS types generated from docs/api/openapi.json"
npm --prefix web run api:types

echo "▸ Frontend: format, lint, duplication, types, tests, build"
npm --prefix web run format:check
npm --prefix web run lint
npm --prefix web run duplication
npm --prefix web run typecheck
npm --prefix web run test
npm --prefix web run build

echo "✔ checks OK"
