package com.bank;

import java.io.IOException;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

/**
 * Starting point of the app. JavaFX calls start() and gives us the main window (the "stage").
 */
public class Main extends Application {

    private static final String APP_TITLE = "Apex Bank Simulator";
    private static final String FIRST_SCREEN = "/fxml/login.fxml";

    @Override
    public void start(Stage stage) throws IOException {
        Parent root = FXMLLoader.load(getClass().getResource(FIRST_SCREEN));
        stage.setTitle(APP_TITLE);
        stage.setScene(new Scene(root));
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
