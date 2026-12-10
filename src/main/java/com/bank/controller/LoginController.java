package com.bank.controller;

import javafx.fxml.FXML;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;

import com.bank.model.Role;
import com.bank.service.Services;
import com.bank.util.Session;

public class LoginController {

    @FXML
    private TextField emailField;
    @FXML
    private PasswordField pinField;

    private final Services services;

    public LoginController(Services services) {
        this.services = services;
    }

    @FXML
    private void onLogin() {
        String email = emailField.getText();
        String pin = pinField.getText();
        pinField.clear();
        UiTask.run(() -> services.auth().login(email, pin), user -> {
            Session.start(user);
            Navigator.goTo(user.getRole() == Role.ADMIN ? Navigator.ADMIN : Navigator.DASHBOARD);
        });
    }

    @FXML
    private void onRegister() {
        Navigator.goTo(Navigator.REGISTER);
    }
}
