package com.smartfinance.dto;

import com.smartfinance.entities.Account;
import com.smartfinance.entities.enums.AccountType;
import java.math.BigDecimal;

public record AccountResponseDTO(Long id, String bank, BigDecimal balance,
                                 AccountType accountType, String userName) {

    public AccountResponseDTO(Account account) {
        this(account.getId(), account.getBank(), account.getBalance(),
                account.getAccountType(), account.getUser().getName());
    }
}
