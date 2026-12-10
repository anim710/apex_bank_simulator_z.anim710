package com.bank.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A loan request, and once approved, its repayment progress.
 *
 * @param accountNumber account the loan is paid into, and repaid from
 * @param interestRate  yearly rate, e.g. 0.12 = 12% a year
 * @param emi           fixed monthly installment
 */
public record Loan(long id, long customerId, String accountNumber, BigDecimal amount, BigDecimal interestRate,
                   int months, BigDecimal emi, int paidInstallments, LoanStatus status, LocalDateTime createdAt) {

    public int remainingInstallments() {
        return months - paidInstallments;
    }

    /** Installment n is due n months after the loan was requested. */
    public LocalDate nextDueDate() {
        return createdAt.toLocalDate().plusMonths(paidInstallments + 1L);
    }
}
