package com.xiaomitool.v2.gui;

import com.xiaomitool.v2.gui.drawable.DrawableManager;
import com.xiaomitool.v2.gui.theme.Theme;
import com.xiaomitool.v2.gui.visual.LoadingAnimation;
import com.xiaomitool.v2.logging.Log;
import javafx.animation.FadeTransition;
import javafx.application.Preloader;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

/**
 * Dark splash screen in the style of macOS 26: a rounded card with the
 * Xiaomi logo, the application name, a subtle loading indicator and a short
 * version line.
 */
public class SplashScreen extends Preloader {
    private static final double WIDTH = 460;
    private static final double HEIGHT = 320;
    private static final double RADIUS = 22;

    private static SplashScreen instance;
    private String title;
    private Image image;
    private Stage primaryStage, secondaryStage;

    public SplashScreen(String title, Image image) {
        Log.debug(image);
        this.title = title;
        this.image = image;
    }

    public static SplashScreen getInstance() {
        return instance;
    }

    @Override
    public void start(Stage primaryStage) {
        this.primaryStage = primaryStage;
        StackPane root = buildContent();
        Scene scene = new Scene(root, WIDTH, HEIGHT);
        scene.setFill(Color.TRANSPARENT);
        primaryStage.setTitle(this.title);
        primaryStage.initStyle(StageStyle.TRANSPARENT);
        primaryStage.setScene(scene);
        primaryStage.setAlwaysOnTop(true);
        primaryStage.centerOnScreen();
        primaryStage.show();
        FadeTransition fade = new FadeTransition(Duration.millis(350), root);
        fade.setFromValue(0);
        fade.setToValue(1);
        fade.play();
        instance = this;
    }

    private StackPane buildContent() {
        StackPane card = new StackPane();
        card.setBackground(new Background(new BackgroundFill(Theme.SURFACE, new CornerRadii(RADIUS), Insets.EMPTY)));
        card.setStyle("-fx-background-color: " + Theme.toHex(Theme.SURFACE) + "; -fx-background-radius: " + RADIUS + ";"
                + " -fx-border-color: " + Theme.toHex(Theme.BORDER) + "; -fx-border-radius: " + RADIUS + "; -fx-border-width: 1;");
        card.setEffect(new DropShadow(36, 0, 14, Color.rgb(0, 0, 0, 0.55)));

        VBox box = new VBox();
        box.setAlignment(Pos.CENTER);
        box.setSpacing(14);
        box.setPadding(new Insets(36, 30, 30, 30));

        StackPane badge = new StackPane();
        badge.setPrefSize(84, 84);
        badge.setMinSize(84, 84);
        badge.setMaxSize(84, 84);
        badge.setBackground(new Background(new BackgroundFill(Theme.ACCENT_SOFT, new CornerRadii(24), Insets.EMPTY)));
        badge.setStyle("-fx-background-color: " + Theme.toHex(Theme.ACCENT_SOFT) + "; -fx-background-radius: 24;"
                + " -fx-border-color: " + Theme.toHex(Theme.ACCENT.deriveColor(0, 1, 1, 0.55)) + "; -fx-border-radius: 24; -fx-border-width: 1;");
        ImageView logo = new ImageView(DrawableManager.getResourceImage("mi.png"));
        logo.setFitWidth(56);
        logo.setFitHeight(56);
        logo.setPreserveRatio(true);
        badge.getChildren().add(logo);

        Label name = new Label(title == null || title.isEmpty() ? "XiaoMiTool V2" : title);
        name.setFont(Font.font("System", FontWeight.BOLD, 26));
        name.setTextFill(Theme.TEXT);

        Label subtitle = new Label("Xiaomi devices toolkit");
        subtitle.setFont(Font.font("System", 13));
        subtitle.setTextFill(Theme.TEXT_SECONDARY);

        LoadingAnimation animation = new LoadingAnimation(160);

        box.getChildren().addAll(badge, name, subtitle, animation);

        card.getChildren().add(box);
        card.setMaxSize(WIDTH, HEIGHT);

        StackPane root = new StackPane(card);
        root.setPadding(new Insets(16));
        root.setStyle("-fx-background-color: transparent;");
        Rectangle clip = new Rectangle(WIDTH, HEIGHT);
        clip.setArcWidth(RADIUS * 2);
        clip.setArcHeight(RADIUS * 2);
        card.setClip(clip);
        return root;
    }

    public void stopSplash() {
        if (secondaryStage != null) {
            secondaryStage.close();
            secondaryStage = null;
        }
        if (primaryStage != null) {
            primaryStage.close();
            primaryStage = null;
        }
        instance = null;
    }

    @Override
    public void handleStateChangeNotification(StateChangeNotification evt) {
        Log.debug(evt);
        if (evt.getType() == StateChangeNotification.Type.BEFORE_START) {
            this.primaryStage.hide();
        }
    }
}
