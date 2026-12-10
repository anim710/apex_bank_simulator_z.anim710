package com.bank.controller;

import java.math.BigDecimal;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

import com.bank.exception.AccountLockedException;
import com.bank.exception.ValidationException;
import com.bank.model.Account;
import com.bank.model.LoanStatus;
import com.bank.model.Transaction;
import com.bank.model.User;
import com.bank.service.Services;
import com.bank.util.MoneyUtil;
import com.bank.util.Session;

public class DashboardController {

    private static final int MINI_STATEMENT_SIZE = 5;

    @FXML
    private Label welcomeLabel;
    @FXML
    private ListView<String> alertList;
    @FXML
    private TableView<Account> accountTable;
    @FXML
    private TableColumn<Account, String> numberColumn;
    @FXML
    private TableColumn<Account, String> typeColumn;
    @FXML
    private TableColumn<Account, String> balanceColumn;
    @FXML
    private TableColumn<Account, String> statusColumn;
    @FXML
    private TableView<Transaction> recentTable;
    @FXML
    private TableColumn<Transaction, String> dateColumn;
    @FXML
    private TableColumn<Transaction, String> kindColumn;
    @FXML
    private TableColumn<Transaction, String> amountColumn;
    @FXML
    private TableColumn<Transaction, String> balanceAfterColumn;

    private final Services services;
    private final User user = Session.currentUser();

    public DashboardController(Services services) {
        this.services = services;
    }

    @FXML
    private void initialize() {
        welcomeLabel.setText("Hello, " + user.getName());

        numberColumn.setCellValueFactory(row -> text(row.getValue().getAccountNumber()));
        typeColumn.setCellValueFactory(row -> text(Formats.typeName(row.getValue().getType())));
        balanceColumn.setCellValueFactory(row -> text(Formats.money(row.getValue().getBalance())));
        statusColumn.setCellValueFactory(row -> text(row.getValue().getStatus().name()));

        dateColumn.setCellValueFactory(row -> text(Formats.time(row.getValue().createdAt())));
        kindColumn.setCellValueFactory(row -> text(row.getValue().type().name()));
        amountColumn.setCellValueFactory(row -> text(Formats.signedAmount(row.getValue())));
        balanceAfterColumn.setCellValueFactory(row -> text(Formats.money(row.getValue().balanceAfter())));

        accountTable.getSelectionModel().selectedItemProperty()
                .addListener((observable, previous, selected) -> loadRecentTransactions(selected));
        loadAccounts();
        alertList.getItems().setAll(services.notifications().takeAlerts());
        loadLoanReminders();
    }

    @FXML
    private void onStatements() {
        Navigator.goTo(Navigator.STATEMENT);
    }

    @FXML
    private void onLoans() {
        Navigator.goTo(Navigator.LOANS);
    }

    @FXML
    private void onOpenAccount() {
        Dialogs.askOpenAccount().ifPresent(request -> {
            BigDecimal openingDeposit;
            try {
                openingDeposit = request.openingDepositText().isBlank()
                        ? BigDecimal.ZERO
                        : MoneyUtil.parseAmount(request.openingDepositText());
            } catch (ValidationException e) {
                Dialogs.error(e);
                return;
            }
            UiTask.run(() -> services.accounts().openAccount(user, request.type(), openingDeposit), account -> {
                Dialogs.info("Your new account number is " + account.getAccountNumber() + ".");
                loadAccounts();
            });
        });
    }

    @FXML
    private void onMoveMoney() {
        Navigator.goTo(Navigator.TRANSACTION);
    }

    @FXML
    private void onCloseAccount() {
        Account selected = accountTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            Dialogs.error("Select an account first.");
            return;
        }
        if (!Dialogs.confirm("Close account " + selected.getAccountNumber() + "? This can't be undone.")) {
            return;
        }
        UiTask.run(() -> {
            services.accounts().closeAccount(user, selected.getAccountNumber());
            return null;
        }, done -> loadAccounts());
    }

    @FXML
    private void onChangePin() {
        Dialogs.askPinChange().ifPresent(change -> {
            if (!change.newPin().equals(change.confirmPin())) {
                Dialogs.error("The two new PINs are not the same.");
                return;
            }
            UiTask.run(() -> {
                services.auth().changePin(user, change.currentPin(), change.newPin());
                return null;
            }, done -> Dialogs.info("Your PIN was changed."), problem -> {
                Dialogs.error(problem);
                if (problem instanceof AccountLockedException) {
                    onLogout();
                }
            });
        });
    }

    @FXML
    private void onLogout() {
        services.notifications().takeAlerts();  // the next user must not see this user's alerts
        Session.end();
        Navigator.goTo(Navigator.LOGIN);
    }

    private void loadLoanReminders() {
        UiTask.run(() -> services.loans().myLoans(user), loans -> loans.stream()
                .filter(loan -> loan.status() == LoanStatus.APPROVED)
                .forEach(loan -> alertList.getItems().add("Reminder: loan #" + loan.id() + " installment of "
                        + Formats.money(loan.emi()) + " is due (" + loan.remainingInstallments() + " left).")));
    }

    private void loadAccounts() {
        UiTask.run(() -> services.accounts().myAccounts(user), accounts -> accountTable.getItems().setAll(accounts));
    }

    private void loadRecentTransactions(Account account) {
        if (account == null) {
            recentTable.getItems().clear();
            return;
        }
        UiTask.run(() -> services.transactions().recentTransactions(user, account.getAccountNumber(),
                MINI_STATEMENT_SIZE), rows -> recentTable.getItems().setAll(rows));
    }

    private static ReadOnlyStringWrapper text(String value) {
        return new ReadOnlyStringWrapper(value);
    }
}
