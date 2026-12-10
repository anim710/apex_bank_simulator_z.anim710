package com.bank;

import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import com.bank.ai.AiClient;
import com.bank.ai.GeminiClient;
import com.bank.controller.Dialogs;
import com.bank.controller.Navigator;
import com.bank.service.Services;
import com.bank.util.AppConfig;
import com.bank.util.DatabaseConnection;
import com.bank.util.DatabaseMigrator;
import com.bank.util.LoggingSetup;

/**
 * Starting point of the app: read settings, prepare the database, build the services, show the login screen.
 */
public class Main extends Application {

    private static final Logger LOG = Logger.getLogger(Main.class.getName());
    private static final String APP_TITLE = "Apex Bank Simulator";
    private static final String APP_ICON = "/images/apex-bank-logo-white.jpeg";

    @Override
    public void start(Stage stage) {
        try {
            AppConfig config = AppConfig.load();
            DatabaseConnection.configure(config.dbUrl(), config.dbUser(), config.dbPassword());
            new DatabaseMigrator(DatabaseConnection.getInstance()).migrate();

            AiClient ai = config.aiEnabled() ? new GeminiClient(config.aiApiKey(), config.aiModel()) : null;
            LOG.info(ai == null ? "AI features are off (no ai.api.key)" : "AI features are on, model " + config.aiModel());
            Services services = Services.create(DatabaseConnection.getInstance(), ai);
            services.auth().ensureAdminExists(config.adminEmail(), config.adminPin());
            Navigator.init(stage, services);
        } catch (Exception e) {
            LOG.log(Level.SEVERE, "The app could not start", e);
            Dialogs.error("The app could not start:\n" + e.getMessage());
            Platform.exit();
            return;
        }
        stage.setTitle(APP_TITLE);
        stage.getIcons().add(new Image(Main.class.getResource(APP_ICON).toExternalForm()));
        Navigator.goTo(Navigator.LOGIN);
        stage.show();
    }

    public static void main(String[] args) {
        LoggingSetup.configure();
        launch(args);
    }
}
