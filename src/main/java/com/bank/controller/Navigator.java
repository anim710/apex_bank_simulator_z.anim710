package com.bank.controller;

import java.io.IOException;
import java.io.UncheckedIOException;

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

    private static Stage stage;
    private static Services services;
    private static Runnable onLeave = () -> { };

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
        FXMLLoader loader = new FXMLLoader(Navigator.class.getResource(FXML_FOLDER + screen));
        loader.setControllerFactory(Navigator::createController);
        try {
            Parent root = loader.load();
            Scene scene = new Scene(root);
            scene.getStylesheets().add(Navigator.class.getResource(STYLESHEET).toExternalForm());
            stage.setScene(scene);
            stage.centerOnScreen();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not load screen " + screen, e);
        }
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
