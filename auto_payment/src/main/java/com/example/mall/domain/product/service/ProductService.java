package com.example.mall.domain.product.service;

import com.example.mall.domain.product.dto.ProductCreateRequest;
import com.example.mall.domain.product.dto.ProductResponse;
import com.example.mall.domain.product.entity.Product;
import com.example.mall.domain.product.repository.ProductRepository;
import com.example.mall.port.inventory.ProductNotFoundException;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {

    private final ProductRepository productRepository;

    public ProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    @Transactional
    public ProductResponse create(ProductCreateRequest request) {
        return toResponse(productRepository.save(new Product(request.name(), request.price(), request.stock())));
    }

    @Transactional(readOnly = true)
    public ProductResponse get(Long id) {
        return productRepository.findById(id)
                .map(ProductService::toResponse)
                .orElseThrow(() -> new ProductNotFoundException(id));
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> list() {
        return productRepository.findAll().stream().map(ProductService::toResponse).toList();
    }

    private static ProductResponse toResponse(Product p) {
        return new ProductResponse(p.getId(), p.getName(), p.getPrice(), p.getStock());
    }
}
