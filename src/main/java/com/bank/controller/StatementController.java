package com.bank.controller;

import java.io.File;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.Locale;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.FileChooser;
import javafx.util.StringConverter;

import com.bank.exception.BankException;
import com.bank.model.Account;
import com.bank.model.Transaction;
import com.bank.model.TransactionType;
import com.bank.model.User;
import com.bank.service.ReportService;
import com.bank.service.Services;
import com.bank.util.Session;

/** Transaction history with filters, a monthly summary and CSV export. */
public class StatementController {

    private static final String ALL_TYPES = "All types";

    @FXML
    private ComboBox<Account> accountChoice;
    @FXML
    private DatePicker fromPicker;
    @FXML
    private DatePicker toPicker;
    @FXML
    private ChoiceBox<String> typeChoice;
    @FXML
    private TableView<Transaction> historyTable;
    @FXML
    private TableColumn<Transaction, String> dateColumn;
    @FXML
    private TableColumn<Transaction, String> typeColumn;
    @FXML
    private TableColumn<Transaction, String> amountColumn;
    @FXML
    private TableColumn<Transaction, String> fromColumn;
    @FXML
    private TableColumn<Transaction, String> toColumn;
    @FXML
    private TableColumn<Transaction, String> balanceColumn;
    @FXML
    private Label summaryLabel;

    private final Services services;
    private final User user = Session.currentUser();

    public StatementController(Services services) {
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
        fromPicker.setValue(LocalDate.now().withDayOfMonth(1));
        toPicker.setValue(LocalDate.now());
        typeChoice.getItems().add(ALL_TYPES);
        for (TransactionType type : TransactionType.values()) {
            typeChoice.getItems().add(type.name());
        }
        typeChoice.setValue(ALL_TYPES);

        dateColumn.setCellValueFactory(row -> text(Formats.time(row.getValue().createdAt())));
        typeColumn.setCellValueFactory(row -> text(row.getValue().type().name()));
        typeColumn.setCellFactory(Cells::transactionType);
        amountColumn.setCellValueFactory(row -> text(Formats.signedAmount(row.getValue())));
        amountColumn.setCellFactory(Cells::signedAmount);
        fromColumn.setCellValueFactory(row -> text(orDash(row.getValue().fromAccount())));
        toColumn.setCellValueFactory(row -> text(orDash(row.getValue().toAccount())));
        balanceColumn.setCellValueFactory(row -> text(Formats.money(row.getValue().balanceAfter())));

        UiTask.run(() -> services.accounts().myAccounts(user), accounts -> {
            accountChoice.getItems().setAll(accounts);
            if (!accounts.isEmpty()) {
                accountChoice.setValue(accounts.get(0));
                onShow();
            }
        });
    }

    @FXML
    private void onShow() {
        Account account = requireAccount();
        if (account == null) {
            return;
        }
        LocalDate from = fromPicker.getValue();
        LocalDate to = toPicker.getValue();
        TransactionType type = ALL_TYPES.equals(typeChoice.getValue()) ? null : TransactionType.valueOf(typeChoice.getValue());
        UiTask.run(() -> services.reports().history(user, account.getAccountNumber(), from, to, type),
                rows -> historyTable.getItems().setAll(rows));
    }

    @FXML
    private void onMonthlySummary() {
        Account account = requireAccount();
        if (account == null || fromPicker.getValue() == null) {
            return;
        }
        YearMonth month = YearMonth.from(fromPicker.getValue());
        UiTask.run(() -> services.reports().monthlySummary(user, account.getAccountNumber(), month),
                summary -> summaryLabel.setText(describe(month, summary)));
    }

    @FXML
    private void onExport() {
        export("csv", "CSV file", services.reports()::exportCsv);
    }

    @FXML
    private void onExportPdf() {
        export("pdf", "PDF file", (user, accountNumber, from, to, file) -> services.reports().exportPdf(
                user, accountNumber, from, to,
                services.insights().statementSummary(user, accountNumber, from, to).orElse(null), file));
    }

    /** The shape of ReportService.exportCsv and exportPdf. */
    private interface Exporter {
        void export(User user, String accountNumber, LocalDate from, LocalDate to, Path file) throws BankException;
    }

    private void export(String extension, String description, Exporter exporter) {
        Account account = requireAccount();
        if (account == null) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save statement");
        chooser.setInitialFileName("statement-" + account.getAccountNumber() + "." + extension);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(description, "*." + extension));
        File file = chooser.showSaveDialog(historyTable.getScene().getWindow());
        if (file == null) {
            return;
        }
        LocalDate from = fromPicker.getValue();
        LocalDate to = toPicker.getValue();
        UiTask.run(() -> {
            exporter.export(user, account.getAccountNumber(), from, to, file.toPath());
            return null;
        }, done -> Dialogs.info("Statement saved to " + file.getAbsolutePath()));
    }

    private Account requireAccount() {
        Account account = accountChoice.getValue();
        if (account == null) {
            Dialogs.error("Choose an account first.");
        }
        return account;
    }

    private static String describe(YearMonth month, ReportService.MonthlySummary summary) {
        String monthName = month.getMonth().getDisplayName(TextStyle.FULL, Locale.getDefault()) + " " + month.getYear();
        return monthName + ":  deposited " + Formats.money(summary.deposited())
                + "  |  withdrawn " + Formats.money(summary.withdrawn())
                + "  |  transfers in " + Formats.money(summary.transferredIn())
                + "  |  transfers out " + Formats.money(summary.transferredOut())
                + "  |  interest " + Formats.money(summary.interest())
                + "  |  fees " + Formats.money(summary.fees())
                + "  |  reversed in " + Formats.money(summary.reversedIn())
                + "  |  reversed out " + Formats.money(summary.reversedOut());
    }

    private static String orDash(String value) {
        return value == null ? "-" : value;
    }

    private static ReadOnlyStringWrapper text(String value) {
        return new ReadOnlyStringWrapper(value);
    }
}
