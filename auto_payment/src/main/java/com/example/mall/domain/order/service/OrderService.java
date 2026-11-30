package com.example.mall.domain.order.service;

import com.example.mall.domain.order.dto.CreateOrderRequest;
import com.example.mall.domain.order.dto.OrderItemRequest;
import com.example.mall.domain.order.dto.OrderItemResponse;
import com.example.mall.domain.order.dto.OrderResponse;
import com.example.mall.domain.order.entity.Order;
import com.example.mall.domain.order.entity.OrderItem;
import com.example.mall.domain.order.repository.OrderRepository;
import com.example.mall.port.inventory.InsufficientStockException;
import com.example.mall.port.inventory.InventoryPort;
import com.example.mall.port.inventory.StockSnapshot;
import com.example.mall.port.order.OrderNotFoundException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final InventoryPort inventoryPort;

    public OrderService(OrderRepository orderRepository, InventoryPort inventoryPort) {
        this.orderRepository = orderRepository;
        this.inventoryPort = inventoryPort;
    }

    /** 다중 품목 단건 주문 생성. 동일 상품이 중복되면 수량을 합산한다. */
    @Transactional
    public OrderResponse create(Long userId, CreateOrderRequest request) {
        Map<Long, Integer> quantities = new LinkedHashMap<>();
        for (OrderItemRequest item : request.items()) {
            quantities.merge(item.productId(), item.quantity(), Integer::sum);
        }
        List<StockSnapshot> stocks = inventoryPort.getStocks(List.copyOf(quantities.keySet()));

        long total = 0;
        for (StockSnapshot stock : stocks) {
            int quantity = quantities.get(stock.productId());
            if (stock.stock() < quantity) {
                throw new InsufficientStockException(stock.productId());
            }
            total = Math.addExact(total, Math.multiplyExact(stock.unitPrice(), (long) quantity));
        }
        Order order = new Order(UUID.randomUUID().toString(), userId, total);
        for (StockSnapshot stock : stocks) {
            order.addItem(new OrderItem(order, stock.productId(), stock.name(), stock.unitPrice(),
                    quantities.get(stock.productId())));
        }
        return toResponse(orderRepository.save(order));
    }

    @Transactional(readOnly = true)
    public OrderResponse get(Long userId, String orderNumber) {
        Order order = orderRepository.findByOrderNumber(orderNumber)
                .filter(o -> o.getUserId().equals(userId))
                .orElseThrow(() -> new OrderNotFoundException(orderNumber));
        return toResponse(order);
    }

    private static OrderResponse toResponse(Order order) {
        List<OrderItemResponse> items = order.getItems().stream()
                .map(i -> new OrderItemResponse(i.getProductId(), i.getProductName(), i.getUnitPrice(), i.getQuantity()))
                .toList();
        return new OrderResponse(order.getOrderNumber(), order.getStatus(), order.getTotalAmount(), items);
    }
}
