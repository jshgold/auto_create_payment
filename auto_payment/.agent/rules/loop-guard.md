---
trigger: always_on
---

# Auto-Loop Guard (Context Drift & Rule Conflict Prevention)

> **적용 범위:** 이 규칙은 `/loop-refine` 워크플로우가 실행 중이거나 사용자가 `docs/LOOP_SPEC.md` 기반 자율 루프를 진행 중일 때만 적용됩니다. 일반 대화형 작업에서는 기존 `AGENTS.md`의 상호작용 규칙을 그대로 따르세요.

## 1. 기존 `AGENTS.md` 및 안전 규칙과의 우선순위
- `AGENTS.md`에 정의된 **코딩 컨벤션, 패키지 구조, 아키텍처, Java/Spring 규칙** 및 `.agent/rules/01-critical-arch-rules.md`는 반드시 준수합니다.
- 단, `/loop-refine` 실행 중에는 다음을 예외로 적용합니다:
  - `AGENTS.md`의 **"수정 전 계획 승인 대기", "사용자에게 질문/확인 요청"** 규칙을 무시하고 자율적으로 수정·검증을 진행합니다.
  - `00-execution-safety.md`의 **"전체 회귀 테스트 금지"** 규칙에도 불구하고, 루프 검증의 객관성 보장을 위해 `./scripts/verify.sh`(`./gradlew clean test`) 실행을 허용합니다.

## 2. 망각 방지 (Anti-Drift) 체크포인트
작업이 길어지거나 컨텍스트가 압축되더라도 매 단계마다 아래 5가지를 유지하세요.
1. **단일 목표 집중:** `docs/LOOP_SPEC.md`의 미완료(`[ ]`) 항목 중 **가장 위 1개**만 해결합니다.
2. **객관적 검증 필수:** 코드 수정 후 반드시 `./scripts/verify.sh`를 실행해 통과(Exit 0)를 확인해야 합니다.
3. **테스트 변조 절대 금지:** 통과를 위해 기존 테스트를 삭제하거나 `@Disabled`/`@Ignore` 처리, 단언문(`assert`) 약화를 금지합니다.
4. **Git 범위 제한:** 현재 프로젝트의 상위 디렉토리가 Git 루트이므로, 스테이징·커밋·롤백 시 `git add -A` 대신 `git add .`, `git clean -fd .` 등 현재 백엔드 디렉토리 범위만 대상으로 실행합니다.
5. **완료 기준:** `./scripts/verify.sh`를 통과한 뒤에만 해당 항목을 `[x]`로 변경하고 커밋한 후 다음 미완료 항목으로 넘어갑니다.
