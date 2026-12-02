---
description: docs/LOOP_SPEC.md의 미완료 항목을 하나씩 자동으로 보완·검증·커밋하는 자율 루프 엔지니어링 워크플로우
---

# Autonomous Loop Refinement Workflow (`/loop-refine`)

사용자에게 중간 확인이나 승인을 요청하지 말고, 아래 절차를 모든 `[ ]` 항목이 완료되거나 실패 중단 조건에 도달할 때까지 자율적으로 반복 실행하세요.

## 0. 사전 안전장치 (최초 1회)
1. 터미널에서 `git status --porcelain .`을 확인합니다. (현재 프로젝트의 상위 디렉토리가 Git 루트이므로, 현재 백엔드 디렉토리 기준으로 확인합니다.)
   - 커밋되지 않은 변경사항이 있다면 기존 작업 보호를 위해 즉시 중단하고 사용자에게 커밋/스태시를 요청하세요.
2. 별도 브랜치로 전환합니다:
   ```zsh
   git checkout -b auto/loop-refinement 2>/dev/null || git checkout auto/loop-refinement
   ```
3. 검증 스크립트 실행 권한을 보장합니다:
   ```zsh
   chmod +x scripts/verify.sh scripts/guard-check.sh
   ```

## 1. 루프 사이클 (미완료 `[ ]` 항목이 없을 때까지 반복)

### Step 1: 대상 태스크 선택
- `docs/LOOP_SPEC.md`를 읽고 미완료(`- [ ]`) 항목 중 **가장 위 1개**를 선택합니다.
- 미완료 항목이 더 이상 없으면 루프를 종료하고 전체 완료 리포트를 출력합니다.

### Step 2: 분석 및 구현
- `AGENTS.md`의 코딩 컨벤션과 아키텍처 규칙을 준수하며, 선택한 항목의 결함을 보완합니다.
- 결함이 재발하지 않음을 증명하는 테스트 코드(통합/동시성/단위/실패 주입 테스트)를 반드시 함께 작성합니다.

### Step 3: 객관적 검증 (항목당 최대 3회 재시도)
// turbo
- 터미널에서 `./scripts/verify.sh`를 실행합니다.
- **실패 시:** 출력된 에러 로그(`.loop_test.log`)를 분석해 원인을 수정하고 `./scripts/verify.sh`를 다시 실행합니다. (최대 3회 시도)
- **3회 연속 실패 시 (자동 롤백 및 중단):**
  ```zsh
  rm -f .loop_test.log
  git checkout -- .
  git clean -fd .
  ```
  위 명령으로 현재 백엔드 디렉토리의 망가진 상태를 깨끗하게 롤백한 뒤, 어떤 항목에서 어떤 원인으로 실패했는지 요약하고 루프를 종료합니다.

### Step 4: 체크 및 커밋 후 다음 루프 진입
- `./scripts/verify.sh`를 통과하면:
  1. `docs/LOOP_SPEC.md`의 해당 항목을 `- [x]`로 수정합니다.
  2. 현재 백엔드 디렉토리의 변경사항만 커밋합니다 (`git add -A`는 상위 Git 루트 전체를 스테이징하므로 사용하지 않습니다):
     ```zsh
     rm -f .loop_test.log
     git add .
     git commit -m "chore(auto-loop): complete <항목명>"
     ```
  3. **사용자에게 묻지 말고 즉시 Step 1로 돌아가 다음 미완료 항목을 진행합니다.**
