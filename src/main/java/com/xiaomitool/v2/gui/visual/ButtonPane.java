package com.xiaomitool.v2.gui.visual;

import com.xiaomitool.v2.gui.WindowManager;
import com.xiaomitool.v2.gui.theme.Theme;
import com.xiaomitool.v2.language.LRes;
import com.xiaomitool.v2.utility.NotNull;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class ButtonPane extends VBox {
    private double buttonHeight = 50;
    private StackPane contentPane;
    private List<CustomButton> buttons = new ArrayList<>();
    private IDClickReceiver idClickReceiver = new IDClickReceiver();

    public ButtonPane(String... text) {
        this(Arrays.asList(text), -1);
    }

    public ButtonPane(LRes... text) {
        List<String> stringList = new ArrayList<>(text.length);
        for (LRes t : text) {
            stringList.add(t.toString());
        }
        build(stringList);
    }

    public ButtonPane(Iterable<String> text, int buttonHeight) {
        this.buttonHeight = buttonHeight > 0 ? buttonHeight : this.buttonHeight;
        build(text);
    }

    private void build(Iterable<String> buttonText) {
        super.setAlignment(Pos.BOTTOM_CENTER);
        HBox buttonPane = new HBox();
        buttonPane.setPrefHeight(buttonHeight);
        buttonPane.setMinHeight(buttonHeight);
        contentPane = new StackPane();
        contentPane.setPrefHeight(5000);
        buildButtons(buttonPane, buttonText);
        super.getChildren().addAll(contentPane, buttonPane);
    }

    private void buildButtons(HBox buttonPane, Iterable<String> buttonText) {
        buttonPane.setSpacing(20);
        buttonPane.setAlignment(Pos.CENTER);
        double fontSize = buttonHeight / 3.333;
        for (String text : buttonText) {
            CustomButton button = new CustomButton(text);
            button.setPrefHeight(0.7 * buttonHeight);
            // Measure with the font and weight the button is rendered with
            // (Theme styles buttons with -fx-font-weight: 600 and horizontal
            // padding of 18px per side). Using the old system-font measurement
            // plus 30px was narrower than the padding alone, so long localized
            // labels (for example "How to enter fastboot mode?" in Russian)
            // were clipped with an ellipsis.
            javafx.scene.text.Font buttonFont = Theme.font(FontWeight.SEMI_BOLD, fontSize);
            Text measure = new Text(text == null ? "" : text);
            measure.setFont(buttonFont);
            double width = Math.max(3 * buttonHeight, measure.getLayoutBounds().getWidth() + 2 * 18 + 36);
            button.setPrefWidth(width);
            button.setMinWidth(Region.USE_PREF_SIZE);
            button.setFont(buttonFont);
            button.setText(text);
            buttonPane.getChildren().add(button);
            buttons.add(button);
            idClickReceiver.addNode(button);
        }
    }

    public List<CustomButton> getButtons() {
        return buttons;
    }

    public void setContentText(@NotNull LRes text) {
        setContentText(text.toString());
    }

    public void setContentText(String text) {
        Text t = new Text(text);
        t.setFill(Theme.TEXT);
        t.setFont(Font.font(16));
        t.setWrappingWidth(WindowManager.getContentWidth() - 150);
        t.setTextAlignment(TextAlignment.CENTER);
        setContent(t);
    }

    public int waitClick() throws InterruptedException {
        return idClickReceiver.waitClick();
    }

    public IDClickReceiver getIdClickReceiver() {
        return idClickReceiver;
    }

    public void setContent(Node content) {
        this.contentPane.getChildren().add(content);
        if (content != null) {
            Theme.applyToNode(content);
        }
    }
}
