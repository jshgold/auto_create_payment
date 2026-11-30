# Shopping Mall MVP - Antigravity (AGY) Agent Harness

## 1. 시스템 환경 및 기술 스택
- **Runtime / Framework:** Java 21, Spring Boot 4.x.x
- **Persistence:** PostgreSQL 16 (기본 포트: `15432` / MySQL 필요 시 `13306`), Spring Data JPA
- **Cache & Concurrency:** Redis 7 (기본 포트: `16379`), Redisson 3.x
- **Application Server Port:** `18080` (기본 포트 충돌 방지를 위해 기본값에 +10000 적용)
- **Security:** Spring Security, JJWT 0.12.x
- **Test & Guardrail:** JUnit 5, ArchUnit 1.3.x, Testcontainers (PostgreSQL 16 + Redis 7)
- **Message Broker:** 없음 (Kafka 도입 금지)
- **도메인 범위:** `auth`, `product`, `order`, `payment` (4개 핵심 도메인 한정)
- **배제 사항:** 장바구니, 배송, 정산, 쿠폰, 포인트 등 부가 기능 일체 제외

---

## 2. 패키지 구조 및 모듈 경계
- `com.example.mall.domain.auth`: 회원가입, 로그인, 토큰 발급/재발급
- `com.example.mall.domain.product`: 상품 관리/조회, `InventoryPort` 구현체(Adapter)
- `com.example.mall.domain.order`: 다중 품목 단건 주문 생성, 상태 머신, `OrderPort` 구현체(Adapter)
- `com.example.mall.domain.payment`: 결제 승인 Facade, Mock PG 연동, 멱등성 처리
- `com.example.mall.port.inventory`: 재고 확인, 차감, 복구 포트 인터페이스 및 DTO
- `com.example.mall.port.order`: 주문 상태 전이 및 결제 스냅샷 조회 포트 인터페이스 및 DTO
- `com.example.mall.global.config`: RedissonConfig, SecurityConfig 등 인프라 설정
- `com.example.mall.global.error`: GlobalExceptionHandler, BusinessException
- `com.example.mall.global.lock`: 명시적 분산 락 컴포넌트
- `com.example.mall.global.security`: JwtAuthenticationFilter, UserPrincipal

---

## 3. 아키텍처 가드레일 (ArchUnit 하드 제약)
빌드 시 `ArchitectureGuardrailTest`가 강제 실행되며, 위반 시 빌드가 즉시 중단된다.

1. **도메인 격리:**
   - `domain.payment`는 `domain.order` 또는 `domain.product`의 내부 Entity, Repository, Service를 직접 참조할 수 없다.
   - 도메인 간 상호작용은 오직 `port.order.OrderPort`, `port.inventory.InventoryPort` 인터페이스만 통한다.
2. **계층 단방향 흐름:**
   - `controller` -> `service` -> `repository` / `entity` 흐름만 허용한다.
   - 하위 계층의 상위 역참조 및 `controller`의 `repository` 직접 호출을 금지한다.
3. **트랜잭션 오염 방지:**
   - 외부 Mock PG 클라이언트 승인 호출 로직은 `@Transactional` 범위 밖에서 실행해야 한다.
4. **락 AOP 금지 및 커넥션 풀 보호:**
   - `@DistributedLock` 커스텀 AOP 및 `@Transactional(propagation = REQUIRES_NEW)` 사용을 금지한다.
   - Facade 서비스에서 `RedissonClient`로 락을 명시적으로 획득하고, `TransactionTemplate`으로 최소 범위 트랜잭션을 실행·커밋한 뒤 락을 해제한다.

---

## 4. 인증 및 보안 정책 (Auth & Security)
1. **토큰 전송 체계:**
   - **Access Token:** 만료 시간 약 15분. 요청 헤더 `Authorization: Bearer <token>`으로 전송하며, 컨트롤러는 `@AuthenticationPrincipal UserPrincipal`로 인증 정보를 주입받는다.
   - **Refresh Token:** 만료 시간 약 7~14일. 토큰 재발급 엔드포인트는 요청 바디/헤더(앱 환경)와 `HttpOnly; Secure; SameSite=Strict` 쿠키(웹 브라우저 환경)를 둘 다 수용해 읽도록 작성한다.
2. **RTR (Refresh Token Rotation):**
   - Refresh Token 재발급 요청 시 매번 신규 Refresh Token을 함께 발급하고 이전 토큰은 폐기한다.
   - 이미 폐기된 토큰으로 재발급 시도가 인입되면 탈취 사고로 간주하고, Redis에 저장된 해당 유저의 모든 토큰을 즉시 삭제(강제 로그아웃)한다.

---

## 5. 데이터 모델링 및 DTO 컨벤션
1. **불변 객체 강제 (Java Record):**
   - 모든 Request, Response, Port Snapshot, Command 객체는 Java `record`로 선언한다.
   - Entity는 절대 컨트롤러 응답이나 포트 반환 타입으로 외부에 직접 노출하지 않는다.
2. **금액 및 수치 타입 규칙 (원화 기준):**
   - **금액(Price, Amount, TotalAmount):** 원화(KRW) 단일 통화 기준이므로 `long` 타입을 사용한다. (`BigDecimal` 사용 금지)
   - **수량(Quantity, Stock):** `int` (0 이상의 정수)
   - **식별자:** DB PK는 `Long`, 비즈니스 주문번호는 `String` (UUID 기반)
3. **주문 모델 구조:**
   - 장바구니 기능은 없으나 1회 주문 시 여러 상품을 포함할 수 있도록 `Order`와 `OrderItem`은 1:N 관계를 갖는다.
4. **네이밍 규칙:**
   - 클라이언트 요청/응답: `*Request`, `*Response`
   - 포트 간 데이터 전송: `*Snapshot`, `*Command`, 내부 실행 문맥은 `*Context`
   - 상태값: 문자열 매직 리터럴 금지, 도메인 전용 `enum` 사용

---

## 6. 도메인 포트 및 통신 원칙 (Port Conventions)
1. **역할 분리와 단방향 책임:**
   - 도메인 간 데이터 교환 및 상태 변경은 직접 의존 대신 `port.{도메인}`에 위치한 Port 인터페이스를 통해서만 수행한다.
   - `InventoryPort`: 재고 조회, 선차감, 보상 복구 책임만 담당한다. 결제나 주문의 비즈니스 로직을 포함하지 않는다.
   - `OrderPort`: 주문 상태 검증, 승인 완료(`PAID`), 취소(`CANCELED`) 전이 및 결제용 데이터 제공 책임만 담당한다.
2. **파라미터 및 반환 규격:**
   - 포트 메서드는 엔티티를 절대 인자나 반환값으로 사용할 수 없으며, 불변 객체(`*Snapshot`, `*Command`)만을 사용한다.
   - 다중 상품 일괄 처리를 기본으로 하여, 단건 처리 메서드 남발로 인한 N+1 호출을 방지한다.
3. **예외 격리 원칙:**
   - 포트 구현체(Adapter) 내부에서 발생하는 영속성/인프라 예외는 도메인 표준 예외(`InsufficientStockException`, `OrderNotFoundException` 등)로 변환하여 호출자에게 전달한다.

---

## 7. 결제 파이프라인 및 다중 락 제어 흐름
1. **결제 요청 수신:** `Idempotency-Key` 헤더 검증 및 Redis 멱등성 캐시 확인 (중복 요청 시 기존 응답 반환).
2. **주문 검증:** `OrderPort`를 통해 주문 상태(`PENDING_PAYMENT`) 및 총 결제 금액(`long`) 일치 검증.
3. **분산 락 정렬 획득 (데드락 방지):**
   - 차감할 `productId` 목록을 **오름차순(ASC)으로 정렬**.
   - 정렬된 순서대로 `RedissonClient` 락(`lock:product:{productId}`)을 획득.
4. **재고 선차감 및 커밋:**
   - `TransactionTemplate` 내에서 `InventoryPort`를 통해 전체 상품 재고 검증 및 일괄 선차감 후 즉시 커밋.
   - 단 1개 품목이라도 재고 부족 시 전체 롤백 및 400 에러 즉시 반환.
5. **락 해제:** 트랜잭션 종료 직후 모든 상품 락 일괄 해제.
6. **외부 PG 승인 (Non-Transactional):**
   - `try-catch` 블록 내에서 Mock PG 승인 API 호출.
   - **성공:** 주문 `PAID` 전이, 결제 내역 저장, Redis 멱등 캐시 등록 후 응답 반환.
   - **실패/타임아웃:** 차감했던 전체 상품 목록에 대해 `InventoryPort` 보상 복구 호출 및 주문 `CANCELED` 처리 후 에러 응답 반환.
