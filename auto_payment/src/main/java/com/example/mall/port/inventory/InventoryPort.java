package com.example.mall.port.inventory;

import java.util.List;

/**
 * 재고 조회, 선차감, 보상 복구 책임만 담당한다.
 * 모든 메서드는 다중 상품 일괄 처리를 기본으로 한다.
 */
public interface InventoryPort {

    /** 존재하지 않는 상품이 있으면 {@link ProductNotFoundException}. */
    List<StockSnapshot> getStocks(List<Long> productIds);

    /** 전체 선차감(all-or-nothing). 하나라도 부족하면 {@link InsufficientStockException}으로 전체 롤백. */
    void reserve(List<StockChangeCommand> commands);

    /** 보상 복구: 선차감했던 수량을 되돌린다. */
    void restore(List<StockChangeCommand> commands);
}
