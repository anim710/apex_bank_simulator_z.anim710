package com.bank.controller;

import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.util.StringConverter;

import com.bank.exception.BankException;
import com.bank.model.AccountType;

/** Pop-up messages shared by all screens. */
public final class Dialogs {

    private static final Logger LOG = Logger.getLogger(Dialogs.class.getName());

    /** The three PIN boxes of the "Change PIN" dialog. */
    public record PinChange(String currentPin, String newPin, String confirmPin) {
    }

    /** What was chosen in the "Open account" dialog. */
    public record OpenAccountRequest(AccountType type, String openingDepositText) {
    }

    private Dialogs() {
    }

    public static void info(String message) {
        show(Alert.AlertType.INFORMATION, message);
    }

    public static void error(String message) {
        show(Alert.AlertType.ERROR, message);
    }

    /**
     * Expected problems (BankException) show their own friendly message.
     * Anything else is a bug or a database outage: log the details, show a general message.
     */
    public static void error(Throwable problem) {
        if (problem instanceof BankException) {
            error(problem.getMessage());
            return;
        }
        LOG.log(Level.SEVERE, "Unexpected error", problem);
        error("Something went wrong. The details were written to logs/bank.log.");
    }

    public static boolean confirm(String question) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, question, ButtonType.YES, ButtonType.NO);
        alert.setHeaderText(null);
        themed(alert);
        return alert.showAndWait().filter(ButtonType.YES::equals).isPresent();
    }

    public static Optional<PinChange> askPinChange() {
        PasswordField current = new PasswordField();
        PasswordField newPin = new PasswordField();
        PasswordField confirm = new PasswordField();

        GridPane form = new GridPane();
        form.setHgap(10);
        form.setVgap(10);
        form.addRow(0, new Label("Current PIN"), current);
        form.addRow(1, new Label("New PIN"), newPin);
        form.addRow(2, new Label("Repeat new PIN"), confirm);

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Change PIN");
        dialog.getDialogPane().setContent(form);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        themed(dialog);

        return dialog.showAndWait()
                .filter(ButtonType.OK::equals)
                .map(ok -> new PinChange(current.getText(), newPin.getText(), confirm.getText()));
    }

    public static Optional<OpenAccountRequest> askOpenAccount() {
        ChoiceBox<AccountType> typeChoice = new ChoiceBox<>();
        typeChoice.getItems().setAll(AccountType.values());
        typeChoice.setValue(AccountType.SAVINGS);
        typeChoice.setConverter(new StringConverter<>() {
            @Override
            public String toString(AccountType type) {
                return type == null ? "" : Formats.typeName(type);
            }

            @Override
            public AccountType fromString(String text) {
                return null;
            }
        });
        TextField depositField = new TextField();
        depositField.setPromptText("0.00");

        GridPane form = new GridPane();
        form.setHgap(10);
        form.setVgap(10);
        form.addRow(0, new Label("Account type"), typeChoice);
        form.addRow(1, new Label("First deposit"), depositField);
        form.add(new Label("Savings: 4% a year, keep 500 or pay a 50 fee each month.\n"
                + "Current: no interest, overdraft up to 10,000.\n"
                + "Fixed deposit: 7% a year, locked for 1 year (2% fee to take money out early)."), 0, 2, 2, 1);

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Open a new account");
        dialog.getDialogPane().setContent(form);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        themed(dialog);

        return dialog.showAndWait()
                .filter(ButtonType.OK::equals)
                .map(ok -> new OpenAccountRequest(typeChoice.getValue(), depositField.getText()));
    }

    private static void show(Alert.AlertType type, String message) {
        Alert alert = new Alert(type, message, ButtonType.OK);
        alert.setHeaderText(null);
        themed(alert);
        alert.showAndWait();
    }

    /** Pop-ups are separate windows, so they need the app's stylesheets (and dark mode) added too. */
    private static void themed(Dialog<?> dialog) {
        dialog.getDialogPane().getStylesheets().setAll(Navigator.stylesheets());
    }
}
