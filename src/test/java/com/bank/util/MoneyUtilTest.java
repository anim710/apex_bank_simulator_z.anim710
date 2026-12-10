package com.bank.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.bank.exception.ValidationException;

class MoneyUtilTest {

    @Test
    void parsesTypedAmountsToTwoDecimals() throws Exception {
        assertEquals(new BigDecimal("100.50"), MoneyUtil.parseAmount(" 100.5 "));
        assertEquals(new BigDecimal("7.00"), MoneyUtil.parseAmount("7"));
    }

    @Test
    void rejectsBadInput() {
        assertThrows(ValidationException.class, () -> MoneyUtil.parseAmount(""));
        assertThrows(ValidationException.class, () -> MoneyUtil.parseAmount("abc"));
        assertThrows(ValidationException.class, () -> MoneyUtil.parseAmount("-1"));
        assertThrows(ValidationException.class, () -> MoneyUtil.parseAmount("1.234"));
        assertThrows(ValidationException.class, () -> MoneyUtil.parseAmount("1000000000.01"));
    }
}
