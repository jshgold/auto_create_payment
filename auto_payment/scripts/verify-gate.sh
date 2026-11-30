#!/usr/bin/env bash
set -euo pipefail

PHASE="${1:-default}"
STATE_DIR=".agent"
RETRY_FILE="${STATE_DIR}/.retry_${PHASE}"
ANCHOR_FILE=".agent/rules/01-critical-arch-rules.md"
MAX_RETRIES=3

mkdir -p "$STATE_DIR"

fail_with_circuit_breaker() {
  local REASON="$1"
  local COUNT=0
  if [[ -f "$RETRY_FILE" ]]; then
    COUNT=$(cat "$RETRY_FILE")
  fi
  COUNT=$((COUNT + 1))
  echo "$COUNT" > "$RETRY_FILE"

  echo "[GATE FAILED: ${PHASE}] ${REASON} (시도: ${COUNT}/${MAX_RETRIES})" >&2
  if [[ -f "$ANCHOR_FILE" ]]; then
    echo "" >&2
    echo "============================================================" >&2
    cat "$ANCHOR_FILE" >&2
    echo "============================================================" >&2
    echo "" >&2
  fi

  if [[ "$COUNT" -ge "$MAX_RETRIES" ]]; then
    echo "[CIRCUIT BREAKER TRIGGERED] ${PHASE} 단계 ${MAX_RETRIES}회 연속 실패. 자율 수정을 즉시 중단하고 [FAILED PHASE], [ERROR STACK], [TRIED FIXES]를 사용자에게 보고하세요." >&2
  fi
  exit 1
}

# Step 1: Static guardrail check
if ! bash scripts/guard-check.sh; then
  fail_with_circuit_breaker "정적 가드레일 위반"
fi

# Step 2: Gradle verification by phase (Targeted tests only, NO full regression)
if [[ ! -x "./gradlew" ]]; then
  fail_with_circuit_breaker "./gradlew 실행 파일이 존재하지 않습니다."
fi

case "$PHASE" in
  phase1)
    CMD=(./gradlew test --tests "*ArchitectureGuardrailTest" --console=plain)
    ;;
  phase2)
    CMD=(./gradlew compileJava --console=plain)
    ;;
  phase3)
    CMD=(./gradlew test --tests "com.example.mall.domain.auth.*" --console=plain)
    ;;
  phase4)
    CMD=(./gradlew test --tests "com.example.mall.domain.product.*" --console=plain)
    ;;
  phase5)
    CMD=(./gradlew test --tests "com.example.mall.domain.order.*" --console=plain)
    ;;
  phase6)
    CMD=(./gradlew test --tests "com.example.mall.domain.payment.*" --console=plain)
    ;;
  phase7)
    # 전체 회귀 테스트는 사용자가 직접 실행하므로 컴파일 및 정적 검사(Step 1)만 수행
    CMD=(./gradlew compileJava compileTestJava --console=plain)
    ;;
  *)
    fail_with_circuit_breaker "알 수 없는 Phase입니다: ${PHASE} (phase1~phase7 중 지정 필요)"
    ;;
esac

if "${CMD[@]}"; then
  echo "0" > "$RETRY_FILE"
  echo "[GATE PASSED: ${PHASE}] 검증을 통과했습니다."
  exit 0
else
  fail_with_circuit_breaker "Gradle 빌드/테스트 실패 (${CMD[*]})"
fi
