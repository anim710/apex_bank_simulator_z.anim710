package com.bank.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

import com.bank.exception.ValidationException;

/**
 * Helpers for money. All money is BigDecimal with 2 decimal places; double would cause rounding errors.
 */
public final class MoneyUtil {

    public static final int SCALE = 2;

    /** Biggest single amount we accept. Keeps values well inside the DECIMAL(15,2) database columns. */
    public static final BigDecimal MAX_AMOUNT = new BigDecimal("1000000000.00");

    private MoneyUtil() {
    }

    /** Rounds to 2 decimal places using banker's rounding (half to even). */
    public static BigDecimal round(BigDecimal value) {
        return value.setScale(SCALE, RoundingMode.HALF_EVEN);
    }

    public static void requireValidAmount(BigDecimal amount) throws ValidationException {
        if (amount == null || amount.signum() <= 0) {
            throw new ValidationException("Amount must be greater than zero");
        }
        if (amount.stripTrailingZeros().scale() > SCALE) {
            throw new ValidationException("Amount can have at most 2 decimal places");
        }
        if (amount.compareTo(MAX_AMOUNT) > 0) {
            throw new ValidationException("Amount can't be more than " + MAX_AMOUNT);
        }
    }

    /** Turns text typed by the user into a valid amount, or explains what is wrong with it. */
    public static BigDecimal parseAmount(String text) throws ValidationException {
        if (text == null || text.isBlank()) {
            throw new ValidationException("Enter an amount");
        }
        BigDecimal amount;
        try {
            amount = new BigDecimal(text.trim());
        } catch (NumberFormatException e) {
            throw new ValidationException("'" + text.trim() + "' is not a valid amount");
        }
        requireValidAmount(amount);
        return round(amount);
    }
}
