package com.smartfinance.dto;

import com.smartfinance.entities.enums.AccountType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record AccountUpdateDTO(
        @NotBlank(message = "Bank is required")
        String bank,

        @NotNull(message = "Account type is required")
        AccountType accountType) {
}
