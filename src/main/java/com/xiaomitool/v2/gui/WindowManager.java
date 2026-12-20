package com.xiaomitool.v2.gui;

import com.xiaomitool.v2.engine.ToolManager;
import com.xiaomitool.v2.engine.ToolRunner;
import com.xiaomitool.v2.gui.controller.*;
import com.xiaomitool.v2.gui.drawable.DrawableManager;
import com.xiaomitool.v2.gui.fxml.FxmlManager;
import com.xiaomitool.v2.gui.theme.Theme;
import com.xiaomitool.v2.gui.visual.OverlayPane;
import com.xiaomitool.v2.gui.visual.ToastPane;
import com.xiaomitool.v2.gui.visual.VisiblePane;
import com.xiaomitool.v2.logging.Log;
import com.xiaomitool.v2.utility.Pointer;
import com.xiaomitool.v2.utility.RunnableMessage;
import com.xiaomitool.v2.utility.SilentCompleteFuture;
import javafx.application.Platform;
import javafx.event.EventHandler;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import java.io.IOException;

public class WindowManager {
    public static final Color XIAOMI_COLOR = Color.rgb(255, 103, 0);
    public static final String XIAOMI_COLOR_HEX = "FF6700";
    public static final Color DEFAULT_BACKGROUND_COLOR = Theme.BACKGROUND;
    public static final Background DEFAULT_BACKGROUND = new Background(new BackgroundFill(DEFAULT_BACKGROUND_COLOR, null, null));
    public static final String FRAME_LOGIN = "LoginFrame";
    public static final String FRAME_MAIN = "MainFrame";
    public static final String FRAME_SETTINGS = "SettingsFrame";
    public static final double PREF_WIN_WIDTH = 860;
    public static final double PREF_WIN_HEIGHT = 860;
    public static final String DEFAULT_TITLE = "XiaoMiTool V2";
    private static final String FRAME_POPUP = "Popup";
    private static final Image ICON_IMAGE = DrawableManager.getResourceImage("icon.png");
    private static final DropShadow windowDropShadow = new DropShadow(22, 0, 10, Color.rgb(0, 0, 0, 0.55));
    private static Stage mainStage;
    private static ToastPane toastPane;
    private static OverlayPane mainOverlay;
    private static VisiblePane mainVisiblePane;


    private static MainWindowController mainWindowController = null;

    public static void setMainVisiblePane(VisiblePane pane) {
        mainVisiblePane = pane;
        mainVisiblePane.getPane().setMaxSize(PREF_WIN_WIDTH, PREF_WIN_HEIGHT - 90);
    }

    public static void removeTopContent() {
        removeTopContent(true);
    }

    public static void removeTopContent(boolean instant) {
        if (mainVisiblePane == null || ToolRunner.isStaleFlowThread()) {
            return;
        }
        final int flowGen = ToolRunner.flowGeneration();
        Runnable action = () -> {
            if (ToolRunner.flowGeneration() != flowGen || mainVisiblePane == null) {
                return;
            }
            mainVisiblePane.removeTop(instant);
        };
        if (Platform.isFxApplicationThread()) {
            action.run();
        } else {
            Platform.runLater(action);
        }
    }

    public static void setOnEmpty(Pane pane) {
        if (mainVisiblePane == null || ToolRunner.isStaleFlowThread()) {
            return;
        }
        final int flowGen = ToolRunner.flowGeneration();
        Runnable action = () -> {
            if (ToolRunner.flowGeneration() == flowGen && mainVisiblePane != null) {
                mainVisiblePane.onEmpty(pane);
            }
        };
        if (Platform.isFxApplicationThread()) {
            action.run();
        } else {
            Platform.runLater(action);
        }
    }

    /**
     * Clears every screen stacked in the main content area and resets its
     * stack mode; used when the user goes back to the initial choice.
     */
    public static void resetMainContent() {
        if (mainVisiblePane == null) {
            return;
        }
        Runnable runnable = () -> {
            mainVisiblePane.reset();
            if (mainOverlay != null) {
                mainOverlay.getChildren().clear();
            }
        };
        if (Platform.isFxApplicationThread()) {
            runnable.run();
        } else {
            Platform.runLater(runnable);
        }
    }

    /**
     * Shows or hides the "back to start" link over the main content. The
     * link is hidden on the initial "how should we work" choice and while
     * an installation procedure is running.
     */
    public static void setBackVisible(boolean visible) {
        if (ToolRunner.isStaleFlowThread()) {
            return;
        }
        MainWindowController controller = MainWindowController.getInstance();
        if (controller != null) {
            controller.setBackVisible(visible);
        }
    }

    public static void goBackToStart() {
        if (ToolRunner.isStaleFlowThread()) {
            return;
        }
        setBackVisible(false);
        ToolRunner.backToStart();
    }

    public static void setMainContent(Node node, boolean deleteUnder) {
        if (node == null) {
            throw new NullPointerException("Cannot set null node");
        }
        if (mainVisiblePane == null || ToolRunner.isStaleFlowThread()) {
            return;
        }
        final int flowGen = ToolRunner.flowGeneration();
        Runnable action = () -> {
            // The flow may have been cancelled by "back to start" while this
            // update was waiting for the FX thread; never draw a stale screen
            // on top of the fresh root choice.
            if (ToolRunner.flowGeneration() != flowGen || mainVisiblePane == null) {
                return;
            }
            mainVisiblePane.saveStack(!deleteUnder);
            mainVisiblePane.add(node);
            applyThemeToNode(node);
        };
        if (Platform.isFxApplicationThread()) {
            action.run();
        } else {
            Platform.runLater(action);
        }
    }

    /**
     * Nodes added to the main content after the window was created (for
     * example the disclaimer screen) are styled on insertion, so every screen
     * of the application gets the dark palette.
     */
    private static void applyThemeToNode(Node node) {
        // Also style leaf controls (Label/Button/Text) if they are inserted
        // as the main content directly, not only parent panes.
        Theme.applyToNode(node);
    }

    public static void hotKey() {
        mainStage.getScene().setOnKeyPressed(new EventHandler<KeyEvent>() {
            @Override
            public void handle(KeyEvent event) {
                Log.info(event.getCode().getName());
            }
        });
    }

    public static double getContentHeight() {
        if (mainVisiblePane != null && mainVisiblePane.getPane() != null && mainVisiblePane.getPane().getHeight() > 0) {
            return mainVisiblePane.getPane().getHeight();
        }
        return PREF_WIN_HEIGHT - 100;
    }

    public static double getContentWidth() {
        if (mainVisiblePane != null && mainVisiblePane.getPane() != null && mainVisiblePane.getPane().getWidth() > 0) {
            return mainVisiblePane.getPane().getWidth();
        }
        return PREF_WIN_WIDTH;
    }

    public static Stage getMainStage() {
        return mainStage;
    }

    public static Pane getMainPane() {
        return mainVisiblePane.getPane();
    }

    public static Stage mainWindow() {
        return mainStage;
    }

    public static Stage launchSettings() {
        return launchWindow(FRAME_SETTINGS, new SettingsController());
    }

    public static Stage launchLogin() {
        return launchWindow(FRAME_LOGIN, new LoginController());
    }


    public static void launchMain(Stage primaryStage, RunnableMessage onBeforeClose) {
        mainStage = primaryStage;
        mainWindowController = new MainWindowController();
        mainOverlay = new OverlayPane();
        toastPane = new ToastPane(mainOverlay, 300, 20, 10, 100, 1500);
        launchWindow(FRAME_MAIN, mainWindowController, primaryStage);
        mainWindowController.setOnBeforeClose(onBeforeClose);
        primaryStage.setOnCloseRequest(event -> {
            ToolManager.exit(0);
        });
    }

    public static Stage launchWindow(String fxml, DefaultController controller) {
        return launchWindow(fxml, controller, null);
    }

    public static void toast(String message) {
        if (toastPane == null) {
            Log.warn("Cannot toast message: " + message);
            return;
        }
        toastPane.toast(message);
    }

    public static Stage launchPopup(PopupWindow popupWindow) {
        SilentCompleteFuture<Stage> future = new SilentCompleteFuture<>();
        Runnable runnable = new Runnable() {
            @Override
            public void run() {
                Pointer<Pane> pointer = new Pointer<>();
                PopupController controller = new PopupController(popupWindow);
                Stage stage = launchWindow(FRAME_POPUP, controller, null, pointer);
                if (stage == null) {
                    future.complete(null);
                    return;
                }
                Parent p = stage.getScene().getRoot();
                pointer.pointed.setMinSize(popupWindow.getWidth(), popupWindow.getHeight());
                stage.setTitle(DEFAULT_TITLE);
                stage.sizeToScene();
                centerStage(stage);
                future.complete(stage);
            }
        };
        if (Platform.isFxApplicationThread()) {
            runnable.run();
        } else {
            Platform.runLater(runnable);
        }
        return future.getSilently();
    }

    private static Stage launchWindow(String fxml, DefaultController controller, Stage primaryStage) {
        return launchWindow(fxml, controller, primaryStage, null);
    }

    private static void centerStage(Stage stage) {
        if (mainStage == null || stage == mainStage || !mainStage.isShowing()) {
            stage.centerOnScreen();
            return;
        }
        double x = mainStage.getX() + (mainStage.getWidth() - stage.getWidth()) / 2;
        double y = mainStage.getY() + (mainStage.getHeight() - stage.getHeight()) / 2;
        stage.setX(x);
        stage.setY(y);
    }

    private static Stage launchWindow(String fxml, DefaultController controller, Stage primaryStage, Pointer<Pane> pointer) {
        boolean isMain = primaryStage == mainStage && primaryStage != null;
        if (isMain) {
            Log.info("Launching main window");
        }
        primaryStage = primaryStage != null ? primaryStage : new Stage();
        FXMLLoader loader = new FXMLLoader(FxmlManager.getFxml(fxml));
        controller.setPrimaryStage(primaryStage);
        loader.setController(controller);
        Parent root = null;
        Parent realRoot = null;
        try {
            root = loader.load();
        } catch (Exception e) {
            // Also covers runtime failures inside controller initializers:
            // returning null lets the caller complete its future instead of
            // blocking forever on the FX thread.
            Log.error("Failed to load " + fxml + " fxml resource: " + e.getMessage());
            Log.exc(e);
            return null;
        }
        Background background = DEFAULT_BACKGROUND;
        if (pointer != null) {
            pointer.pointed = (Pane) root;
        }
        if (root instanceof Pane) {
            ((Pane) root).setBackground(background);
            if (isMain && mainOverlay == null) {
                mainOverlay = new OverlayPane();
                toastPane = new ToastPane(mainOverlay, 300, 20, 10, 100, 1500);
            }
        } else {
            background = null;
        }
        Scene scene;
        realRoot = root;
        if (background != null) {
            StackPane pane = new StackPane(root);
            if (isMain) {
                pane.getChildren().add(mainOverlay);
            }
            pane.setStyle("-fx-background-color: rgba(0, 0, 0, 0.0);");
            root.setEffect(windowDropShadow);
            pane.setPadding(new Insets(14));
            realRoot = pane;
        }
        scene = new Scene(realRoot);
        // apply() runs once the scene graph is fully built, and again after
        // showing because JavaFX creates the skins lazily and some inline
        // styles are re-evaluated by the first layout pass.
        Theme.apply(scene);
        if (ICON_IMAGE != null) {
            primaryStage.getIcons().add(ICON_IMAGE);
        }
        primaryStage.setTitle(DEFAULT_TITLE);
        scene.setFill(Color.TRANSPARENT);
        if (!isMain) {
            primaryStage.initModality(Modality.APPLICATION_MODAL);
            primaryStage.initOwner(mainStage);
        }
        primaryStage.initStyle(StageStyle.TRANSPARENT);
        primaryStage.setScene(scene);
        ToolManager.showStage(primaryStage);
        primaryStage.getScene().getRoot().applyCss();
        Theme.apply(scene);
        if (!isMain) {
            centerStage(primaryStage);
        }
        return primaryStage;
    }

    public static void runNowOrLater(Runnable runnable) {
        if (Platform.isFxApplicationThread()) {
            runnable.run();
        } else {
            Platform.runLater(runnable);
        }
    }

    public static void popup(String string, PopupWindow.Icon icon) {
        runNowOrLater(new Runnable() {
            @Override
            public void run() {
                PopupWindow popupWindow = new PopupWindow.ImageTextPopup(string, icon);
                launchPopup(popupWindow);
            }
        });
    }

    public static OverlayPane requireOverlayPane() {
        return mainOverlay;
    }

    public static Text newText(String textValue, boolean center, double fontSize) {
        Text text = new Text(textValue);
        text.setWrappingWidth(getContentWidth() - 100);
        if (center) {
            text.setTextAlignment(TextAlignment.CENTER);
        }
        text.setFont(Font.font(fontSize));
        return text;
    }

    public static Text newText(String textValue, boolean center) {
        return newText(textValue, center, 15);
    }


}
