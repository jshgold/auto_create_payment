#!/bin/zsh
set -euo pipefail

# NOTE: AGENTS.md에 별도의 테스트 실행 명령어(예: 특정 프로파일, Docker Compose 등)가
# 지정되어 있다면 아래 TEST_CMD를 동일하게 맞춰주세요.
TEST_CMD="./gradlew clean test --no-daemon"
LOG_FILE=".loop_test.log"

echo "=== [VERIFY 1/3] Running static architecture guardrails ==="
if ! bash scripts/guard-check.sh; then
  echo "❌ [VERIFY FAILED] Static guardrail check failed."
  exit 1
fi

echo "=== [VERIFY 2/3] Checking for test tampering ==="
# 기존 테스트 파일 삭제 또는 이름 변경 여부 감지
if git status --porcelain -- src/test 2>/dev/null | grep -qE "^ ?(D|R)"; then
  echo "❌ [VERIFY FAILED] Existing test file deletion or rename detected in src/test."
  exit 1
fi

# 새롭게 추가된 @Disabled / @Ignore 어노테이션 감지
if git diff -U0 -- src/test 2>/dev/null | grep -E "^\+.*@(Disabled|Ignore)" > /dev/null; then
  echo "❌ [VERIFY FAILED] Newly added @Disabled or @Ignore annotation detected in src/test."
  exit 1
fi

echo "=== [VERIFY 3/3] Running Build & Test ($TEST_CMD) ==="
if ! eval "$TEST_CMD" > "$LOG_FILE" 2>&1; then
  echo "❌ [VERIFY FAILED] Last 40 lines of $LOG_FILE:"
  tail -n 40 "$LOG_FILE"
  exit 1
fi

rm -f "$LOG_FILE"
echo "✅ [VERIFY PASSED]"
