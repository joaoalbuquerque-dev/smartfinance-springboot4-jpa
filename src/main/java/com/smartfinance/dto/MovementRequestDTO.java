package com.smartfinance.dto;

import com.smartfinance.entities.enums.TransactionType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Digits;

import java.time.Instant;
import java.math.BigDecimal;
import java.util.List;

public record MovementRequestDTO(
        String description,

        @NotNull(message = "Amount is required")
        @Positive(message = "Amount must be greater than zero")
        @Digits(integer = 17, fraction = 2, message = "Amount must have at most 17 integer digits and 2 decimal places")
        BigDecimal amount,

        @NotNull(message = "Transaction date is required")
        Instant transactionDate,

        @NotNull(message = "Transaction type is required")
        TransactionType transactionType,

        @NotNull(message = "Account ID is required")
        @Positive(message = "Account ID must be greater than zero")
        Long accountId,

        @NotNull(message = "Category ID is required")
        @Positive(message = "Category ID must be greater than zero")
        Long categoryId,

        @NotNull(message = "Installments list is required")
        List<@NotNull(message = "Installment is required")
                @Valid InstallmentRequestDTO> installments) {
}
