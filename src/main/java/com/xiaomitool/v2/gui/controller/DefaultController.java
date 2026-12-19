package com.xiaomitool.v2.gui.controller;

import com.xiaomitool.v2.engine.ToolManager;
import com.xiaomitool.v2.gui.GuiUtils;
import com.xiaomitool.v2.language.LRes;
import com.xiaomitool.v2.logging.Log;
import com.xiaomitool.v2.utility.RunnableMessage;
import com.xiaomitool.v2.utility.WaitSemaphore;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.image.ImageView;
import javafx.stage.Stage;

public abstract class DefaultController {
    protected Stage primaryStage;
    private WaitSemaphore waitCloseSemaphre = new WaitSemaphore(0);
    private double stageX, stageY;
    private RunnableMessage onBeforeClose = null;

    public DefaultController() {
    }

    public DefaultController(Stage primaryStage) {
        this.primaryStage = primaryStage;
    }

    public WaitSemaphore getWaitCloseSemaphre() {
        return waitCloseSemaphre;
    }

    protected void initHeaderDrag(Node HEADER) {
        HEADER.setOnMousePressed(event -> {
            HEADER.setCursor(Cursor.CLOSED_HAND);
            stageX = event.getSceneX();
            stageY = event.getSceneY();
        });
        HEADER.setOnMouseReleased(event -> {
            HEADER.setCursor(Cursor.DEFAULT);
            stageX = event.getSceneX();
            stageY = event.getSceneY();
        });
        HEADER.setOnMouseDragged(event -> {
            primaryStage.setX(event.getScreenX() - stageX);
            primaryStage.setY(event.getScreenY() - stageY);
        });
    }

    public void setPrimaryStage(Stage primaryStage) {
        this.primaryStage = primaryStage;
    }

    public void setOnBeforeClose(RunnableMessage onBeforeClose) {
        this.onBeforeClose = onBeforeClose;
    }

    public void closeWindow() {
        closeWindow(false);
    }

    public void closeWindow(boolean exit) {
        Runnable close = new Runnable() {
            @Override
            public void run() {
                try {
                    if (onBeforeClose != null) {
                        int run = onBeforeClose.run();
                        if (run != 0) {
                            return;
                        }
                    }
                } catch (InterruptedException e) {
                    Log.warn("Interrupted exception: " + e.getMessage());
                }
                Platform.runLater(new Runnable() {
                    @Override
                    public void run() {
                        waitCloseSemaphre.increase();
                        if (exit) {
                            ToolManager.exit(0);
                        } else {
                            ToolManager.closeStage(primaryStage);
                        }
                    }
                });
            }
        };
        if (Platform.isFxApplicationThread()) {
            new Thread(close).start();
        } else {
            close.run();
        }
    }

    protected void setCloseImage(ImageView IMG_CLOSE) {
        setCloseImage(IMG_CLOSE, false);
    }

    protected void setCloseImage(ImageView IMG_CLOSE, boolean exit) {
        IMG_CLOSE.setOnMouseClicked(event -> {
            closeWindow(exit);
        });
        GuiUtils.tooltip(IMG_CLOSE, LRes.TIP_WINDOW_CLOSE);
        setTitleBarViewport(IMG_CLOSE);
    }

    protected void setMinifyImage(ImageView IMG_MIN) {
        IMG_MIN.setOnMouseClicked(event -> primaryStage.setIconified(true));
        GuiUtils.tooltip(IMG_MIN, LRes.TIP_WINDOW_MINIMIZE);
        setTitleBarViewport(IMG_MIN);
    }

    /**
     * Title bar glyphs are 3-frame sprite strips (normal, hover, pressed),
     * 11x12 px per frame. The initial viewport must be set from code: an
     * ImageView with preserveRatio computes the aspect ratio from the whole
     * strip (33x12) when it has no viewport, which squashes the first frame,
     * and the FXML viewport of the old 13px-tall strips pointed outside the
     * 12px image. GuiUtils.setViewportChange() then swaps frames on hover.
     */
    private void setTitleBarViewport(ImageView image) {
        image.setSmooth(true);
        image.setViewport(new Rectangle2D(0, 0, 11, 12));
        GuiUtils.setViewportChange(image, new GuiUtils.GetViewport() {
            @Override
            public Rectangle2D get(int index) {
                return new Rectangle2D(index * 11, 0, 11, 12);
            }
        });
    }

    @FXML
    protected abstract void initialize();
}
