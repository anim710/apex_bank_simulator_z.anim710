package com.bank.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

    /** Money that came into and left all of a customer's accounts in one month. */
    public record MonthActivity(YearMonth month, BigDecimal moneyIn, BigDecimal moneyOut) {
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

    /** One entry per month for the last {@code months} months (this month included), oldest first. */
    public List<MonthActivity> recentActivity(User user, int months) throws BankException {
        YearMonth last = YearMonth.now();
        YearMonth first = last.minusMonths(months - 1L);
        LocalDateTime fromUtc = TimeUtil.startOfDayUtc(first.atDay(1));
        LocalDateTime toUtc = TimeUtil.startOfDayUtc(last.atEndOfMonth().plusDays(1));
        List<Transaction> rows = tx.inTransaction(conn -> {
            List<Transaction> all = new ArrayList<>();
            for (Account account : accountDAO.findByCustomer(conn, user.getId())) {
                all.addAll(transactionDAO.search(conn, account.getAccountNumber(), fromUtc, toUtc, null));
            }
            return all;
        });
        return activityByMonth(rows, first, months);
    }

    static List<MonthActivity> activityByMonth(List<Transaction> rows, YearMonth first, int months) {
        Map<YearMonth, BigDecimal[]> totals = new LinkedHashMap<>();
        for (int i = 0; i < months; i++) {
            totals.put(first.plusMonths(i), new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
        }
        for (Transaction row : rows) {
            BigDecimal[] inAndOut = totals.get(YearMonth.from(TimeUtil.toLocal(row.createdAt())));
            if (inAndOut != null) {
                int side = row.isDebit() ? 1 : 0;
                inAndOut[side] = inAndOut[side].add(row.amount());
            }
        }
        List<MonthActivity> activity = new ArrayList<>();
        totals.forEach((month, inAndOut) -> activity.add(new MonthActivity(month, inAndOut[0], inAndOut[1])));
        return activity;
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

    /** @param summaryOrNull a short text printed above the table, or null for none */
    public void exportPdf(User user, String accountNumber, LocalDate from, LocalDate to, String summaryOrNull,
                          Path file) throws BankException {
        List<Transaction> rows = history(user, accountNumber, from, to, null);
        try {
            StatementPdf.write(accountNumber, from, to, summaryOrNull, rows, file);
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
