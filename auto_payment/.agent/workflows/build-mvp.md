---
description: Shopping Mall MVP Step 0 및 Phase 1~7 도메인별 타겟 테스트 자율 구현 워크플로우
---
# Build Shopping Mall MVP (Autonomous Pipeline)

`AGENTS.md`와 `.agent/rules/` 규약을 준수하여 아래 Step 0부터 Phase 7까지 중단 없이 순서대로 실행한다.
각 Phase 종료 시 반드시 `bash scripts/verify-gate.sh <phase>`를 실행하여 exit 0을 확인한 뒤 다음 단계로 넘어간다.
**주의: 에이전트는 전체 테스트(`./gradlew test`, `./gradlew clean test`)를 절대 실행하지 않는다. 각 단계에서 개발한 도메인의 테스트만 통과하면 해당 단계를 종료한다.**

## Step 0: 환경 자동 부트스트랩 (Gradle Wrapper & Git Hook)
1. Git 저장소인 경우 `git config core.hooksPath .githooks` 실행.
2. 프로젝트 루트에 `./gradlew`가 없으면 아래 명령으로 Spring Boot 3.3.x Gradle 기본 뼈대를 자동 생성한다:
   ```bash
   if [ ! -x "./gradlew" ]; then
     curl -sL "https://start.spring.io/starter.zip?type=gradle-project&language=java&bootVersion=3.3.5&groupId=com.example&artifactId=mall&name=mall&packageName=com.example.mall&javaVersion=17" -o starter.zip \
       && unzip -o starter.zip -d . \
       && rm -f starter.zip \
       && chmod +x ./gradlew
   fi
   ```

## Phase 1: 프로젝트 셋업 및 가드레일 구축
1. `build.gradle` 의존성 구성:
   - Spring Boot 3.3.x (`web`, `data-jpa`, `security`, `validation`)
   - PostgreSQL 드라이버, Redisson (`org.redisson:redisson-spring-boot-starter`), JJWT 0.12.x
   - 테스트: `spring-boot-starter-test`, `archunit-junit5:1.3.0`, `org.testcontainers:junit-jupiter`, `org.testcontainers:postgresql`
2. `global` 패키지(`config`, `error`, `lock`, `security`) 기본 뼈대 및 `ArchitectureGuardrailTest` 작성.
3. Gate 검증 실행 (ArchUnit 테스트만 실행):
   ```bash
   bash scripts/verify-gate.sh phase1
   ```

## Phase 2: 도메인 포트 인터페이스 및 DTO 정의
1. `port.inventory`, `port.order` 인터페이스 및 불변 `record` DTO(`*Snapshot`, `*Command`) 작성.
2. Gate 검증 실행 (컴파일 검증):
   ```bash
   bash scripts/verify-gate.sh phase2
   ```

## Phase 3: Auth 도메인 구현 및 타겟 테스트
1. `domain.auth` 구현 (Access 헤더 + Refresh 하이브리드 쿠키/헤더 + RTR).
2. `com.example.mall.domain.auth` 패키지 하위에 Testcontainers(PostgreSQL 16 + Redis 7) 기반 테스트 작성.
3. Gate 검증 실행 (`domain.auth` 테스트만 실행):
   ```bash
   bash scripts/verify-gate.sh phase3
   ```

## Phase 4: Product 도메인 구현 및 타겟 테스트
1. `domain.product` 구현 (상품 CRUD + `InventoryPort` Adapter).
2. `com.example.mall.domain.product` 패키지 하위에 Testcontainers 기반 테스트 작성.
3. Gate 검증 실행 (`domain.product` 테스트만 실행):
   ```bash
   bash scripts/verify-gate.sh phase4
   ```

## Phase 5: Order 도메인 구현 및 타겟 테스트
1. `domain.order` 구현 (1:N 다중 품목 주문 + 상태 머신 + `OrderPort` Adapter).
2. `com.example.mall.domain.order` 패키지 하위에 Testcontainers 기반 테스트 작성.
3. Gate 검증 실행 (`domain.order` 테스트만 실행):
   ```bash
   bash scripts/verify-gate.sh phase5
   ```

## Phase 6: Payment Facade 구현 및 동시성 타겟 테스트
1. `domain.payment` 구현 (Redis 멱등성, `productId` 오름차순 락, `TransactionTemplate` 선차감, Non-Transactional Mock PG, 실패 시 재고 보상 복구 및 주문 취소).
2. `com.example.mall.domain.payment` 패키지 하위에 Testcontainers 기반 동일 상품 100건 동시 결제 통합 테스트 작성 (오버셀 0건 검증).
3. Gate 검증 실행 (`domain.payment` 테스트만 실행):
   ```bash
   bash scripts/verify-gate.sh phase6
   ```

## Phase 7: 최종 마감 (Definition of Done)
1. 전체 컴파일 및 정적 가드레일 최종 검증 실행 (전체 회귀 테스트 미실행):
   ```bash
   bash scripts/verify-gate.sh phase7
   ```
2. 통과 시 구현된 도메인별 핵심 파일 목록과 각 단계 타겟 테스트 결과를 요약 출력하고, 사용자가 전체 회귀 테스트(`./gradlew clean test`)를 직접 실행할 수 있도록 안내한 뒤 종료한다.
