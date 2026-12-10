package com.bank.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Label;

import com.bank.exception.AccountLockedException;
import com.bank.model.User;
import com.bank.service.Services;
import com.bank.util.Session;

public class DashboardController {

    @FXML
    private Label welcomeLabel;

    private final Services services;
    private final User user = Session.currentUser();

    public DashboardController(Services services) {
        this.services = services;
    }

    @FXML
    private void initialize() {
        welcomeLabel.setText("Hello, " + user.getName());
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
        Session.end();
        Navigator.goTo(Navigator.LOGIN);
    }
}
