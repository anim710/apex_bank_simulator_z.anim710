package com.bank.controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.util.Duration;

import com.bank.exception.ValidationException;
import com.bank.model.Account;
import com.bank.model.AccountStatus;
import com.bank.model.AccountType;
import com.bank.model.Transaction;
import com.bank.model.User;
import com.bank.service.LoanService;
import com.bank.service.ReportService;
import com.bank.service.Services;
import com.bank.util.MoneyUtil;
import com.bank.util.Session;

/** The customer's home screen: totals, a monthly chart, alerts, accounts and recent transactions. */
public class DashboardController {

    private static final int MINI_STATEMENT_SIZE = 6;
    private static final int CHART_MONTHS = 6;
    private static final Duration ALERT_CHECK_INTERVAL = Duration.minutes(1);

    @FXML
    private Label greetingLabel;
    @FXML
    private Label totalLabel;
    @FXML
    private Label savingsLabel;
    @FXML
    private Label currentLabel;
    @FXML
    private Label fixedLabel;
    @FXML
    private BarChart<String, Number> activityChart;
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
    private Button explainMonthButton;
    @FXML
    private Label recentTitle;
    @FXML
    private TableView<Transaction> recentTable;
    @FXML
    private TableColumn<Transaction, String> dateColumn;
    @FXML
    private TableColumn<Transaction, String> kindColumn;
    @FXML
    private TableColumn<Transaction, String> amountColumn;

    private final Services services;
    private final User user = Session.currentUser();

    public DashboardController(Services services) {
        this.services = services;
    }

    @FXML
    private void initialize() {
        greetingLabel.setText(greeting(LocalTime.now()) + ", " + user.getName().trim().split("\\s+")[0] + "!");

        numberColumn.setCellValueFactory(row -> text(row.getValue().getAccountNumber()));
        typeColumn.setCellValueFactory(row -> text(Formats.typeName(row.getValue().getType())));
        balanceColumn.setCellValueFactory(row -> text(Formats.money(row.getValue().getBalance())));
        statusColumn.setCellValueFactory(row -> text(row.getValue().getStatus().name()));
        statusColumn.setCellFactory(Cells::statusPill);

        kindColumn.setCellValueFactory(row -> text(row.getValue().type().name()));
        kindColumn.setCellFactory(Cells::transactionType);
        amountColumn.setCellValueFactory(row -> text(Formats.signedAmount(row.getValue())));
        amountColumn.setCellFactory(Cells::signedAmount);
        dateColumn.setCellValueFactory(row -> text(Formats.time(row.getValue().createdAt())));

        explainMonthButton.setVisible(services.insights().isEnabled());
        explainMonthButton.setManaged(services.insights().isEnabled());
        accountTable.getSelectionModel().selectedItemProperty()
                .addListener((observable, previous, selected) -> loadRecentTransactions(selected));
        loadAccounts();
        loadChart();
        refreshAlerts();
        startAlertTimer();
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
                loadChart();
            });
        });
    }

    @FXML
    private void onExplainMonth() {
        Account selected = accountTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            Dialogs.error("Select an account first.");
            return;
        }
        explainMonthButton.setDisable(true);
        UiTask.run(() -> services.insights().explainMonth(user, selected.getAccountNumber()), summary -> {
            explainMonthButton.setDisable(false);
            Dialogs.info("This month on account " + selected.getAccountNumber() + "\n\n" + summary
                    + "\n\n(Written by AI from your totals. Check the statement for exact figures.)");
        }, problem -> {
            explainMonthButton.setDisable(false);
            Dialogs.error(problem);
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

    /** Checks for new alerts and due loan installments every minute while the dashboard is open. */
    private void startAlertTimer() {
        Timeline timer = new Timeline(new KeyFrame(ALERT_CHECK_INTERVAL, event -> refreshAlerts()));
        timer.setCycleCount(Animation.INDEFINITE);
        timer.play();
        Navigator.onLeave(timer::stop);
    }

    private void refreshAlerts() {
        List<String> alerts = services.notifications().alertsFor(user.getId());
        UiTask.run(() -> services.loans().myLoans(user), loans -> {
            List<String> shown = new ArrayList<>(alerts);
            LocalDate today = LocalDate.now();
            loans.forEach(loan -> LoanService.reminderFor(loan, today).ifPresent(shown::add));
            alertList.getItems().setAll(shown);
        });
    }

    private void loadAccounts() {
        UiTask.run(() -> services.accounts().myAccounts(user), accounts -> {
            accountTable.getItems().setAll(accounts);
            showTotals(accounts);
            if (!accounts.isEmpty()) {
                accountTable.getSelectionModel().selectFirst();
            }
        });
    }

    private void showTotals(List<Account> accounts) {
        totalLabel.setText(Formats.money(sum(accounts, null)));
        savingsLabel.setText(Formats.money(sum(accounts, AccountType.SAVINGS)));
        currentLabel.setText(Formats.money(sum(accounts, AccountType.CURRENT)));
        fixedLabel.setText(Formats.money(sum(accounts, AccountType.FIXED_DEPOSIT)));
    }

    /** Balance of the open accounts of one type, or of all types when type is null. */
    private static BigDecimal sum(List<Account> accounts, AccountType type) {
        return accounts.stream()
                .filter(account -> account.getStatus() != AccountStatus.CLOSED)
                .filter(account -> type == null || account.getType() == type)
                .map(Account::getBalance)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private void loadChart() {
        UiTask.run(() -> services.reports().recentActivity(user, CHART_MONTHS), activity -> {
            XYChart.Series<String, Number> moneyIn = new XYChart.Series<>();
            moneyIn.setName("Money in");
            XYChart.Series<String, Number> moneyOut = new XYChart.Series<>();
            moneyOut.setName("Money out");
            for (ReportService.MonthActivity month : activity) {
                String name = month.month().getMonth().getDisplayName(TextStyle.SHORT, Locale.getDefault());
                moneyIn.getData().add(new XYChart.Data<>(name, month.moneyIn()));
                moneyOut.getData().add(new XYChart.Data<>(name, month.moneyOut()));
            }
            activityChart.getData().setAll(List.of(moneyIn, moneyOut));
        });
    }

    private void loadRecentTransactions(Account account) {
        if (account == null) {
            recentTable.getItems().clear();
            return;
        }
        recentTitle.setText("Recent transactions - " + account.getAccountNumber());
        UiTask.run(() -> services.transactions().recentTransactions(user, account.getAccountNumber(),
                MINI_STATEMENT_SIZE), rows -> recentTable.getItems().setAll(rows));
    }

    static String greeting(LocalTime now) {
        if (now.getHour() < 12) {
            return "Good morning";
        }
        return now.getHour() < 17 ? "Good afternoon" : "Good evening";
    }

    private static ReadOnlyStringWrapper text(String value) {
        return new ReadOnlyStringWrapper(value);
    }
}
