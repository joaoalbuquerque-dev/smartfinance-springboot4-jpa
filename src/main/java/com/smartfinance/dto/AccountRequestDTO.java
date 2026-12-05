package com.smartfinance.dto;

import com.smartfinance.entities.enums.AccountType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

public record AccountRequestDTO(
        @NotBlank(message = "Bank is required")
        String bank,

        @NotNull(message = "Balance is required")
        @PositiveOrZero(message = "The balance cannot be negative")
        Double balance,

        @NotNull(message = "Account type is required")
        AccountType accountType) {
}
