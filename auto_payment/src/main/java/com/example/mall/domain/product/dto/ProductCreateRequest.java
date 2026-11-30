package com.example.mall.domain.product.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;

public record ProductCreateRequest(
        @NotBlank String name,
        @PositiveOrZero long price,
        @PositiveOrZero int stock) {
}
