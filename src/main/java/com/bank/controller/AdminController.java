package com.bank.controller;

import java.time.YearMonth;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

import com.bank.model.Account;
import com.bank.model.Customer;
import com.bank.model.FraudFlag;
import com.bank.model.Loan;
import com.bank.model.Transaction;
import com.bank.model.TransactionType;
import com.bank.model.User;
import com.bank.service.InterestService;
import com.bank.service.Services;
import com.bank.util.Session;

/** The admin panel: overview, customers, accounts, loan requests and fraud flags. */
public class AdminController {

    private static final int FRAUD_FLAGS_SHOWN = 100;
    private static final int TRANSACTIONS_SHOWN = 50;

    @FXML
    private Label welcomeLabel;
    @FXML
    private Label totalDepositsLabel;
    @FXML
    private Label interestMonthLabel;

    @FXML
    private TableView<User> userTable;
    @FXML
    private TableColumn<User, String> userIdColumn;
    @FXML
    private TableColumn<User, String> userNameColumn;
    @FXML
    private TableColumn<User, String> userEmailColumn;
    @FXML
    private TableColumn<User, String> userPhoneColumn;
    @FXML
    private TableColumn<User, String> userNidColumn;
    @FXML
    private TableColumn<User, String> userRoleColumn;
    @FXML
    private TableColumn<User, String> userLockedColumn;

    @FXML
    private TableView<Account> accountTable;
    @FXML
    private TableColumn<Account, String> accountNumberColumn;
    @FXML
    private TableColumn<Account, String> accountOwnerColumn;
    @FXML
    private TableColumn<Account, String> accountTypeColumn;
    @FXML
    private TableColumn<Account, String> accountBalanceColumn;
    @FXML
    private TableColumn<Account, String> accountStatusColumn;

    @FXML
    private TableView<Loan> loanTable;
    @FXML
    private TableColumn<Loan, String> loanIdColumn;
    @FXML
    private TableColumn<Loan, String> loanCustomerColumn;
    @FXML
    private TableColumn<Loan, String> loanAccountColumn;
    @FXML
    private TableColumn<Loan, String> loanAmountColumn;
    @FXML
    private TableColumn<Loan, String> loanMonthsColumn;
    @FXML
    private TableColumn<Loan, String> loanEmiColumn;

    @FXML
    private TextField historyAccountField;
    @FXML
    private TableView<Transaction> historyTable;
    @FXML
    private TableColumn<Transaction, String> historyIdColumn;
    @FXML
    private TableColumn<Transaction, String> historyTimeColumn;
    @FXML
    private TableColumn<Transaction, String> historyTypeColumn;
    @FXML
    private TableColumn<Transaction, String> historyAmountColumn;
    @FXML
    private TableColumn<Transaction, String> historyFromColumn;
    @FXML
    private TableColumn<Transaction, String> historyToColumn;
    @FXML
    private TableColumn<Transaction, String> historyBalanceColumn;

    @FXML
    private TableView<FraudFlag> flagTable;
    @FXML
    private TableColumn<FraudFlag, String> flagTimeColumn;
    @FXML
    private TableColumn<FraudFlag, String> flagAccountColumn;
    @FXML
    private TableColumn<FraudFlag, String> flagReasonColumn;

    private final Services services;
    private final User admin = Session.currentUser();

    public AdminController(Services services) {
        this.services = services;
    }

    @FXML
    private void initialize() {
        welcomeLabel.setText("Admin panel - " + admin.getName());
        interestMonthLabel.setText("Pays interest and charges monthly fees on every active account for "
                + YearMonth.now() + ". It can only run once per month.");

        userIdColumn.setCellValueFactory(row -> text(String.valueOf(row.getValue().getId())));
        userNameColumn.setCellValueFactory(row -> text(row.getValue().getName()));
        userEmailColumn.setCellValueFactory(row -> text(row.getValue().getEmail()));
        userPhoneColumn.setCellValueFactory(row -> text(row.getValue().getPhone()));
        userNidColumn.setCellValueFactory(row -> text(row.getValue() instanceof Customer customer
                && customer.getNid() != null ? customer.getNid() : "-"));
        userRoleColumn.setCellValueFactory(row -> text(row.getValue().getRole().name()));
        userLockedColumn.setCellValueFactory(row -> text(row.getValue().isLocked() ? "LOCKED" : "ok"));

        accountNumberColumn.setCellValueFactory(row -> text(row.getValue().getAccountNumber()));
        accountOwnerColumn.setCellValueFactory(row -> text(String.valueOf(row.getValue().getCustomerId())));
        accountTypeColumn.setCellValueFactory(row -> text(Formats.typeName(row.getValue().getType())));
        accountBalanceColumn.setCellValueFactory(row -> text(Formats.money(row.getValue().getBalance())));
        accountStatusColumn.setCellValueFactory(row -> text(row.getValue().getStatus().name()));

        loanIdColumn.setCellValueFactory(row -> text("#" + row.getValue().id()));
        loanCustomerColumn.setCellValueFactory(row -> text(String.valueOf(row.getValue().customerId())));
        loanAccountColumn.setCellValueFactory(row -> text(row.getValue().accountNumber()));
        loanAmountColumn.setCellValueFactory(row -> text(Formats.money(row.getValue().amount())));
        loanMonthsColumn.setCellValueFactory(row -> text(String.valueOf(row.getValue().months())));
        loanEmiColumn.setCellValueFactory(row -> text(Formats.money(row.getValue().emi())));

        historyIdColumn.setCellValueFactory(row -> text("#" + row.getValue().id()));
        historyTimeColumn.setCellValueFactory(row -> text(Formats.time(row.getValue().createdAt())));
        historyTypeColumn.setCellValueFactory(row -> text(row.getValue().type().name()));
        historyAmountColumn.setCellValueFactory(row -> text(Formats.signedAmount(row.getValue())));
        historyFromColumn.setCellValueFactory(row -> text(orDash(row.getValue().fromAccount())));
        historyToColumn.setCellValueFactory(row -> text(orDash(row.getValue().toAccount())));
        historyBalanceColumn.setCellValueFactory(row -> text(Formats.money(row.getValue().balanceAfter())));

        flagTimeColumn.setCellValueFactory(row -> text(Formats.time(row.getValue().createdAt())));
        flagAccountColumn.setCellValueFactory(row -> text(row.getValue().accountNumber()));
        flagReasonColumn.setCellValueFactory(row -> text(row.getValue().reason()));

        onRefresh();
    }

    @FXML
    private void onRefresh() {
        UiTask.run(() -> services.accounts().totalDeposits(admin),
                total -> totalDepositsLabel.setText("Total customer deposits: " + Formats.money(total)));
        UiTask.run(() -> services.auth().listUsers(admin), users -> userTable.getItems().setAll(users));
        UiTask.run(() -> services.accounts().allAccounts(admin), accounts -> accountTable.getItems().setAll(accounts));
        UiTask.run(() -> services.loans().pendingLoans(admin), loans -> loanTable.getItems().setAll(loans));
        UiTask.run(() -> services.fraud().recentFlags(admin, FRAUD_FLAGS_SHOWN),
                flags -> flagTable.getItems().setAll(flags));
    }

    @FXML
    private void onApplyInterest() {
        YearMonth month = YearMonth.now();
        if (!Dialogs.confirm("Apply monthly interest and fees for " + month + "?")) {
            return;
        }
        UiTask.run(() -> services.interest().applyMonthlyInterest(admin, month), summary -> {
            Dialogs.info(describe(month, summary));
            onRefresh();
        });
    }

    @FXML
    private void onUnlockUser() {
        User selected = userTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            Dialogs.error("Select a user first.");
            return;
        }
        UiTask.run(() -> {
            services.auth().unlockUser(admin, selected.getId());
            return null;
        }, done -> onRefresh());
    }

    @FXML
    private void onFreeze() {
        Account selected = selectedAccount();
        if (selected != null) {
            UiTask.run(() -> {
                services.accounts().freeze(admin, selected.getAccountNumber());
                return null;
            }, done -> onRefresh());
        }
    }

    @FXML
    private void onUnfreeze() {
        Account selected = selectedAccount();
        if (selected != null) {
            UiTask.run(() -> {
                services.accounts().unfreeze(admin, selected.getAccountNumber());
                return null;
            }, done -> onRefresh());
        }
    }

    @FXML
    private void onApproveLoan() {
        Loan selected = selectedLoan();
        if (selected != null && Dialogs.confirm("Approve loan #" + selected.id() + " and pay "
                + Formats.money(selected.amount()) + " into account " + selected.accountNumber() + "?")) {
            UiTask.run(() -> {
                services.loans().approve(admin, selected.id());
                return null;
            }, done -> onRefresh());
        }
    }

    @FXML
    private void onRejectLoan() {
        Loan selected = selectedLoan();
        if (selected != null && Dialogs.confirm("Reject loan #" + selected.id() + "?")) {
            UiTask.run(() -> {
                services.loans().reject(admin, selected.id());
                return null;
            }, done -> onRefresh());
        }
    }

    @FXML
    private void onLoadHistory() {
        String accountNumber = historyAccountField.getText();
        UiTask.run(() -> services.transactions().recentTransactionsForAdmin(admin, accountNumber, TRANSACTIONS_SHOWN),
                rows -> historyTable.getItems().setAll(rows));
    }

    @FXML
    private void onReverse() {
        Transaction selected = historyTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            Dialogs.error("Select a transaction first.");
            return;
        }
        String what = selected.type() == TransactionType.TRANSFER ? "both sides of transfer" : "transaction";
        if (!Dialogs.confirm("Reverse " + what + " #" + selected.id() + " of " + Formats.money(selected.amount())
                + "? This writes a REVERSAL row that moves the money back.")) {
            return;
        }
        UiTask.run(() -> {
            services.transactions().reverse(admin, selected.id());
            return null;
        }, done -> {
            onLoadHistory();
            onRefresh();
        });
    }

    @FXML
    private void onLogout() {
        Session.end();
        Navigator.goTo(Navigator.LOGIN);
    }

    private Account selectedAccount() {
        Account selected = accountTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            Dialogs.error("Select an account first.");
        }
        return selected;
    }

    private Loan selectedLoan() {
        Loan selected = loanTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            Dialogs.error("Select a loan request first.");
        }
        return selected;
    }

    private static String describe(YearMonth month, InterestService.Summary summary) {
        return "Monthly run for " + month + " is done.\n"
                + "Interest paid to " + summary.interestPayments() + " accounts: " + Formats.money(summary.totalInterest())
                + "\nFees charged to " + summary.fees() + " accounts: " + Formats.money(summary.totalFees());
    }

    private static String orDash(String value) {
        return value == null ? "-" : value;
    }

    private static ReadOnlyStringWrapper text(String value) {
        return new ReadOnlyStringWrapper(value);
    }
}
