package com.example.mall.domain.product.service;

import com.example.mall.domain.product.entity.Product;
import com.example.mall.domain.product.repository.ProductRepository;
import com.example.mall.global.error.BusinessException;
import com.example.mall.global.error.ErrorCode;
import com.example.mall.port.inventory.InsufficientStockException;
import com.example.mall.port.inventory.InventoryPort;
import com.example.mall.port.inventory.ProductNotFoundException;
import com.example.mall.port.inventory.StockChangeCommand;
import com.example.mall.port.inventory.StockSnapshot;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** {@link InventoryPort} 구현체(Adapter). 영속성 예외는 도메인 표준 예외로 변환한다. */
@Service
public class InventoryPortAdapter implements InventoryPort {

    private final ProductRepository productRepository;

    public InventoryPortAdapter(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<StockSnapshot> getStocks(List<Long> productIds) {
        Set<Long> ids = Set.copyOf(productIds);
        Map<Long, Product> found = productRepository.findAllByIdIn(ids).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        return productIds.stream().distinct().map(id -> {
            Product p = found.get(id);
            if (p == null) {
                throw new ProductNotFoundException(id);
            }
            return new StockSnapshot(p.getId(), p.getName(), p.getPrice(), p.getStock());
        }).toList();
    }

    @Override
    @Transactional
    public void reserve(List<StockChangeCommand> commands) {
        try {
            for (StockChangeCommand command : sortedAndValidated(commands)) {
                if (productRepository.decreaseStock(command.productId(), command.quantity()) == 0) {
                    if (!productRepository.existsById(command.productId())) {
                        throw new ProductNotFoundException(command.productId());
                    }
                    throw new InsufficientStockException(command.productId());
                }
            }
        } catch (DataAccessException e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "inventory update failed");
        }
    }

    @Override
    @Transactional
    public void restore(List<StockChangeCommand> commands) {
        try {
            for (StockChangeCommand command : sortedAndValidated(commands)) {
                if (productRepository.increaseStock(command.productId(), command.quantity()) == 0) {
                    throw new ProductNotFoundException(command.productId());
                }
            }
        } catch (DataAccessException e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "inventory restore failed");
        }
    }

    private static List<StockChangeCommand> sortedAndValidated(List<StockChangeCommand> commands) {
        for (StockChangeCommand command : commands) {
            if (command.quantity() <= 0) {
                throw new BusinessException(ErrorCode.INVALID_REQUEST, "quantity must be positive");
            }
        }
        return commands.stream().sorted(Comparator.comparing(StockChangeCommand::productId)).toList();
    }
}
