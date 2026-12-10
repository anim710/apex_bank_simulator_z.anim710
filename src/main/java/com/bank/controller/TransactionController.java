package com.bank.controller;

import java.math.BigDecimal;
import java.util.List;

import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.util.StringConverter;

import com.bank.exception.BankException;
import com.bank.exception.ValidationException;
import com.bank.model.Account;
import com.bank.model.AccountStatus;
import com.bank.model.User;
import com.bank.service.Services;
import com.bank.util.MoneyUtil;
import com.bank.util.Session;

/** One screen for the three ways to move money: deposit, withdraw and transfer. */
public class TransactionController {

    private enum Operation {
        DEPOSIT("Deposit"),
        WITHDRAW("Withdraw"),
        TRANSFER("Transfer to another account");

        private final String label;

        Operation(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    @FXML
    private ChoiceBox<Operation> operationChoice;
    @FXML
    private ComboBox<Account> accountChoice;
    @FXML
    private Label toAccountLabel;
    @FXML
    private TextField toAccountField;
    @FXML
    private TextField amountField;
    @FXML
    private Label summaryFromLabel;
    @FXML
    private HBox summaryToBox;
    @FXML
    private Label summaryToLabel;
    @FXML
    private Label summaryAmountLabel;
    @FXML
    private Label summaryAfterLabel;

    private final Services services;
    private final User user = Session.currentUser();

    public TransactionController(Services services) {
        this.services = services;
    }

    @FXML
    private void initialize() {
        operationChoice.getItems().setAll(Operation.values());
        operationChoice.setValue(Operation.DEPOSIT);
        operationChoice.valueProperty().addListener(
                (observable, previous, chosen) -> showTargetAccount(chosen == Operation.TRANSFER));
        showTargetAccount(false);
        operationChoice.valueProperty().addListener((observable, previous, now) -> updateSummary());
        accountChoice.valueProperty().addListener((observable, previous, now) -> updateSummary());
        toAccountField.textProperty().addListener((observable, previous, now) -> updateSummary());
        amountField.textProperty().addListener((observable, previous, now) -> updateSummary());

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
        UiTask.run(() -> services.accounts().myAccounts(user), accounts -> accountChoice.getItems().setAll(
                accounts.stream().filter(account -> account.getStatus() != AccountStatus.CLOSED).toList()));
    }

    @FXML
    private void onSubmit() {
        Account account = accountChoice.getValue();
        if (account == null) {
            Dialogs.error("Choose one of your accounts.");
            return;
        }
        BigDecimal amount;
        try {
            amount = MoneyUtil.parseAmount(amountField.getText());
        } catch (ValidationException e) {
            Dialogs.error(e);
            return;
        }
        Operation operation = operationChoice.getValue();
        String accountNumber = account.getAccountNumber();
        String targetNumber = toAccountField.getText();

        UiTask.run(() -> perform(operation, accountNumber, targetNumber, amount), message -> {
            Dialogs.info(message);
            Navigator.goTo(Navigator.DASHBOARD);
        });
    }

    /** Runs on a background thread (see UiTask), so it only talks to services, never to the screen. */
    private String perform(Operation operation, String accountNumber, String targetNumber, BigDecimal amount)
            throws BankException {
        return switch (operation) {
            case DEPOSIT -> "Deposited " + Formats.money(amount) + ". New balance: "
                    + Formats.money(services.transactions().deposit(user, accountNumber, amount).getBalance());
            case WITHDRAW -> "Withdrew " + Formats.money(amount) + ". New balance: "
                    + Formats.money(services.transactions().withdraw(user, accountNumber, amount).getBalance());
            case TRANSFER -> {
                services.transactions().transfer(user, accountNumber, targetNumber, amount);
                yield "Sent " + Formats.money(amount) + " to account " + targetNumber.trim() + ".";
            }
        };
    }

    private void showTargetAccount(boolean visible) {
        for (Node node : List.of(toAccountLabel, toAccountField, summaryToBox)) {
            node.setVisible(visible);
            node.setManaged(visible);
        }
    }

    /** Live preview on the right; the real numbers come from the service when the user confirms. */
    private void updateSummary() {
        Account account = accountChoice.getValue();
        summaryFromLabel.setText(account == null ? "-" : Formats.accountLabel(account));
        String target = toAccountField.getText().trim();
        summaryToLabel.setText(target.isEmpty() ? "-" : target);
        BigDecimal amount;
        try {
            amount = MoneyUtil.parseAmount(amountField.getText());
        } catch (ValidationException e) {
            summaryAmountLabel.setText("0.00");
            summaryAfterLabel.setText("-");
            return;
        }
        summaryAmountLabel.setText(Formats.money(amount));
        if (account != null) {
            BigDecimal after = operationChoice.getValue() == Operation.DEPOSIT
                    ? account.getBalance().add(amount)
                    : account.getBalance().subtract(amount);
            summaryAfterLabel.setText(Formats.money(after));
        }
    }
}
