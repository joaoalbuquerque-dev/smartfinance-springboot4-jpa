package com.smartfinance;

import com.smartfinance.dto.UserResponseDTO;
import com.smartfinance.entities.User;
import com.smartfinance.repositories.RoleRepository;
import com.smartfinance.repositories.UserRepository;
import com.smartfinance.services.UserService;
import com.smartfinance.services.exceptions.DataBaseException;
import com.smartfinance.services.exceptions.ResourceNotFoundExcepetion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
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

        verify(repository, never()).deleteById(1L);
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
