package com.bank.controller;

import java.util.Map;

import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

/** Table cells that add colour: green/red amounts, an icon per transaction type and status "pills". */
final class Cells {

    /** Transaction type -> icon and badge colour (both are style classes in app.css). */
    private static final Map<String, String[]> TYPE_LOOK = Map.of(
            "DEPOSIT", new String[] {"icon-in", "badge-green"},
            "WITHDRAW", new String[] {"icon-out", "badge-red"},
            "TRANSFER", new String[] {"icon-transfer", "badge-blue"},
            "INTEREST", new String[] {"icon-interest", "badge-green"},
            "FEE", new String[] {"icon-fee", "badge-red"},
            "REVERSAL", new String[] {"icon-undo", "badge-amber"});

    /** Status text -> pill colour. */
    private static final Map<String, String> STATUS_LOOK = Map.of(
            "ACTIVE", "pill-green",
            "APPROVED", "pill-green",
            "ok", "pill-green",
            "PENDING", "pill-amber",
            "FROZEN", "pill-red",
            "LOCKED", "pill-red",
            "REJECTED", "pill-red",
            "CLOSED", "pill-blue");

    private Cells() {
    }

    /** "+..." is shown green and "-..." red. */
    static <S> TableCell<S, String> signedAmount(TableColumn<S, String> column) {
        return new TableCell<>() {
            @Override
            protected void updateItem(String text, boolean empty) {
                super.updateItem(text, empty);
                getStyleClass().removeAll("money-in", "money-out");
                setText(empty ? null : text);
                if (!empty && text != null) {
                    getStyleClass().add(text.startsWith("-") ? "money-out" : "money-in");
                }
            }
        };
    }

    /** A small coloured icon in front of the transaction type name. */
    static <S> TableCell<S, String> transactionType(TableColumn<S, String> column) {
        return new TableCell<>() {
            @Override
            protected void updateItem(String type, boolean empty) {
                super.updateItem(type, empty);
                if (empty || type == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                String[] look = TYPE_LOOK.getOrDefault(type, new String[] {"icon-fee", "badge-blue"});
                Region icon = new Region();
                icon.getStyleClass().addAll("icon", "icon-small", look[0]);
                StackPane badge = new StackPane(icon);
                badge.getStyleClass().addAll("type-badge", look[1]);
                setGraphic(badge);
                setGraphicTextGap(10);
                setText(type.charAt(0) + type.substring(1).toLowerCase());
            }
        };
    }

    /** The status as a small rounded, coloured label. */
    static <S> TableCell<S, String> statusPill(TableColumn<S, String> column) {
        return new TableCell<>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                setText(null);
                if (empty || status == null) {
                    setGraphic(null);
                    return;
                }
                Label pill = new Label(status);
                pill.getStyleClass().addAll("pill", STATUS_LOOK.getOrDefault(status, "pill-blue"));
                setGraphic(pill);
                setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            }
        };
    }
}
