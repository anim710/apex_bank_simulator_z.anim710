package com.bank.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.logging.Logger;

import com.bank.dao.AccountDAO;
import com.bank.dao.TransactionDAO;
import com.bank.exception.AccountNotFoundException;
import com.bank.exception.BankException;
import com.bank.exception.ValidationException;
import com.bank.model.Account;
import com.bank.model.Transaction;
import com.bank.model.TransactionType;
import com.bank.model.User;
import com.bank.util.TimeUtil;
import com.bank.util.TransactionManager;

/** Statements: filtered history, monthly totals, and CSV export. */
public class ReportService {

    /** Money totals for one account over one month. */
    public record MonthlySummary(BigDecimal deposited, BigDecimal withdrawn, BigDecimal transferredIn,
                                 BigDecimal transferredOut, BigDecimal interest, BigDecimal fees,
                                 BigDecimal reversedIn, BigDecimal reversedOut) {

        public static MonthlySummary of(List<Transaction> rows) {
            BigDecimal deposited = BigDecimal.ZERO;
            BigDecimal withdrawn = BigDecimal.ZERO;
            BigDecimal transferredIn = BigDecimal.ZERO;
            BigDecimal transferredOut = BigDecimal.ZERO;
            BigDecimal interest = BigDecimal.ZERO;
            BigDecimal fees = BigDecimal.ZERO;
            BigDecimal reversedIn = BigDecimal.ZERO;
            BigDecimal reversedOut = BigDecimal.ZERO;
            for (Transaction row : rows) {
                switch (row.type()) {
                    case DEPOSIT -> deposited = deposited.add(row.amount());
                    case WITHDRAW -> withdrawn = withdrawn.add(row.amount());
                    case TRANSFER -> {
                        if (row.isDebit()) {
                            transferredOut = transferredOut.add(row.amount());
                        } else {
                            transferredIn = transferredIn.add(row.amount());
                        }
                    }
                    case INTEREST -> interest = interest.add(row.amount());
                    case FEE -> fees = fees.add(row.amount());
                    case REVERSAL -> {
                        if (row.isDebit()) {
                            reversedOut = reversedOut.add(row.amount());
                        } else {
                            reversedIn = reversedIn.add(row.amount());
                        }
                    }
                }
            }
            return new MonthlySummary(deposited, withdrawn, transferredIn, transferredOut, interest, fees,
                    reversedIn, reversedOut);
        }
    }

    private static final Logger LOG = Logger.getLogger(ReportService.class.getName());
    /** Statement columns, shared by the CSV and PDF exports. */
    static final List<String> COLUMNS = List.of("Date", "Type", "Amount", "From", "To", "Balance after");

    private final TransactionManager tx;
    private final AccountDAO accountDAO;
    private final TransactionDAO transactionDAO;

    public ReportService(TransactionManager tx, AccountDAO accountDAO, TransactionDAO transactionDAO) {
        this.tx = tx;
        this.accountDAO = accountDAO;
        this.transactionDAO = transactionDAO;
    }

    /**
     * History between two local dates (both days included), oldest first.
     *
     * @param typeOrNull only this type, or null for all types
     */
    public List<Transaction> history(User user, String accountNumber, LocalDate from, LocalDate to,
                                     TransactionType typeOrNull) throws BankException {
        if (from == null || to == null) {
            throw new ValidationException("Choose a start date and an end date.");
        }
        if (from.isAfter(to)) {
            throw new ValidationException("The start date must be before the end date.");
        }
        return tx.inTransaction(conn -> {
            Account account = accountDAO.findByNumber(conn, accountNumber)
                    .orElseThrow(() -> new AccountNotFoundException(accountNumber));
            AccessGuard.requireOwner(user, account);
            return transactionDAO.search(conn, accountNumber, TimeUtil.startOfDayUtc(from),
                    TimeUtil.startOfDayUtc(to.plusDays(1)), typeOrNull);
        });
    }

    public MonthlySummary monthlySummary(User user, String accountNumber, YearMonth month) throws BankException {
        return MonthlySummary.of(history(user, accountNumber, month.atDay(1), month.atEndOfMonth(), null));
    }

    public void exportCsv(User user, String accountNumber, LocalDate from, LocalDate to, Path file)
            throws BankException {
        List<Transaction> rows = history(user, accountNumber, from, to, null);
        try {
            Files.writeString(file, toCsv(rows), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new ValidationException("Could not save the file: " + e.getMessage());
        }
        LOG.info("Exported " + rows.size() + " rows of account " + accountNumber + " to CSV");
    }

    public void exportPdf(User user, String accountNumber, LocalDate from, LocalDate to, Path file)
            throws BankException {
        List<Transaction> rows = history(user, accountNumber, from, to, null);
        try {
            StatementPdf.write(accountNumber, from, to, rows, file);
        } catch (IOException e) {
            throw new ValidationException("Could not save the file: " + e.getMessage());
        }
        LOG.info("Exported " + rows.size() + " rows of account " + accountNumber + " to PDF");
    }

    /** Every value is a date, a type name, a number or an account number, so none needs quoting. */
    static String toCsv(List<Transaction> rows) {
        StringBuilder csv = new StringBuilder(String.join(",", COLUMNS)).append('\n');
        for (Transaction row : rows) {
            csv.append(String.join(",", cells(row))).append('\n');
        }
        return csv.toString();
    }

    /** One statement line as text, in COLUMNS order. */
    static List<String> cells(Transaction row) {
        return List.of(
                TimeUtil.formatLocal(row.createdAt()),
                row.type().name(),
                (row.isDebit() ? "-" : "+") + row.amount().toPlainString(),
                row.fromAccount() == null ? "" : row.fromAccount(),
                row.toAccount() == null ? "" : row.toAccount(),
                row.balanceAfter().toPlainString());
    }
}
