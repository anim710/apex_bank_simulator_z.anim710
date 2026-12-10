package com.bank.controller;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import com.bank.service.Services;

/**
 * Switches the window between screens. Each screen is an .fxml file plus its controller class.
 *
 * Every controller has a constructor that takes Services; the Navigator passes them in,
 * so controllers can call the business logic without creating it themselves.
 */
public final class Navigator {

    public static final String LOGIN = "login.fxml";
    public static final String REGISTER = "register.fxml";
    public static final String DASHBOARD = "dashboard.fxml";
    public static final String TRANSACTION = "transaction.fxml";
    public static final String STATEMENT = "statement.fxml";
    public static final String LOANS = "loan.fxml";
    public static final String ADMIN = "admin.fxml";

    private static final String FXML_FOLDER = "/fxml/";
    private static final String STYLESHEET = "/css/app.css";
    private static final String DARK_STYLESHEET = "/css/dark.css";

    private static Stage stage;
    private static Services services;
    private static Runnable onLeave = () -> { };
    private static String currentScreen;
    private static boolean darkMode;

    private Navigator() {
    }

    public static void init(Stage mainWindow, Services appServices) {
        stage = mainWindow;
        services = appServices;
    }

    /** Runs once when the current screen is replaced, e.g. to stop a timer the screen started. */
    public static void onLeave(Runnable cleanup) {
        onLeave = cleanup;
    }

    public static void goTo(String screen) {
        onLeave.run();
        onLeave = () -> { };
        currentScreen = screen;
        FXMLLoader loader = new FXMLLoader(Navigator.class.getResource(FXML_FOLDER + screen));
        loader.setControllerFactory(Navigator::createController);
        try {
            Parent root = loader.load();
            Scene scene = new Scene(root);
            scene.getStylesheets().setAll(stylesheets());
            stage.setScene(scene);
            stage.centerOnScreen();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not load screen " + screen, e);
        }
    }

    /** The screen being shown, so the sidebar can highlight it. */
    public static String currentScreen() {
        return currentScreen;
    }

    public static boolean isDarkMode() {
        return darkMode;
    }

    public static void toggleDarkMode() {
        darkMode = !darkMode;
        stage.getScene().getStylesheets().setAll(stylesheets());
    }

    /** The stylesheets for the current theme, also used to style pop-up dialogs. */
    static List<String> stylesheets() {
        List<String> sheets = new ArrayList<>();
        sheets.add(Navigator.class.getResource(STYLESHEET).toExternalForm());
        if (darkMode) {
            sheets.add(Navigator.class.getResource(DARK_STYLESHEET).toExternalForm());
        }
        return sheets;
    }

    private static Object createController(Class<?> controllerClass) {
        try {
            return controllerClass.getConstructor(Services.class).newInstance(services);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(controllerClass.getSimpleName()
                    + " needs a public constructor that takes Services", e);
        }
    }
}
