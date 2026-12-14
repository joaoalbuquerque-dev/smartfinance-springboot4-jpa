package com.smartfinance.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Digits;
import java.math.BigDecimal;

public record MovementCategoryRequestDTO(
        @NotNull(message = "Category ID is required")
        @Positive(message = "Category ID must be greater than zero")
        Long categoryId,

        @NotNull(message = "Category amount is required")
        @Positive(message = "Category amount must be greater than zero")
        @Digits(integer = 17, fraction = 2, message = "Category amount must have at most 17 integer digits and 2 decimal places")
        BigDecimal amount) {
}
