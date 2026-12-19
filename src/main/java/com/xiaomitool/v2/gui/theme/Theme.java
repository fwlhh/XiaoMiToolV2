package com.xiaomitool.v2.gui.theme;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.text.Text;
import javafx.util.Callback;

import java.util.ArrayList;

/**
 * Dark theme that follows the macOS 26 "Liquid Glass" look: a dimmed
 * canvas, rounded cards with hairline borders, light typography and the
 * Xiaomi orange as accent.
 * <p>
 * The palette is applied directly to the scene graph instead of relying on
 * an external stylesheet, because the stylesheet resource is not part of the
 * packaged classpath.
 */
public final class Theme {
    public static final Color BACKGROUND = Color.web("#1B1B1E");
    public static final Color SURFACE = Color.web("#252529");
    public static final Color SURFACE_ALT = Color.web("#2F2F35");
    public static final Color SURFACE_HOVER = Color.web("#3A3A42");
    public static final Color BORDER = Color.web("#3E3E46");
    public static final Color BORDER_STRONG = Color.web("#5A5A66");
    public static final Color TEXT = Color.web("#F5F5F7");
    public static final Color TEXT_SECONDARY = Color.web("#A1A1AA");
    public static final Color TEXT_DISABLED = Color.web("#6B6B75");
    public static final Color ACCENT = Color.web("#FF6700");
    public static final Color ACCENT_HOVER = Color.web("#FF8A3D");
    public static final Color ACCENT_SOFT = Color.web("#3A2A1E");
    public static final Color SUCCESS = Color.web("#34C759");
    public static final Color ERROR = Color.web("#FF453A");
    public static final Color WARNING = Color.web("#FF9F0A");

    public static final Background BACKGROUND_FILL = fill(BACKGROUND, 0);
    public static final Background SURFACE_FILL = fill(SURFACE, 14);
    public static final Background SURFACE_ALT_FILL = fill(SURFACE_ALT, 12);
    public static final Background SURFACE_HOVER_FILL = fill(SURFACE_HOVER, 12);
    public static final Background ACCENT_SOFT_FILL = fill(ACCENT_SOFT, 12);

    private Theme() {
    }

    public static Background fill(Color color, double radius) {
        return new Background(new BackgroundFill(color, new CornerRadii(radius), Insets.EMPTY));
    }

    public static boolean isDark() {
        return true;
    }

    /**
     * Applies the dark palette to a scene. Every window of the application
     * goes through this method, so the theme is the default everywhere.
     */
    public static void apply(Scene scene) {
        if (scene == null || scene.getRoot() == null) {
            return;
        }
        scene.setFill(BACKGROUND);
        applyToNode(scene.getRoot());
    }

    /**
     * Walks the scene graph and applies the dark palette to every node.
     * Nodes created later (dialogs, popups, dynamically added content) are
     * covered because the palette is re-applied whenever a window opens.
     */
    public static void applyToNode(Node node) {
        if (node == null) {
            return;
        }
        styleNode(node);
        if (node instanceof Parent) {
            java.util.List<Node> children = new ArrayList<>(((Parent) node).getChildrenUnmodifiable());
            for (Node child : children) {
                if (!(node instanceof javafx.scene.control.Control) || !child.getClass().getName().startsWith("com.sun.")) {
                    applyToNode(child);
                }
            }
        }
    }

    private static void styleNode(Node node) {
        if (node instanceof Hyperlink) {
            Hyperlink link = (Hyperlink) node;
            link.setTextFill(ACCENT_HOVER);
            link.setStyle("-fx-border-color: transparent; -fx-text-fill: " + toHex(ACCENT_HOVER) + ";");
        } else if (node instanceof ToggleButton) {
            ToggleButton toggle = (ToggleButton) node;
            toggle.setTextFill(TEXT);
            toggle.setBackground(fill(SURFACE_ALT, 10));
            toggle.setStyle("-fx-background-radius: 10; -fx-border-color: " + toHex(BORDER) + "; -fx-border-radius: 10; -fx-border-width: 1;");
        } else if (node instanceof Button) {
            Button button = (Button) node;
            button.setTextFill(TEXT);
            String style = button.getStyle() == null ? "" : button.getStyle();
            if (!style.contains("-fx-background-color")) {
                button.setStyle(style + "; -fx-background-color: " + toHex(SURFACE_ALT) + "; -fx-background-radius: 10;"
                        + " -fx-border-color: " + toHex(BORDER) + "; -fx-border-radius: 10; -fx-border-width: 1;"
                        + " -fx-text-fill: " + toHex(TEXT) + "; -fx-font-weight: 600; -fx-padding: 8 18 8 18;");
            }
        } else if (node instanceof CheckBox) {
            CheckBox checkBox = (CheckBox) node;
            checkBox.setTextFill(TEXT);
            // The check mark is a separate shape in the skin; the default
            // light-theme mark is white, so tint it with the palette.
            checkBox.setStyle("-fx-text-fill: " + toHex(TEXT) + "; -fx-mark-color: " + toHex(ACCENT) + ";"
                    + " -fx-mark-highlight-color: " + toHex(ACCENT) + ";"
                    + " -fx-box-border: " + toHex(BORDER_STRONG) + ";"
                    + " -fx-inner-border: " + toHex(SURFACE_ALT) + ";"
                    + " -fx-body-color: " + toHex(SURFACE_ALT) + ";"
                    + " -fx-body-color-hover: " + toHex(SURFACE_HOVER) + ";"
                    + " -fx-focus-color: " + toHex(ACCENT) + "; -fx-faint-focus-color: transparent;");
        } else if (node instanceof ComboBox) {
            styleComboBox((ComboBox<?>) node);
        } else if (node instanceof ComboBoxBase) {
            ComboBoxBase<?> box = (ComboBoxBase<?>) node;
            box.setStyle("-fx-background-color: " + toHex(SURFACE_ALT) + "; -fx-background-radius: 10;"
                    + " -fx-border-color: " + toHex(BORDER) + "; -fx-border-radius: 10; -fx-border-width: 1;");
        } else if (node instanceof TextInputControl) {
            TextInputControl input = (TextInputControl) node;
            String style = input.getStyle() == null ? "" : input.getStyle();
            if (!style.contains("-fx-background-color")) {
                input.setStyle(style + "; -fx-background-color: " + toHex(SURFACE_ALT) + "; -fx-background-radius: 10;"
                        + " -fx-border-color: " + toHex(BORDER) + "; -fx-border-radius: 10; -fx-border-width: 1;"
                        + " -fx-text-fill: " + toHex(TEXT) + "; -fx-prompt-text-fill: " + toHex(TEXT_DISABLED) + ";"
                        + " -fx-highlight-fill: " + toHex(ACCENT) + "; -fx-highlight-text-fill: #FFFFFF;");
            }
        } else if (node instanceof TableView) {
            styleTable((TableView<?>) node);
        } else if (node instanceof ProgressBar) {
            ProgressBar bar = (ProgressBar) node;
            bar.setStyle("-fx-accent: " + toHex(ACCENT) + "; -fx-background-color: " + toHex(SURFACE_ALT) + "; -fx-background-radius: 8;");
        } else if (node instanceof Label) {
            ((Label) node).setTextFill(TEXT);
        } else if (node instanceof Text) {
            Text text = (Text) node;
            if (text.getFill() == null || Color.BLACK.equals(text.getFill())) {
                text.setFill(TEXT);
            }
        } else if (node instanceof ScrollPane) {
            ScrollPane scroll = (ScrollPane) node;
            scroll.setStyle("-fx-background: transparent; -fx-background-color: transparent; -fx-padding: 0;");
        } else if (node instanceof Region && !(node instanceof Pane)) {
            styleScrollBar((Region) node);
        } else if (node instanceof Pane) {
            stylePane((Pane) node);
        }
    }

    private static void styleComboBox(ComboBox<?> combo) {
        combo.setStyle("-fx-background-color: " + toHex(SURFACE_ALT) + "; -fx-background-radius: 10;"
                + " -fx-border-color: " + toHex(BORDER) + "; -fx-border-radius: 10; -fx-border-width: 1;"
                + " -fx-text-fill: " + toHex(TEXT) + ";");
        ListCell<?> buttonCell = combo.getButtonCell();
        if (buttonCell != null) {
            buttonCell.setTextFill(TEXT);
            buttonCell.setBackground(fill(SURFACE_ALT, 8));
        }
        // Popup list cells are created from the cell factory; wrap the
        // existing factory so custom cells keep their formatting but get the
        // dark colors.
        wrapCellFactory(combo);
        if (combo.getSkin() instanceof ComboBoxListViewSkin) {
            stylePopup(combo);
        } else {
            combo.skinProperty().addListener((obs, oldSkin, newSkin) -> {
                if (newSkin instanceof ComboBoxListViewSkin) {
                    stylePopup(combo);
                }
            });
        }
    }

    private static void wrapCellFactory(ComboBox<?> combo) {
        @SuppressWarnings("unchecked")
        ComboBox<Object> raw = (ComboBox<Object>) combo;
        Callback<ListView<Object>, ListCell<Object>> factory = raw.getCellFactory();
        if (factory == null) {
            raw.setCellFactory(list -> darkCell());
            return;
        }
        raw.setCellFactory(list -> {
            ListCell<Object> cell = factory.call(list);
            if (cell == null) {
                return darkCell();
            }
            cell.setTextFill(TEXT);
            cell.selectedProperty().addListener((obs, was, is) -> {
                cell.setTextFill(is ? Color.WHITE : TEXT);
                cell.setBackground(fill(is ? ACCENT : Color.TRANSPARENT, 7));
            });
            return cell;
        });
    }

    private static void stylePopup(ComboBox<?> combo) {
        ComboBoxListViewSkin<?> skin = (ComboBoxListViewSkin<?>) combo.getSkin();
        Node popup = skin.getPopupContent();
        if (popup instanceof Parent) {
            Parent parent = (Parent) popup;
            parent.setStyle("-fx-background-color: transparent; -fx-padding: 0; -fx-background-insets: 0; -fx-border-width: 0;");
            for (Node child : parent.getChildrenUnmodifiable()) {
                applyPopupBackground(child);
            }
        }
        if (popup instanceof ListView) {
            @SuppressWarnings("unchecked")
            ListView<Object> list = (ListView<Object>) popup;
            list.setStyle("-fx-background-color: transparent; -fx-padding: 0; -fx-background-insets: 0; -fx-border-width: 0;");
        }
    }

    private static void applyPopupBackground(Node node) {
        if (node instanceof Region) {
            Region region = (Region) node;
            String cls = String.join(" ", region.getStyleClass());
            if (cls.contains("virtual-flow") || cls.contains("clipped-container") || cls.contains("sheet") || cls.contains("viewport")) {
                region.setStyle("-fx-background-color: " + toHex(SURFACE) + "; -fx-background-radius: 10; -fx-padding: 0;");
            }
        }
        if (node instanceof Parent) {
            for (Node child : ((Parent) node).getChildrenUnmodifiable()) {
                applyPopupBackground(child);
            }
        }
    }

    private static ListCell<Object> darkCell() {
        ListCell<Object> cell = new ListCell<Object>() {
            @Override
            protected void updateItem(Object item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.toString());
                setTextFill(TEXT);
            }
        };
        cell.setBackground(fill(SURFACE_ALT, 8));
        return cell;
    }

    private static void styleScrollBar(Region region) {
        String cls = String.join(" ", region.getStyleClass());
        if (cls.contains("scroll-bar")) {
            region.setStyle("-fx-background-color: transparent;");
        } else if (cls.contains("thumb")) {
            region.setStyle("-fx-background-color: " + toHex(Color.web("#4A4A55")) + "; -fx-background-radius: 6;");
        }
    }

    private static void stylePane(Pane pane) {
        String cls = String.join(" ", pane.getStyleClass());
        if (cls.contains("root") || cls.contains("overlay")) {
            return;
        }
        Background bg = pane.getBackground();
        if (bg == null || bg.getFills().isEmpty()) {
            return;
        }
        BackgroundFill f = bg.getFills().get(0);
        Paint fill = f.getFill();
        if (!(fill instanceof Color)) {
            return;
        }
        Color c = (Color) fill;
        if (c.getOpacity() > 0.5 && (c.getRed() + c.getGreen() + c.getBlue()) / 3 > 0.6) {
            // Light backgrounds from the original layout become dark cards.
            pane.setBackground(new Background(new BackgroundFill(SURFACE, f.getRadii(), f.getInsets())));
        }
    }

    public static void styleTable(TableView<?> tableView) {
        tableView.setStyle("-fx-focus-color: " + toHex(ACCENT) + ";\n" +
                "-fx-faint-focus-color: transparent;\n" +
                "-fx-selection-bar: " + toHex(ACCENT) + "; -fx-selection-bar-non-focused: " + toHex(SURFACE_HOVER) + ";");
        tableView.setBorder(javafx.scene.layout.Border.EMPTY);
        tableView.setBackground(fill(SURFACE, 12));
    }

    public static String toHex(Color color) {
        return String.format("#%02X%02X%02X", Math.round(color.getRed() * 255), Math.round(color.getGreen() * 255), Math.round(color.getBlue() * 255));
    }

    /**
     * Sets the text color of a node when no other explicit color was set.
     */
    public static void styleText(Text text) {
        if (text.getFill() == null || Color.BLACK.equals(text.getFill())) {
            text.setFill(TEXT);
        }
    }

    public static void styleText(Text text, Color color) {
        text.setFill(color);
    }

    /**
     * A rounded card container used by the main content area.
     */
    public static <T extends Region> T card(T region) {
        region.setBackground(SURFACE_FILL);
        region.setStyle("-fx-background-radius: 14; -fx-border-radius: 14; -fx-border-color: " + toHex(BORDER) + "; -fx-border-width: 1;");
        return region;
    }

    public static void styleTitle(Labeled label) {
        label.setTextFill(TEXT);
    }

    public static void styleSubtitle(Labeled label) {
        label.setTextFill(TEXT_SECONDARY);
    }

    public static void styleAccentButton(Button button) {
        button.setBackground(ACCENT_SOFT_FILL);
        button.setTextFill(ACCENT);
        button.setStyle("-fx-background-radius: 10; -fx-border-radius: 10; -fx-border-color: " + toHex(ACCENT.deriveColor(0, 1, 1, 0.55)) + "; -fx-border-width: 1;");
    }
}
