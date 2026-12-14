package com.smartfinance.dto;

import com.smartfinance.entities.MovementCategory;
import java.math.BigDecimal;

public record MovementCategoryResponseDTO(Long categoryId, String categoryName,
                                          BigDecimal amount) {

    public MovementCategoryResponseDTO(MovementCategory movementCategory) {
        this(movementCategory.getCategory().getId(), movementCategory.getCategory().getName(), movementCategory.getAmount());
    }
}
