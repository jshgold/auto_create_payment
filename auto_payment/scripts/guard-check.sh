#!/usr/bin/env bash
set -euo pipefail

ANCHOR_FILE=".agent/rules/01-critical-arch-rules.md"

print_anchor() {
  if [[ -f "$ANCHOR_FILE" ]]; then
    echo "" >&2
    echo "============================================================" >&2
    cat "$ANCHOR_FILE" >&2
    echo "============================================================" >&2
    echo "" >&2
  fi
}

if [[ ! -d "src" ]]; then
  exit 0
fi

VIOLATIONS=0

# 1. Forbidden Java annotations / types
if grep -rnE "@DistributedLock|REQUIRES_NEW|@Disabled|BigDecimal" src/ --include="*.java" >/dev/null 2>&1; then
  echo "[GUARDRAIL VIOLATION] 금지된 패턴이 감지되었습니다 (@DistributedLock, REQUIRES_NEW, @Disabled, BigDecimal):" >&2
  grep -rnE "@DistributedLock|REQUIRES_NEW|@Disabled|BigDecimal" src/ --include="*.java" >&2
  VIOLATIONS=1
fi

# 2. ArchUnit test bypass check
if find src/test -name "ArchitectureGuardrailTest.java" 2>/dev/null | grep -q .; then
  if grep -rnE "//.*@ArchTest" src/test --include="ArchitectureGuardrailTest.java" >/dev/null 2>&1; then
    echo "[GUARDRAIL VIOLATION] ArchitectureGuardrailTest의 규칙이 주석 처리되었습니다:" >&2
    grep -rnE "//.*@ArchTest" src/test --include="ArchitectureGuardrailTest.java" >/dev/null 2>&1
    VIOLATIONS=1
  fi
fi

# 3. Leftover TODO / stub implementations in main source
if [[ -d "src/main" ]]; then
  if grep -rnE "//[[:space:]]*TODO|UnsupportedOperationException" src/main --include="*.java" >/dev/null 2>&1; then
    echo "[GUARDRAIL VIOLATION] 미구현 코드(TODO / UnsupportedOperationException)가 남아있습니다:" >&2
    grep -rnE "//[[:space:]]*TODO|UnsupportedOperationException" src/main --include="*.java" >&2
    VIOLATIONS=1
  fi
fi

if [[ "$VIOLATIONS" -ne 0 ]]; then
  print_anchor
  exit 1
fi

echo "[GUARDRAIL OK] 정적 아키텍처 가드레일 통과"
exit 0
