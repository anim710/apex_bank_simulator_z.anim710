package com.bank.controller;

import java.util.Map;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;

import com.bank.exception.AccountLockedException;
import com.bank.model.User;
import com.bank.service.Services;
import com.bank.util.Session;

/** The customer menu shown on the left of every customer screen. */
public class SidebarController {

    @FXML
    private Button dashboardNav;
    @FXML
    private Button transferNav;
    @FXML
    private Button statementNav;
    @FXML
    private Button loanNav;
    @FXML
    private Button themeNav;
    @FXML
    private Label avatarLabel;
    @FXML
    private Label userNameLabel;

    private final Services services;
    private final User user = Session.currentUser();

    public SidebarController(Services services) {
        this.services = services;
    }

    @FXML
    private void initialize() {
        Map<String, Button> items = Map.of(
                Navigator.DASHBOARD, dashboardNav,
                Navigator.TRANSACTION, transferNav,
                Navigator.STATEMENT, statementNav,
                Navigator.LOANS, loanNav);
        Button active = items.get(Navigator.currentScreen());
        if (active != null) {
            active.getStyleClass().add("active");
        }
        avatarLabel.setText(initials(user.getName()));
        userNameLabel.setText(user.getName());
        themeNav.setText(Navigator.isDarkMode() ? "Light mode" : "Dark mode");
    }

    @FXML
    private void onDashboard() {
        Navigator.goTo(Navigator.DASHBOARD);
    }

    @FXML
    private void onMoveMoney() {
        Navigator.goTo(Navigator.TRANSACTION);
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
    private void onToggleTheme() {
        Navigator.toggleDarkMode();
        themeNav.setText(Navigator.isDarkMode() ? "Light mode" : "Dark mode");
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
        services.notifications().clearAlerts(user.getId());
        Session.end();
        Navigator.goTo(Navigator.LOGIN);
    }

    /** "Rahim Uddin" -> "RU". */
    static String initials(String name) {
        StringBuilder initials = new StringBuilder();
        for (String part : name.trim().split("\\s+")) {
            if (!part.isEmpty() && initials.length() < 2) {
                initials.append(Character.toUpperCase(part.charAt(0)));
            }
        }
        return initials.toString();
    }
}
