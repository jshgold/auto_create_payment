---
trigger: always_on
---
# Execution Safety, Auto-Trigger & Circuit Breaker Rules

1. **단일 명령 자동 트리거 (One-Shot Trigger):**
   - 사용자가 `"개발 진행해"`, `"진행해"`, `"시작해"`, `"구현해"` 등 개발 착수 의사를 밝히면, 추가 질문이나 확인 없이 즉시 `.agent/workflows/build-mvp.md`의 Step 0부터 Phase 7까지 전체 파이프라인을 자율 실행한다.
2. **자율 파이프라인 진행 (No Interactive Prompting):**
   - 각 Phase 완료 후 `bash scripts/verify-gate.sh <phase>`가 통과(exit 0)하면 사용자 컨펌 없이 즉시 다음 Phase로 진행한다.
3. **타겟 테스트 강제 및 회귀 테스트 금지 (Scoped Testing Only):**
   - 각 기능/도메인 개발 완료 시 반드시 해당 패키지의 테스트를 작성하고, `verify-gate.sh`를 통해 **방금 개발한 도메인 테스트만** 실행하여 통과 여부를 검증한다.
   - `./gradlew test` 또는 `./gradlew clean test`와 같은 전체 회귀 테스트는 에이전트가 절대 실행하지 않는다. 전체 회귀 테스트는 최종 완료 후 사용자가 직접 수행한다.
4. **자가 치유 서킷 브레이커 (Max Retries = 3):**
   - Gate 검증 실패 시 에러 로그와 Memory Anchor를 참고하여 스스로 수정하되, **동일 Phase당 최대 3회**까지만 재시도한다.
   - `scripts/verify-gate.sh`가 `[CIRCUIT BREAKER TRIGGERED]`를 출력하면 즉시 작업을 중단하고 `[FAILED PHASE]`, `[ERROR STACK]`, `[TRIED FIXES]`만 출력한 뒤 종료한다.
5. **가드레일 우회 절대 금지:**
   - 테스트 통과를 위해 `@Disabled` 추가, `ArchitectureGuardrailTest` 주석 처리/약화, 락 범위 임의 확장, 인터페이스 규약 훼손을 금지한다.
6. **선행 단계 코드 보호:**
   - 이미 Gate를 통과한 이전 Phase의 Port 인터페이스, 완료된 도메인 코드 및 `global` 인프라 설정을 임의로 변경하지 않는다.
7. **임시 구현 금지:**
   - `// TODO`, `return null;`, `throw new UnsupportedOperationException()`을 남기지 않는다.
