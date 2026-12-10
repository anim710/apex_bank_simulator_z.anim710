package com.bank.controller;

import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.GridPane;

import com.bank.exception.BankException;

/** Pop-up messages shared by all screens. */
public final class Dialogs {

    private static final Logger LOG = Logger.getLogger(Dialogs.class.getName());

    /** The three PIN boxes of the "Change PIN" dialog. */
    public record PinChange(String currentPin, String newPin, String confirmPin) {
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

        return dialog.showAndWait()
                .filter(ButtonType.OK::equals)
                .map(ok -> new PinChange(current.getText(), newPin.getText(), confirm.getText()));
    }

    private static void show(Alert.AlertType type, String message) {
        Alert alert = new Alert(type, message, ButtonType.OK);
        alert.setHeaderText(null);
        alert.showAndWait();
    }
}
