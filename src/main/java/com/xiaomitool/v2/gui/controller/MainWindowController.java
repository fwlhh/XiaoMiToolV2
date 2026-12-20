package com.xiaomitool.v2.gui.controller;

import com.xiaomitool.v2.engine.ToolManager;
import com.xiaomitool.v2.engine.ToolRunner;
import com.xiaomitool.v2.gui.GuiObjects;
import com.xiaomitool.v2.gui.GuiUtils;
import com.xiaomitool.v2.gui.WindowManager;
import com.xiaomitool.v2.gui.theme.Theme;
import com.xiaomitool.v2.gui.visual.VisiblePane;
import com.xiaomitool.v2.language.LRes;
import com.xiaomitool.v2.utility.utils.InetUtils;
import javafx.application.Platform;
import javafx.event.EventHandler;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

public class MainWindowController extends DefaultController {
    private static MainWindowController instance = null;
    private Stage primaryStage;
    private double stageX, stageY;
    @FXML
    private HBox HEADER;
    @FXML
    private ImageView IMG_SETTINGS, IMG_CLOSE, IMG_MIN;
    @FXML
    private Hyperlink TRANSLATED_LINK, LOGIN_LINK;
    @FXML
    private Label LOGIN_NUMBER, VERSION_NUMBER, TEXT_TRANSLATED_BY;
    @FXML
    private BorderPane BORDER_PANE;
    private Hyperlink BACK_LINK;
    private StackPane BACK_HOLDER;
    private String translateUrl = null;

    public MainWindowController() {
    }

    public MainWindowController(Stage primaryStage) {
        super(primaryStage);
        this.primaryStage = primaryStage;
    }

    public static MainWindowController getInstance() {
        return instance;
    }

    @FXML
    protected void initialize() {
        initHeaderDrag(HEADER);
        setSettingsImage(IMG_SETTINGS);
        setCloseImage(IMG_CLOSE, true);
        setMinifyImage(IMG_MIN);
        initOnClick();
        initVisiblePane();
        initDisclaimer();
        initTranslateClick();
        initText();
        saveNodes();
        instance = this;
    }

    public void retext() {
        initText();
    }

    private void initText() {
        TEXT_TRANSLATED_BY.setText(LRes.TRANSLATED_BY.toString());
        String version = "V" + ToolManager.TOOL_VERSION;
        if (ToolManager.TOOL_VERSION_EX != null && !ToolManager.TOOL_VERSION_EX.isEmpty()) {
            version += " (" + ToolManager.TOOL_VERSION_EX + ")";
        }
        VERSION_NUMBER.setText(version);
        TRANSLATED_LINK.setText(LRes.TRANSLATOR.toString());
        LOGIN_LINK.setText(LRes.LOGIN.toString());
        TRANSLATED_LINK.setTextFill(Theme.ACCENT_HOVER);
        LOGIN_LINK.setTextFill(Theme.ACCENT_HOVER);
        if (BACK_LINK != null) {
            BACK_LINK.setText(LRes.BACK_TO_START.toString());
        }
        GuiUtils.tooltip(IMG_SETTINGS, LRes.TIP_WINDOW_SETTINGS);
        translateUrl = LRes.TRANSLATOR_URL.toString();
    }

    private void initVisiblePane() {
        VisiblePane pane = new VisiblePane();
        WindowManager.setMainVisiblePane(pane);
        // The back link floats at the top-left of the content area, so it
        // stays reachable on every section screen without changing the
        // layout of the individual screens. It is shown only when there is
        // something to go back to (see WindowManager.setBackVisible).
        BACK_LINK = new Hyperlink(LRes.BACK_TO_START.toString());
        BACK_LINK.setId("BACK_LINK");
        BACK_LINK.setFont(Theme.font(14));
        BACK_LINK.setPadding(new Insets(5, 12, 5, 12));
        BACK_LINK.setBackground(Theme.fill(Theme.SURFACE_ALT, 10));
        BACK_LINK.setFocusTraversable(false);
        BACK_LINK.setVisible(false);
        BACK_LINK.setManaged(false);
        BACK_LINK.setOnMouseClicked(event -> WindowManager.goBackToStart());
        HBox backBox = new HBox(BACK_LINK);
        backBox.setAlignment(Pos.TOP_LEFT);
        backBox.setPadding(new Insets(8, 0, 0, 8));
        backBox.setPickOnBounds(false);
        BACK_HOLDER = new StackPane(backBox);
        BACK_HOLDER.setAlignment(Pos.TOP_LEFT);
        BACK_HOLDER.setPickOnBounds(false);
        StackPane wrapper = new StackPane(pane.getPane(), BACK_HOLDER);
        BORDER_PANE.setCenter(wrapper);
    }

    /** Shows or hides the "back to start" link (safe from any thread). */
    public void setBackVisible(boolean visible) {
        if (BACK_LINK == null || BACK_HOLDER == null) {
            return;
        }
        Runnable action = () -> {
            BACK_LINK.setVisible(visible);
            BACK_LINK.setManaged(visible);
            BACK_HOLDER.setVisible(visible);
        };
        if (Platform.isFxApplicationThread()) {
            action.run();
        } else {
            Platform.runLater(action);
        }
    }

    private void initDisclaimer() {
        ToolRunner.start();
    }

    private void saveNodes() {
        GuiObjects.set(GuiObjects.IMG_CLOSE, IMG_CLOSE);
        GuiObjects.set(GuiObjects.IMG_MINIFY, IMG_MIN);
        GuiObjects.set(GuiObjects.IMG_SETTINGS, IMG_SETTINGS);
        GuiObjects.set(GuiObjects.LOGIN_LINK, LOGIN_LINK);
        GuiObjects.set(GuiObjects.LOGIN_NUMBER, LOGIN_NUMBER);
    }

    private void setSettingsImage(ImageView IMG_SETTINGS) {
        // 6-frame strip (normal, hover, accent, accent hover, pressed, pressed hover), 12x14 per frame
        IMG_SETTINGS.setSmooth(true);
        IMG_SETTINGS.setViewport(new Rectangle2D(0, 0, 12, 14));
        GuiUtils.setViewportChange(IMG_SETTINGS, new GuiUtils.GetViewport() {
            @Override
            public Rectangle2D get(int index) {
                return new Rectangle2D(index * 12, 0, 12, 14);
            }
        });

        IMG_SETTINGS.setOnMouseClicked(new EventHandler<MouseEvent>() {
            @Override
            public void handle(MouseEvent event) {
                WindowManager.launchSettings();
            }
        });
    }

    private void initOnClick() {
        LOGIN_LINK.setOnMouseClicked(new EventHandler<MouseEvent>() {
            @Override
            public void handle(MouseEvent event) {
                LoginController.loginClick();
            }
        });
    }

    private void initTranslateClick() {
        TRANSLATED_LINK.setOnMouseClicked(new EventHandler<MouseEvent>() {
            @Override
            public void handle(MouseEvent event) {
                if (translateUrl != null && translateUrl.startsWith("http")) {
                    InetUtils.openUrlInBrowser(translateUrl);
                }
            }
        });
    }
}
