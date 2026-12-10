package com.bank.controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.util.StringConverter;

import com.bank.exception.ValidationException;
import com.bank.model.Account;
import com.bank.model.AccountStatus;
import com.bank.model.AccountType;
import com.bank.model.Loan;
import com.bank.model.LoanStatus;
import com.bank.model.User;
import com.bank.service.LoanService;
import com.bank.service.Services;
import com.bank.util.MoneyUtil;
import com.bank.util.Session;

/** Apply for a loan, see your loans, and pay installments. */
public class LoanController {

    @FXML
    private ComboBox<Account> accountChoice;
    @FXML
    private TextField amountField;
    @FXML
    private TextField monthsField;
    @FXML
    private Label emiLabel;
    @FXML
    private Label activeLoansLabel;
    @FXML
    private Label remainingLabel;
    @FXML
    private Label nextDueLabel;
    @FXML
    private TableView<Loan> loanTable;
    @FXML
    private TableColumn<Loan, String> idColumn;
    @FXML
    private TableColumn<Loan, String> amountColumn;
    @FXML
    private TableColumn<Loan, String> emiColumn;
    @FXML
    private TableColumn<Loan, String> progressColumn;
    @FXML
    private TableColumn<Loan, String> statusColumn;
    @FXML
    private TableColumn<Loan, String> accountColumn;

    private final Services services;
    private final User user = Session.currentUser();

    public LoanController(Services services) {
        this.services = services;
    }

    @FXML
    private void initialize() {
        accountChoice.setConverter(new StringConverter<>() {
            @Override
            public String toString(Account account) {
                return account == null ? "" : Formats.accountLabel(account);
            }

            @Override
            public Account fromString(String text) {
                return null;
            }
        });
        amountField.textProperty().addListener((observable, previous, now) -> updateEmiPreview());
        monthsField.textProperty().addListener((observable, previous, now) -> updateEmiPreview());
        updateEmiPreview();

        idColumn.setCellValueFactory(row -> text("#" + row.getValue().id()));
        amountColumn.setCellValueFactory(row -> text(Formats.money(row.getValue().amount())));
        emiColumn.setCellValueFactory(row -> text(Formats.money(row.getValue().emi())));
        progressColumn.setCellValueFactory(row -> text(row.getValue().paidInstallments() + " / " + row.getValue().months()));
        statusColumn.setCellValueFactory(row -> text(row.getValue().status().name()));
        statusColumn.setCellFactory(Cells::statusPill);
        accountColumn.setCellValueFactory(row -> text(row.getValue().accountNumber()));

        UiTask.run(() -> services.accounts().myAccounts(user), accounts -> accountChoice.getItems().setAll(
                accounts.stream()
                        .filter(account -> account.getStatus() == AccountStatus.ACTIVE)
                        .filter(account -> account.getType() != AccountType.FIXED_DEPOSIT)
                        .toList()));
        loadLoans();
    }

    @FXML
    private void onApply() {
        Account account = accountChoice.getValue();
        if (account == null) {
            Dialogs.error("Choose the account the loan should be paid into.");
            return;
        }
        BigDecimal amount;
        int months;
        try {
            amount = MoneyUtil.parseAmount(amountField.getText());
            months = parseMonths(monthsField.getText());
        } catch (ValidationException e) {
            Dialogs.error(e);
            return;
        }
        UiTask.run(() -> services.loans().apply(user, account.getAccountNumber(), amount, months), loan -> {
            Dialogs.info("Loan request #" + loan.id() + " was sent. An admin will review it.");
            amountField.clear();
            monthsField.clear();
            loadLoans();
        });
    }

    @FXML
    private void onPayInstallment() {
        Loan loan = loanTable.getSelectionModel().getSelectedItem();
        if (loan == null) {
            Dialogs.error("Select a loan first.");
            return;
        }
        if (!Dialogs.confirm("Pay " + Formats.money(loan.emi()) + " from account " + loan.accountNumber() + "?")) {
            return;
        }
        UiTask.run(() -> services.loans().payInstallment(user, loan.id()), updated -> {
            Dialogs.info(updated.remainingInstallments() == 0
                    ? "That was the last installment. Loan #" + updated.id() + " is fully paid!"
                    : "Paid. " + updated.remainingInstallments() + " installments left.");
            loadLoans();
        });
    }

    private void loadLoans() {
        UiTask.run(() -> services.loans().myLoans(user), loans -> {
            loanTable.getItems().setAll(loans);
            List<Loan> active = loans.stream().filter(loan -> loan.status() == LoanStatus.APPROVED).toList();
            activeLoansLabel.setText(String.valueOf(active.size()));
            remainingLabel.setText(Formats.money(active.stream()
                    .map(loan -> loan.emi().multiply(BigDecimal.valueOf(loan.remainingInstallments())))
                    .reduce(BigDecimal.ZERO, BigDecimal::add)));
            nextDueLabel.setText(active.stream().map(Loan::nextDueDate).min(Comparator.naturalOrder())
                    .map(LocalDate::toString).orElse("-"));
        });
    }

    /** Shows the monthly installment while the user types. */
    private void updateEmiPreview() {
        try {
            BigDecimal amount = MoneyUtil.parseAmount(amountField.getText());
            int months = parseMonths(monthsField.getText());
            BigDecimal emi = LoanService.calculateEmi(amount, LoanService.YEARLY_RATE, months);
            emiLabel.setText("Monthly installment: " + Formats.money(emi) + " for " + months + " months");
        } catch (ValidationException e) {
            emiLabel.setText("Interest: 12% a year. Enter an amount and " + LoanService.MIN_MONTHS + " to "
                    + LoanService.MAX_MONTHS + " months to see the monthly installment.");
        }
    }

    private static int parseMonths(String text) throws ValidationException {
        try {
            int months = Integer.parseInt(text.trim());
            if (months < LoanService.MIN_MONTHS || months > LoanService.MAX_MONTHS) {
                throw new ValidationException("Months must be " + LoanService.MIN_MONTHS + " to " + LoanService.MAX_MONTHS + ".");
            }
            return months;
        } catch (NumberFormatException e) {
            throw new ValidationException("Months must be a whole number.");
        }
    }

    private static ReadOnlyStringWrapper text(String value) {
        return new ReadOnlyStringWrapper(value);
    }
}
