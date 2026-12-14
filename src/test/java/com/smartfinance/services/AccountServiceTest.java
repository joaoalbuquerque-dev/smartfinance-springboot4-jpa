package com.smartfinance.services;

import com.smartfinance.dto.AccountResponseDTO;
import com.smartfinance.dto.AccountUpdateDTO;
import com.smartfinance.entities.Account;
import com.smartfinance.entities.User;
import com.smartfinance.entities.enums.AccountType;
import com.smartfinance.repositories.AccountRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {
    @InjectMocks
    private AccountService service;
    @Mock
    private AccountRepository repository;
    @Mock
    private UserService userService;

    @Test
    void updatingAccountKeepsExistingBalance() {
        User user = new User(1L, "Alex", "alex@example.com", "password");
        Account account = new Account(1L, "Old bank", new BigDecimal("150.00"), AccountType.CHECKING, user);
        when(userService.authenticated()).thenReturn(user);
        when(repository.findById(1L)).thenReturn(Optional.of(account));
        when(repository.save(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AccountResponseDTO result = service.update(1L, new AccountUpdateDTO("New bank", AccountType.SAVINGS));

        assertEquals("New bank", result.bank());
        assertEquals(AccountType.SAVINGS, result.accountType());
        assertEquals(new BigDecimal("150.00"), result.balance());
    }
}
