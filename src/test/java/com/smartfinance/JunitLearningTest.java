package com.smartfinance;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class JunitLearningTest {

        @Test
        void shouldCalculateCorrectBalance() {

            double balance = 1000.0;
            double expense = 200.0;

            double result = balance - expense;

            assertEquals(800.0, result);
        }

        @Test
        void shouldHavePositiveBalance() {

        double balance = 1000.0;
        double expense = 200.0;

        double result = balance - expense;

        assertTrue(result > 0);
    }

    @Test
    void shouldNotHaveEnoughBalance() {

        double balance = 1000.0;
        double expense = 500.0;

        boolean hasEnoughBalance = balance >= expense;

        assertFalse(hasEnoughBalance);
    }

    @Test
    void shouldThrowExceptionWhenAmountIsNegative() {

        double amount = -100.0;

        assertThrows(IllegalArgumentException.class, () -> {
            if (amount < 0) {
                throw new IllegalArgumentException("Invalid amount");
            }
        });
    }
}


