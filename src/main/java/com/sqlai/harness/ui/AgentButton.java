package com.sqlai.harness.ui;

import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import org.kordamp.ikonli.javafx.FontIcon;

public final class AgentButton extends Button {
    private final FontIcon symbol = new FontIcon();

    public AgentButton() {
        fontProperty().addListener((obs, old, font) -> symbol.setIconSize((int) Math.round(font.getSize())));
        symbol.setIconSize((int) Math.round(getFont().getSize()));
        setGraphic(symbol);
        setTooltip(new Tooltip());
        accessibleTextProperty().bind(getTooltip().textProperty());
    }

    public AgentButton(String icon, String hint) {
        this();
        setIcon(icon);
        setHint(hint);
    }

    public void setIcon(String icon) {
        symbol.setIconLiteral(icon);
    }

    public String getIcon() {
        return symbol.getIconLiteral();
    }

    public void setHint(String hint) {
        getTooltip().setText(hint);
    }

    public String getHint() {
        return getTooltip().getText();
    }
}
