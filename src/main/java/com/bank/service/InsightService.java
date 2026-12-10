package com.bank.service;

import java.time.YearMonth;
import java.util.logging.Logger;

import com.bank.ai.AiClient;
import com.bank.dao.AccountDAO;
import com.bank.exception.AccountNotFoundException;
import com.bank.exception.AiUnavailableException;
import com.bank.exception.BankException;
import com.bank.model.Account;
import com.bank.model.User;
import com.bank.service.ReportService.MonthlySummary;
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

    private final TransactionManager tx;
    private final AccountDAO accountDAO;
    private final ReportService reports;
    private final AiClient aiOrNull;

    /** @param aiOrNull the AI service, or null when AI is switched off in app.properties */
    public InsightService(TransactionManager tx, AccountDAO accountDAO, ReportService reports, AiClient aiOrNull) {
        this.tx = tx;
        this.accountDAO = accountDAO;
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
