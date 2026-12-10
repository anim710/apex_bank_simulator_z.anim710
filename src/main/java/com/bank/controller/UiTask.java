package com.bank.controller;

import java.util.function.Consumer;

import javafx.concurrent.Task;

import com.bank.exception.BankException;

/**
 * Runs slow work (database calls, PIN hashing) on a background thread, so the window never freezes.
 * When the work is done, onSuccess runs back on the JavaFX thread, where it is safe to update the screen.
 * If the work fails, the error is shown in a pop-up.
 */
public final class UiTask {

    /** The slow part. Runs on a background thread, so it must not touch the screen. */
    @FunctionalInterface
    public interface Work<T> {
        T run() throws BankException;
    }

    private UiTask() {
    }

    public static <T> void run(Work<T> work, Consumer<T> onSuccess) {
        run(work, onSuccess, Dialogs::error);
    }

    /** Same as above, but the screen decides what to do when the work fails. */
    public static <T> void run(Work<T> work, Consumer<T> onSuccess, Consumer<Throwable> onFailure) {
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return work.run();
            }
        };
        task.setOnSucceeded(event -> onSuccess.accept(task.getValue()));
        task.setOnFailed(event -> onFailure.accept(task.getException()));

        Thread thread = new Thread(task, "bank-ui-task");
        thread.setDaemon(true);
        thread.start();
    }
}
