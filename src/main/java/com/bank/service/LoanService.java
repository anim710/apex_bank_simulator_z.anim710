package com.bank.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.logging.Logger;

import com.bank.dao.AccountDAO;
import com.bank.dao.LoanDAO;
import com.bank.dao.TransactionDAO;
import com.bank.exception.AccountNotFoundException;
import com.bank.exception.BankException;
import com.bank.exception.PermissionDeniedException;
import com.bank.exception.ValidationException;
import com.bank.model.Account;
import com.bank.model.AccountType;
import com.bank.model.Loan;
import com.bank.model.LoanStatus;
import com.bank.model.Transaction;
import com.bank.model.TransactionType;
import com.bank.model.User;
import com.bank.util.MoneyUtil;
import com.bank.util.TimeUtil;
import com.bank.util.TransactionManager;

/** Loan requests, admin approval, and monthly repayments (EMI). */
public class LoanService {

    public static final BigDecimal YEARLY_RATE = new BigDecimal("0.12");
    public static final BigDecimal MIN_AMOUNT = new BigDecimal("1000.00");
    public static final BigDecimal MAX_AMOUNT = new BigDecimal("1000000.00");
    public static final int MIN_MONTHS = 3;
    public static final int MAX_MONTHS = 60;
    /** Remind this many days before an installment is due. */
    public static final int REMINDER_DAYS_AHEAD = 3;

    private static final Logger LOG = Logger.getLogger(LoanService.class.getName());
    private static final BigDecimal MONTHS_PER_YEAR = BigDecimal.valueOf(12);

    private final TransactionManager tx;
    private final LoanDAO loanDAO;
    private final AccountDAO accountDAO;
    private final TransactionDAO transactionDAO;

    public LoanService(TransactionManager tx, LoanDAO loanDAO, AccountDAO accountDAO, TransactionDAO transactionDAO) {
        this.tx = tx;
        this.loanDAO = loanDAO;
        this.accountDAO = accountDAO;
        this.transactionDAO = transactionDAO;
    }

    /**
     * Monthly installment (EMI) = P x r x (1 + r)^n / ((1 + r)^n - 1)
     * where P = amount borrowed, r = monthly rate (yearly rate / 12), n = number of months.
     */
    public static BigDecimal calculateEmi(BigDecimal principal, BigDecimal yearlyRate, int months) {
        if (yearlyRate.signum() == 0) {
            return principal.divide(BigDecimal.valueOf(months), MoneyUtil.SCALE, RoundingMode.HALF_EVEN);
        }
        MathContext precision = MathContext.DECIMAL64;
        BigDecimal monthlyRate = yearlyRate.divide(MONTHS_PER_YEAR, precision);
        BigDecimal growth = BigDecimal.ONE.add(monthlyRate).pow(months, precision);
        BigDecimal emi = principal.multiply(monthlyRate).multiply(growth)
                .divide(growth.subtract(BigDecimal.ONE), precision);
        return MoneyUtil.round(emi);
    }

    public Loan apply(User user, String accountNumber, BigDecimal amount, int months) throws BankException {
        MoneyUtil.requireValidAmount(amount);
        if (amount.compareTo(MIN_AMOUNT) < 0 || amount.compareTo(MAX_AMOUNT) > 0) {
            throw new ValidationException("A loan must be between " + MIN_AMOUNT + " and " + MAX_AMOUNT + ".");
        }
        if (months < MIN_MONTHS || months > MAX_MONTHS) {
            throw new ValidationException("A loan must run for " + MIN_MONTHS + " to " + MAX_MONTHS + " months.");
        }
        BigDecimal emi = calculateEmi(amount, YEARLY_RATE, months);

        Loan saved = tx.inTransaction(conn -> {
            Account account = accountDAO.findByNumber(conn, accountNumber)
                    .orElseThrow(() -> new AccountNotFoundException(accountNumber));
            AccessGuard.requireOwner(user, account);
            if (account.getType() == AccountType.FIXED_DEPOSIT) {
                throw new ValidationException("Loans are paid into a savings or current account.");
            }
            Loan request = new Loan(0, user.getId(), accountNumber, amount, YEARLY_RATE, months, emi, 0,
                    LoanStatus.PENDING, TimeUtil.nowUtc());
            long id = loanDAO.save(conn, request);
            return new Loan(id, request.customerId(), accountNumber, amount, YEARLY_RATE, months, emi, 0,
                    LoanStatus.PENDING, request.createdAt());
        });
        LOG.info("Loan #" + saved.id() + " requested by user id=" + user.getId());
        return saved;
    }

    /** Approves a pending loan and pays the money into the customer's account. */
    public void approve(User admin, long loanId) throws BankException {
        AccessGuard.requireAdmin(admin);
        tx.inTransaction(conn -> {
            Loan loan = lockPendingLoan(conn, loanId);
            Account account = lockAccount(conn, loan.accountNumber());
            account.deposit(loan.amount());
            LocalDateTime now = TimeUtil.nowUtc();
            transactionDAO.save(conn, new Transaction(0, account.getAccountNumber(), TransactionType.DEPOSIT,
                    loan.amount(), null, account.getAccountNumber(), account.getBalance(), now));
            accountDAO.updateBalance(conn, account.getAccountNumber(), account.getBalance());
            loanDAO.update(conn, loanId, 0, LoanStatus.APPROVED);
            return null;
        });
        LOG.info("Loan #" + loanId + " approved by admin id=" + admin.getId());
    }

    public void reject(User admin, long loanId) throws BankException {
        AccessGuard.requireAdmin(admin);
        tx.inTransaction(conn -> {
            lockPendingLoan(conn, loanId);
            loanDAO.update(conn, loanId, 0, LoanStatus.REJECTED);
            return null;
        });
        LOG.info("Loan #" + loanId + " rejected by admin id=" + admin.getId());
    }

    /** Takes one installment from the loan's account. The last installment closes the loan. */
    public Loan payInstallment(User user, long loanId) throws BankException {
        Loan updated = tx.inTransaction(conn -> {
            Loan loan = loanDAO.findByIdForUpdate(conn, loanId)
                    .orElseThrow(() -> new ValidationException("Loan #" + loanId + " was not found."));
            if (loan.customerId() != user.getId()) {
                throw new PermissionDeniedException("Loan #" + loanId + " is not yours.");
            }
            if (loan.status() != LoanStatus.APPROVED) {
                throw new ValidationException("Loan #" + loanId + " has nothing to pay (status: " + loan.status() + ").");
            }
            Account account = lockAccount(conn, loan.accountNumber());
            // Daily withdrawal limits don't apply to loan repayments.
            account.withdraw(loan.emi(), BigDecimal.ZERO);
            transactionDAO.save(conn, new Transaction(0, account.getAccountNumber(), TransactionType.WITHDRAW,
                    loan.emi(), account.getAccountNumber(), null, account.getBalance(), TimeUtil.nowUtc()));
            accountDAO.updateBalance(conn, account.getAccountNumber(), account.getBalance());

            int paid = loan.paidInstallments() + 1;
            LoanStatus status = paid == loan.months() ? LoanStatus.CLOSED : LoanStatus.APPROVED;
            loanDAO.update(conn, loanId, paid, status);
            return new Loan(loan.id(), loan.customerId(), loan.accountNumber(), loan.amount(), loan.interestRate(),
                    loan.months(), loan.emi(), paid, status, loan.createdAt());
        });
        LOG.info("Installment " + updated.paidInstallments() + "/" + updated.months() + " paid on loan #" + loanId);
        return updated;
    }

    /** A reminder when an approved loan's next installment is due within REMINDER_DAYS_AHEAD days or overdue. */
    public static Optional<String> reminderFor(Loan loan, LocalDate today) {
        if (loan.status() != LoanStatus.APPROVED) {
            return Optional.empty();
        }
        LocalDate due = loan.nextDueDate();
        String installment = "Loan #" + loan.id() + ": installment of " + loan.emi();
        if (due.isBefore(today)) {
            return Optional.of(installment + " is OVERDUE since " + due + ".");
        }
        if (!due.isAfter(today.plusDays(REMINDER_DAYS_AHEAD))) {
            return Optional.of(installment + " is due on " + due + ".");
        }
        return Optional.empty();
    }

    public List<Loan> myLoans(User user) throws BankException {
        return tx.inTransaction(conn -> loanDAO.findByCustomer(conn, user.getId()));
    }

    public List<Loan> pendingLoans(User admin) throws BankException {
        AccessGuard.requireAdmin(admin);
        return tx.inTransaction(conn -> loanDAO.findByStatus(conn, LoanStatus.PENDING));
    }

    private Loan lockPendingLoan(Connection conn, long loanId) throws SQLException, BankException {
        Loan loan = loanDAO.findByIdForUpdate(conn, loanId)
                .orElseThrow(() -> new ValidationException("Loan #" + loanId + " was not found."));
        if (loan.status() != LoanStatus.PENDING) {
            throw new ValidationException("Loan #" + loanId + " was already " + loan.status().name().toLowerCase() + ".");
        }
        return loan;
    }

    private Account lockAccount(Connection conn, String accountNumber) throws SQLException, BankException {
        return accountDAO.findByNumberForUpdate(conn, accountNumber)
                .orElseThrow(() -> new AccountNotFoundException(accountNumber));
    }
}
