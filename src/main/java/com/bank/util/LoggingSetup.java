package com.bank.util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.FileHandler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

/** Sends every log line from our code (package com.bank) to logs/bank.log as well as the console. */
public final class LoggingSetup {

    private static final Path LOG_FOLDER = Path.of("logs");
    private static final String LOG_FILE = "logs/bank.log";
    // date time LEVEL logger - message (and stack trace if any)
    private static final String LINE_FORMAT = "%1$tF %1$tT %4$s %3$s - %5$s%6$s%n";

    private LoggingSetup() {
    }

    public static void configure() {
        System.setProperty("java.util.logging.SimpleFormatter.format", LINE_FORMAT);
        Logger appLogger = Logger.getLogger("com.bank");
        try {
            Files.createDirectories(LOG_FOLDER);
            FileHandler file = new FileHandler(LOG_FILE, true);
            file.setFormatter(new SimpleFormatter());
            appLogger.addHandler(file);
        } catch (IOException e) {
            appLogger.log(Level.WARNING, "Could not open " + LOG_FILE + ", logging to the console only", e);
        }
    }
}
