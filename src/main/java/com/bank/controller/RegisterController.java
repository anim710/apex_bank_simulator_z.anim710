package com.bank.controller;

import javafx.fxml.FXML;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;

import com.bank.service.Services;

public class RegisterController {

    @FXML
    private TextField nameField;
    @FXML
    private TextField emailField;
    @FXML
    private TextField phoneField;
    @FXML
    private TextField nidField;
    @FXML
    private PasswordField pinField;
    @FXML
    private PasswordField confirmPinField;

    private final Services services;

    public RegisterController(Services services) {
        this.services = services;
    }

    @FXML
    private void onRegister() {
        if (!pinField.getText().equals(confirmPinField.getText())) {
            Dialogs.error("The two PINs are not the same.");
            return;
        }
        String name = nameField.getText();
        String email = emailField.getText();
        String phone = phoneField.getText();
        String nid = nidField.getText();
        String pin = pinField.getText();
        UiTask.run(() -> services.auth().register(name, email, phone, nid, pin), user -> {
            Dialogs.info("Welcome, " + user.getName() + "! You can log in now.");
            Navigator.goTo(Navigator.LOGIN);
        });
    }

    @FXML
    private void onBack() {
        Navigator.goTo(Navigator.LOGIN);
    }
}
