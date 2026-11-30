package com.example.mall.domain.payment.service;

import com.example.mall.domain.payment.client.PgApproval;
import com.example.mall.domain.payment.client.PgApprovalRequest;
import com.example.mall.domain.payment.client.PgClient;
import com.example.mall.domain.payment.dto.PaymentRequest;
import com.example.mall.domain.payment.dto.PaymentResponse;
import com.example.mall.domain.payment.entity.Payment;
import com.example.mall.domain.payment.entity.PaymentStatus;
import com.example.mall.domain.payment.repository.PaymentRepository;
import com.example.mall.global.error.BusinessException;
import com.example.mall.global.error.ErrorCode;
import com.example.mall.global.lock.LockKeys;
import com.example.mall.port.inventory.InventoryPort;
import com.example.mall.port.inventory.StockChangeCommand;
import com.example.mall.port.order.InvalidOrderStateException;
import com.example.mall.port.order.OrderItemSnapshot;
import com.example.mall.port.order.OrderNotFoundException;
import com.example.mall.port.order.OrderPort;
import com.example.mall.port.order.OrderStatus;
import com.example.mall.port.order.PaymentOrderSnapshot;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import org.redisson.api.RBucket;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 결제 승인 Facade.
 * 멱등성 확인 -> 주문 검증 -> productId ASC 락 획득 -> 최소 트랜잭션 선차감/커밋 -> 락 해제
 * -> (트랜잭션 밖) PG 승인 -> 성공: PAID + 결제 저장 / 실패: 재고 복구 + CANCELED.
 * 이 클래스에는 @Transactional을 사용하지 않는다.
 */
@Service
public class PaymentFacade {

    private static final Logger log = LoggerFactory.getLogger(PaymentFacade.class);
    private static final long LOCK_WAIT_SECONDS = 15;
    private static final Duration IN_FLIGHT_TTL = Duration.ofSeconds(60);
    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 100;

    private final RedissonClient redisson;
    private final TransactionTemplate transactionTemplate;
    private final OrderPort orderPort;
    private final InventoryPort inventoryPort;
    private final PgClient pgClient;
    private final PaymentRepository paymentRepository;
    private final PaymentIdempotencyStore idempotencyStore;

    public PaymentFacade(RedissonClient redisson, TransactionTemplate transactionTemplate, OrderPort orderPort,
                         InventoryPort inventoryPort, PgClient pgClient, PaymentRepository paymentRepository,
                         PaymentIdempotencyStore idempotencyStore) {
        this.redisson = redisson;
        this.transactionTemplate = transactionTemplate;
        this.orderPort = orderPort;
        this.inventoryPort = inventoryPort;
        this.pgClient = pgClient;
        this.paymentRepository = paymentRepository;
        this.idempotencyStore = idempotencyStore;
    }

    public PaymentResponse pay(Long userId, String idempotencyKey, PaymentRequest request) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "invalid Idempotency-Key");
        }
        String cacheKey = userId + ":" + idempotencyKey;

        var cached = idempotencyStore.findCompleted(cacheKey);
        if (cached.isPresent()) {
            return cached.get();
        }
        if (!idempotencyStore.begin(cacheKey)) {
            return idempotencyStore.findCompleted(cacheKey).orElseThrow(() -> new BusinessException(
                    ErrorCode.DUPLICATE_PAYMENT_REQUEST, "payment request is already being processed"));
        }

        boolean completed = false;
        try {
            PaymentResponse response = process(userId, idempotencyKey, request);
            idempotencyStore.complete(cacheKey, response);
            completed = true;
            return response;
        } finally {
            if (!completed) {
                idempotencyStore.abort(cacheKey);
            }
        }
    }

    private PaymentResponse process(Long userId, String idempotencyKey, PaymentRequest request) {
        String orderNumber = request.orderNumber();

        RBucket<String> inFlight = redisson.getBucket("payment:inflight:" + orderNumber, StringCodec.INSTANCE);
        if (!inFlight.trySet("1", IN_FLIGHT_TTL.toSeconds(), TimeUnit.SECONDS)) {
            throw new BusinessException(ErrorCode.DUPLICATE_PAYMENT_REQUEST, "order is already being paid");
        }
        try {
            PaymentOrderSnapshot order = validateOrder(userId, request);
            List<StockChangeCommand> commands = toCommands(order.items());

            reserveStock(commands);

            PgApproval approval;
            try {
                approval = pgClient.approve(new PgApprovalRequest(orderNumber, order.totalAmount()));
            } catch (RuntimeException e) {
                log.warn("PG approval failed for order {}", orderNumber, e);
                compensate(commands, orderNumber);
                throw new BusinessException(ErrorCode.PAYMENT_FAILED, "payment approval failed");
            }

            try {
                transactionTemplate.executeWithoutResult(status -> {
                    orderPort.markPaid(orderNumber);
                    paymentRepository.save(new Payment(orderNumber, userId, order.totalAmount(),
                            approval.approvalId(), idempotencyKey));
                });
            } catch (RuntimeException e) {
                log.error("Failed to persist approved payment for order {}", orderNumber, e);
                cancelAtPg(approval);
                compensate(commands, orderNumber);
                throw new BusinessException(ErrorCode.PAYMENT_FAILED, "payment could not be recorded");
            }
            return new PaymentResponse(orderNumber, order.totalAmount(), PaymentStatus.APPROVED, approval.approvalId());
        } finally {
            inFlight.delete();
        }
    }

    private PaymentOrderSnapshot validateOrder(Long userId, PaymentRequest request) {
        PaymentOrderSnapshot order = orderPort.getPaymentSnapshot(request.orderNumber());
        if (!order.userId().equals(userId)) {
            throw new OrderNotFoundException(request.orderNumber());
        }
        if (order.status() != OrderStatus.PENDING_PAYMENT) {
            throw new InvalidOrderStateException(order.orderNumber(), order.status());
        }
        if (order.totalAmount() != request.amount()) {
            throw new BusinessException(ErrorCode.AMOUNT_MISMATCH, "amount does not match order total");
        }
        return order;
    }

    /** productId 오름차순으로 락 획득 -> 최소 범위 트랜잭션 선차감/커밋 -> 락 해제. */
    private void reserveStock(List<StockChangeCommand> commands) {
        List<RLock> acquired = new ArrayList<>();
        try {
            for (StockChangeCommand command : commands) {
                RLock lock = redisson.getLock(LockKeys.product(command.productId()));
                if (!lock.tryLock(LOCK_WAIT_SECONDS, TimeUnit.SECONDS)) {
                    throw new BusinessException(ErrorCode.LOCK_ACQUISITION_FAILED, "could not acquire product lock");
                }
                acquired.add(lock);
            }
            transactionTemplate.executeWithoutResult(status -> inventoryPort.reserve(commands));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.LOCK_ACQUISITION_FAILED, "interrupted while acquiring lock");
        } finally {
            releaseAll(acquired);
        }
    }

    private void releaseAll(List<RLock> locks) {
        for (int i = locks.size() - 1; i >= 0; i--) {
            RLock lock = locks.get(i);
            try {
                if (lock.isHeldByCurrentThread()) {
                    lock.unlock();
                }
            } catch (RuntimeException e) {
                log.warn("Failed to release lock {}", lock.getName(), e);
            }
        }
    }

    private void compensate(List<StockChangeCommand> commands, String orderNumber) {
        try {
            inventoryPort.restore(commands);
        } catch (RuntimeException e) {
            log.error("Stock compensation failed for order {}", orderNumber, e);
        }
        try {
            orderPort.markCanceled(orderNumber);
        } catch (RuntimeException e) {
            log.error("Order cancel failed for order {}", orderNumber, e);
        }
    }

    private void cancelAtPg(PgApproval approval) {
        try {
            pgClient.cancel(approval.approvalId());
        } catch (RuntimeException e) {
            log.error("PG cancel failed for approval {}", approval.approvalId(), e);
        }
    }

    /** 동일 상품 합산 + productId 오름차순 정렬(데드락 방지). */
    private static List<StockChangeCommand> toCommands(List<OrderItemSnapshot> items) {
        Map<Long, Integer> merged = new TreeMap<>();
        for (OrderItemSnapshot item : items) {
            merged.merge(item.productId(), item.quantity(), Integer::sum);
        }
        return merged.entrySet().stream()
                .map(e -> new StockChangeCommand(e.getKey(), e.getValue()))
                .toList();
    }
}
