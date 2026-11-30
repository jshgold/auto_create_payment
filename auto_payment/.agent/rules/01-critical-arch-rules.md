---
trigger: always_on
---
# [MEMORY ANCHOR] CRITICAL ARCHITECTURE RULES

1. 금액은 반드시 `long` (`BigDecimal` 금지), 수량은 `int`, 모든 DTO/Snapshot/Command는 Java `record`.
2. `domain.payment`는 `domain.order`/`domain.product` 내부 참조 절대 금지 (오직 `Port` 인터페이스만 사용).
3. `@DistributedLock` AOP 및 `@Transactional(propagation = REQUIRES_NEW)` 절대 금지.
4. 락은 Facade에서 `RedissonClient`로 명시적 획득 -> `TransactionTemplate`으로 최소 트랜잭션 커밋 -> 락 해제 순서 고정.
5. 다중 상품 주문(1:N) 락 획득 시 데드락 방지를 위해 반드시 `productId` 오름차순(ASC) 정렬 후 획득.
6. Mock PG 호출은 반드시 `@Transactional` 밖에서 실행, 실패 시 즉시 재고 보상 복구 및 주문 취소.
7. Refresh Token은 앱(Header/Body) + 웹(`HttpOnly; Secure; SameSite=Strict` 쿠키) 하이브리드 지원 및 RTR(재사용 감지 시 전체 로그아웃) 필수.
8. 테스트 통과를 위한 `@Disabled`, ArchUnit 주석 처리 등 가드레일 우회 절대 금지.
9. 통합 테스트(Phase 3~6)는 로컬 DB 의존 대신 Testcontainers(PostgreSQL 16 + Redis 7)로 독립 실행.
10. 동일 Phase 내 자가 수정은 최대 3회까지만 허용. 3회 실패 시 즉시 중단 후 보고.
