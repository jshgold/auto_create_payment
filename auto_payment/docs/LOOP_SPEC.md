# Auto-Refinement Spec (Login / Product / Order / Payment)

## Rules
- 한 번의 사이클(Iteration)에서 미완료(`[ ]`) 항목 중 **가장 위 1개**만 해결한다.
- 기존 테스트를 삭제하거나 `@Disabled` / `@Ignore` 처리하여 통과시키는 행위를 절대 금지한다.
- 프로젝트의 `AGENTS.md`에 정의된 코딩 컨벤션, 패키지 구조, 아키텍처 규칙을 준수한다.
- 구현 후 반드시 `./scripts/verify.sh`를 통과해야만 항목을 `[x]`로 변경하고 커밋한다.

## Tasks
- [x] **Auth (로그인/인증)**: 만료되거나 위변조된 토큰 요청 시 주문·결제 API 진입 전 401/403을 반환하도록 방어 로직을 점검·보완하고 통합 테스트를 추가한다.
- [x] **Product (상품/재고 동시성)**: `AGENTS.md`의 분산 락(`RedissonClient`, `productId` ASC 정렬) 기반 재고 차감 동시성 제어를 점검·보완하고, 다중 스레드(예: 100스레드) 동시 차감 시 초과 차감이 발생하지 않는 동시성 테스트를 추가한다.
- [ ] **Order (주문 상태 전이)**: 주문 상태 전이 검증(`PENDING_PAYMENT -> PAID`, `PENDING_PAYMENT -> CANCELED` 외 역전이 및 중복 전이 금지)을 도메인 메서드에 강제하고 단위 테스트를 작성한다.
- [ ] **Payment (결제 멱등성)**: `Idempotency-Key` 기반 중복 결제 방지 로직을 점검·보완하고, 동일 키로 중복 요청 시 단 1회만 승인되는 테스트를 추가한다.
- [ ] **Compensation (보상 트랜잭션)**: 결제 승인 실패 또는 타임아웃 발생 시 선점/차감된 재고가 원복되고 주문이 `CANCELED` 처리되는 보상 로직을 점검·보완하고, Mock PG 실패/타임아웃 주입 테스트를 추가한다.
