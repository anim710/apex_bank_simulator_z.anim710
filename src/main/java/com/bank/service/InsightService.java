package com.bank.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.logging.Logger;

import com.bank.ai.AiClient;
import com.bank.dao.AccountDAO;
import com.bank.dao.LoanDAO;
import com.bank.dao.TransactionDAO;
import com.bank.exception.AccountNotFoundException;
import com.bank.exception.AiUnavailableException;
import com.bank.exception.BankException;
import com.bank.model.Account;
import com.bank.model.FraudFlag;
import com.bank.model.Loan;
import com.bank.model.Transaction;
import com.bank.model.User;
import com.bank.service.ReportService.MonthlySummary;
import com.bank.util.TimeUtil;
import com.bank.util.TransactionManager;

/**
 * Short AI-written explanations of numbers the app already has. The AI only reads and explains: it never moves
 * money or changes anything. Prompts carry amounts, dates and types only, never a name, NID, phone, email or
 * account number, because a free AI tier may keep what it is sent.
 */
public class InsightService {

    static final String BASE_INSTRUCTIONS = "You are an assistant inside the Apex Bank desktop app. "
            + "Answer in plain text only: no markdown, no bullet symbols, no headings. "
            + "Use only the numbers you are given and never invent figures. Do not add a currency symbol. ";

    private static final Logger LOG = Logger.getLogger(InsightService.class.getName());

    /** How far back the history sent with a fraud flag goes. */
    static final int FLAG_HISTORY_DAYS = 7;
    /** How far back the history sent with a loan request goes. */
    static final int LOAN_HISTORY_DAYS = 90;
    private static final int DAYS_PER_MONTH = 30;
    /** Most transaction lines sent in one prompt (the newest ones), to keep requests small. */
    static final int MAX_ROWS_SENT = 30;

    private final TransactionManager tx;
    private final AccountDAO accountDAO;
    private final TransactionDAO transactionDAO;
    private final LoanDAO loanDAO;
    private final ReportService reports;
    private final AiClient aiOrNull;

    /** @param aiOrNull the AI service, or null when AI is switched off in app.properties */
    public InsightService(TransactionManager tx, AccountDAO accountDAO, TransactionDAO transactionDAO, LoanDAO loanDAO,
                          ReportService reports, AiClient aiOrNull) {
        this.tx = tx;
        this.accountDAO = accountDAO;
        this.transactionDAO = transactionDAO;
        this.loanDAO = loanDAO;
        this.reports = reports;
        this.aiOrNull = aiOrNull;
    }

    /** Screens hide the AI buttons when this is false. */
    public boolean isEnabled() {
        return aiOrNull != null;
    }

    /** A few sentences on this month's money in and out of one of the user's accounts, compared to last month. */
    public String explainMonth(User user, String accountNumber) throws BankException {
        YearMonth thisMonth = YearMonth.now();
        Account account = ownAccount(user, accountNumber);
        MonthlySummary current = reports.monthlySummary(user, accountNumber, thisMonth);
        MonthlySummary previous = reports.monthlySummary(user, accountNumber, thisMonth.minusMonths(1));
        String prompt = "Account type: " + account.getType().name() + "\n"
                + "Current balance: " + account.getBalance().toPlainString() + "\n\n"
                + "This month (" + thisMonth + ", so far):\n" + describe(current) + "\n"
                + "Last month (" + thisMonth.minusMonths(1) + "):\n" + describe(previous);
        return ask(BASE_INSTRUCTIONS + "Explain the customer's month in 2 to 4 short sentences, under 80 words: "
                + "where most money came from and went, the biggest change from last month, and one practical tip.",
                prompt);
    }

    /** Admin only: whether a fraud flag looks risky or harmless, based on the account's recent activity. */
    public String explainFlag(User admin, FraudFlag flag) throws BankException {
        AccessGuard.requireAdmin(admin);
        LocalDateTime until = flag.createdAt().plusMinutes(1);
        AccountHistory data = history(flag.accountNumber(), until.minusDays(FLAG_HISTORY_DAYS), until);
        String prompt = "Flag reason: " + flag.reason() + "\n"
                + "Flagged at: " + TimeUtil.formatLocal(flag.createdAt()) + "\n"
                + "Account type: " + data.account().getType().name() + "\n"
                + "Balance now: " + data.account().getBalance().toPlainString() + "\n"
                + "Transactions in the " + FLAG_HISTORY_DAYS + " days up to the flag (time | type | in/out | amount):\n"
                + listRows(data.rows());
        return ask(BASE_INSTRUCTIONS + "You help a bank admin review a fraud flag. In under 90 words, say whether "
                + "the pattern looks risky or likely harmless and why, then suggest one next step for the admin, "
                + "such as contacting the customer, watching the account or freezing it. You only advise.", prompt);
    }

    /** Admin only: a suggestion to approve or reject a loan request, with short reasons. */
    public String reviewLoan(User admin, Loan loan) throws BankException {
        AccessGuard.requireAdmin(admin);
        LocalDateTime now = TimeUtil.nowUtc();
        AccountHistory data = history(loan.accountNumber(), now.minusDays(LOAN_HISTORY_DAYS), now);
        List<Loan> otherLoans = tx.inTransaction(conn -> loanDAO.findByCustomer(conn, loan.customerId())).stream()
                .filter(other -> other.id() != loan.id())
                .toList();
        BigDecimal moneyIn = BigDecimal.ZERO;
        BigDecimal moneyOut = BigDecimal.ZERO;
        for (Transaction row : data.rows()) {
            if (row.isDebit()) {
                moneyOut = moneyOut.add(row.amount());
            } else {
                moneyIn = moneyIn.add(row.amount());
            }
        }
        StringBuilder prompt = new StringBuilder()
                .append("Requested amount: ").append(loan.amount().toPlainString()).append('\n')
                .append("Months: ").append(loan.months()).append('\n')
                .append("Yearly interest rate: ").append(loan.interestRate().toPlainString()).append('\n')
                .append("Monthly installment (EMI): ").append(loan.emi().toPlainString()).append('\n')
                .append("Account type: ").append(data.account().getType().name()).append('\n')
                .append("Balance now: ").append(data.account().getBalance().toPlainString()).append('\n')
                .append("Last ").append(LOAN_HISTORY_DAYS).append(" days: money in ").append(moneyIn.toPlainString())
                .append(", money out ").append(moneyOut.toPlainString())
                .append(", ").append(data.rows().size()).append(" transactions\n")
                .append("Average money in per month: ").append(averagePerMonth(moneyIn).toPlainString()).append('\n')
                .append(installmentShare(loan.emi(), averagePerMonth(moneyIn)))
                .append("Other loans of this customer:\n");
        if (otherLoans.isEmpty()) {
            prompt.append("  (none)\n");
        }
        for (Loan other : otherLoans) {
            prompt.append("  amount ").append(other.amount().toPlainString())
                    .append(", status ").append(other.status().name())
                    .append(", installments paid ").append(other.paidInstallments()).append(" of ").append(other.months())
                    .append('\n');
        }
        return ask(BASE_INSTRUCTIONS + "You help a bank admin review a loan request. Start with exactly one of "
                + "'Suggestion: approve', 'Suggestion: reject' or 'Suggestion: needs more information', then give at "
                + "most three short reasons in sentences, under 100 words in total. You only advise; the admin decides. "
                + "Do not do your own arithmetic: quote the averages and shares exactly as given.",
                prompt.toString());
    }

    /** Money in over LOAN_HISTORY_DAYS, as an amount per 30-day month. */
    private static BigDecimal averagePerMonth(BigDecimal moneyIn) {
        return moneyIn.divide(BigDecimal.valueOf(LOAN_HISTORY_DAYS / DAYS_PER_MONTH), 2, RoundingMode.HALF_UP);
    }

    /** Worked out here, because small AI models slip on arithmetic (a 90-day total was once read as monthly). */
    static String installmentShare(BigDecimal emi, BigDecimal averageMonthlyIn) {
        String share = averageMonthlyIn.signum() == 0 ? "no money came in"
                : emi.multiply(BigDecimal.valueOf(100)).divide(averageMonthlyIn, 0, RoundingMode.HALF_UP) + "%";
        return "Installment as a share of average monthly money in: " + share + "\n";
    }

    /**
     * A short summary for the top of a PDF statement. Empty when AI is off or fails, so the statement is still
     * exported without it; permission problems are still thrown.
     */
    public Optional<String> statementSummary(User user, String accountNumber, LocalDate from, LocalDate to)
            throws BankException {
        if (!isEnabled()) {
            return Optional.empty();
        }
        List<Transaction> rows = reports.history(user, accountNumber, from, to, null);
        String prompt = "Statement period: " + from + " to " + to + "\n"
                + "Number of transactions: " + rows.size() + "\n"
                + "Totals:\n" + describe(MonthlySummary.of(rows));
        try {
            return Optional.of(ask(BASE_INSTRUCTIONS + "Write a neutral summary of this bank statement for its "
                    + "owner in 2 or 3 sentences, under 60 words.", prompt));
        } catch (AiUnavailableException e) {
            LOG.warning("Statement exported without an AI summary: " + e.getMessage());
            return Optional.empty();
        }
    }

    /** One account and its history between two UTC times, oldest first. */
    private record AccountHistory(Account account, List<Transaction> rows) {
    }

    private AccountHistory history(String accountNumber, LocalDateTime fromUtc, LocalDateTime toUtc)
            throws BankException {
        return tx.inTransaction(conn -> new AccountHistory(
                accountDAO.findByNumber(conn, accountNumber)
                        .orElseThrow(() -> new AccountNotFoundException(accountNumber)),
                transactionDAO.search(conn, accountNumber, fromUtc, toUtc, null)));
    }

    /** The newest MAX_ROWS_SENT rows as "time | type | in/out | amount" lines, without account numbers. */
    static String listRows(List<Transaction> rows) {
        if (rows.isEmpty()) {
            return "  (none)\n";
        }
        StringBuilder lines = new StringBuilder();
        for (Transaction row : rows.subList(Math.max(0, rows.size() - MAX_ROWS_SENT), rows.size())) {
            lines.append("  ").append(TimeUtil.formatLocal(row.createdAt()))
                    .append(" | ").append(row.type().name())
                    .append(" | ").append(row.isDebit() ? "out" : "in")
                    .append(" | ").append(row.amount().toPlainString()).append('\n');
        }
        return lines.toString();
    }

    static String describe(MonthlySummary summary) {
        return "  deposited " + summary.deposited().toPlainString()
                + ", withdrawn " + summary.withdrawn().toPlainString()
                + ", transfers in " + summary.transferredIn().toPlainString()
                + ", transfers out " + summary.transferredOut().toPlainString()
                + ", interest " + summary.interest().toPlainString()
                + ", fees " + summary.fees().toPlainString()
                + ", reversals in " + summary.reversedIn().toPlainString()
                + ", reversals out " + summary.reversedOut().toPlainString() + "\n";
    }

    private Account ownAccount(User user, String accountNumber) throws BankException {
        return tx.inTransaction(conn -> {
            Account account = accountDAO.findByNumber(conn, accountNumber)
                    .orElseThrow(() -> new AccountNotFoundException(accountNumber));
            AccessGuard.requireOwner(user, account);
            return account;
        });
    }

    private String ask(String instructions, String prompt) throws AiUnavailableException {
        if (aiOrNull == null) {
            throw new AiUnavailableException("AI features are off. Add ai.api.key to app.properties to use them.");
        }
        LOG.info("Asking the AI service (" + prompt.length() + " characters of data)");
        return aiOrNull.generate(instructions, prompt);
    }
}
