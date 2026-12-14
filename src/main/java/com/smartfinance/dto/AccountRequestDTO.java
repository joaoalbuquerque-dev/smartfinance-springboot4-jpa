package com.smartfinance.dto;

import com.smartfinance.entities.enums.AccountType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Digits;
import java.math.BigDecimal;

public record AccountRequestDTO(
        @NotBlank(message = "Bank is required")
        String bank,

        @NotNull(message = "Balance is required")
        @PositiveOrZero(message = "The balance cannot be negative")
        @Digits(integer = 17, fraction = 2, message = "Balance must have at most 17 integer digits and 2 decimal places")
        BigDecimal balance,

        @NotNull(message = "Account type is required")
        AccountType accountType) {
}
