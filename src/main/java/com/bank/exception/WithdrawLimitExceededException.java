package com.bank.exception;

import java.math.BigDecimal;

public class WithdrawLimitExceededException extends BankException {

    public WithdrawLimitExceededException(BigDecimal dailyLimit, BigDecimal remainingToday) {
        super("Daily withdrawal limit is " + dailyLimit + ". You can still take out " + remainingToday + " today.");
    }
}
