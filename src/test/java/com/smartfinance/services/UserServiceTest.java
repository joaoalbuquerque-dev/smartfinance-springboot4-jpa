package com.smartfinance.services;

import com.smartfinance.dto.UserResponseDTO;
import com.smartfinance.dto.PasswordChangeRequestDTO;
import com.smartfinance.dto.UserUpdateRequestDTO;
import com.smartfinance.entities.User;
import com.smartfinance.repositories.RoleRepository;
import com.smartfinance.repositories.UserRepository;
import com.smartfinance.services.exceptions.DataBaseException;
import com.smartfinance.services.exceptions.ResourceNotFoundExcepetion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @InjectMocks
    private UserService service;
    @Mock
    private UserRepository repository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private RoleRepository roleRepository;

    @Test
    void changesPasswordOnlyAfterCheckingTheCurrentPassword() {
        UserService authenticatedService = spy(service);
        User user = new User(1L, "Ana", "ana@example.com", "old-hash");
        doReturn(user).when(authenticatedService).authenticated();
        when(passwordEncoder.matches("old-password", "old-hash")).thenReturn(true);
        when(passwordEncoder.encode("new-password")).thenReturn("new-hash");

        authenticatedService.changePassword(new PasswordChangeRequestDTO("old-password", "new-password"));

        assertEquals("new-hash", user.getPassword());
        verify(repository).save(user);
    }

    @Test
    void rejectsIncorrectCurrentPasswordAndKeepsExistingHash() {
        UserService authenticatedService = spy(service);
        User user = new User(1L, "Ana", "ana@example.com", "old-hash");
        doReturn(user).when(authenticatedService).authenticated();
        when(passwordEncoder.matches("wrong", "old-hash")).thenReturn(false);

        assertThrows(ResponseStatusException.class, () -> authenticatedService.changePassword(new PasswordChangeRequestDTO("wrong", "new-password")));
        assertEquals("old-hash", user.getPassword());
        verify(repository, never()).save(any());
        verify(passwordEncoder, never()).encode(any());
    }

    @Test
    void profileUpdateCannotBypassPasswordVerification() {
        UserService authenticatedService = spy(service);
        User user = new User(1L, "Ana", "ana@example.com", "old-hash");
        doReturn(user).when(authenticatedService).authenticated();
        assertThrows(ResponseStatusException.class, () -> authenticatedService.updateMe(new UserUpdateRequestDTO("Ana", "new-password")));
        assertEquals("old-hash", user.getPassword());
        verify(repository, never()).save(any());
    }

    @Test
    void shouldReturnUserWhenIdExists() {

        // Arrange
        User user = new User(1L, "Alex", "alex@email.com", "1234567");

        when(repository.findById(1L))
                .thenReturn(Optional.of(user));

        // Act
        UserResponseDTO result = service.findById(1L);

        // Assert
        assertNotNull(result);

        verify(repository).findById(1L);
    }

    @Test
    void shouldThrowExceptionWhenIdDoesNotExist() {

        // Arrange
        when(repository.findById(1L))
                .thenReturn(Optional.empty());

        // Act e Assert
        assertThrows(ResourceNotFoundExcepetion.class,
                () -> service.findById(1L));
    }

    @Test
    void shouldThrowExceptionWhenDeletingNonexistentUser() {

        // Arrange
        when(repository.findById(1L))
                .thenReturn(Optional.empty());

        // Act e Assert
        assertThrows(ResourceNotFoundExcepetion.class,
                () -> service.delete(1L));

        verify(repository, never()).deleteById(1L);
    }

    @Test
    void shouldDeleteUserWhenIdExists() {

        //Arrange
        User user = new User(1L, "alex", "alex@gmail.com", "1234567");
        when(repository.findById(1L))
                .thenReturn(Optional.of(user));

        //Act
        service.delete(1L);

        verify(repository, times(1)).deleteById(1L);
    }

    @Test
    void shouldThrowDataBaseExceptionWhenIntegrityViolationOccurs() {

        //Arrange
        User user = new User(1L, "alex", "alex@gmail.com", "1234567");
        when(repository.findById(1L))
                .thenReturn(Optional.of(user));

        doThrow(new DataIntegrityViolationException("Integrity violation"))
                .when(repository).deleteById(1L);

        //Act e Assert
        assertThrows(DataBaseException.class,
                () -> service.delete(1L));

        verify(repository, times(1)).deleteById(1L);
    }
}
