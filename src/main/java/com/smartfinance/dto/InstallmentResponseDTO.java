package com.smartfinance.dto;

import com.smartfinance.entities.Installment;
import com.smartfinance.entities.enums.InstallmentStatus;

import java.time.LocalDate;
import java.math.BigDecimal;

public record InstallmentResponseDTO(Long id, Integer number, BigDecimal amount,
                                     LocalDate dueDate, InstallmentStatus status) {

    public InstallmentResponseDTO(Installment installment) {
        this(installment.getId(), installment.getNumber(), installment.getAmount(),
                installment.getDueDate(), installment.getStatus());
    }
}
