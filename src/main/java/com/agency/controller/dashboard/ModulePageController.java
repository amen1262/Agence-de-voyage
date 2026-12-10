package com.agency.controller.dashboard;

import javafx.fxml.FXML;
import javafx.scene.control.Label;

public class ModulePageController {

    @FXML
    private Label titleLabel;

    @FXML
    private Label descriptionLabel;

    public void setContent(String title, String description) {
        titleLabel.setText(title);
        descriptionLabel.setText(description);
    }
}
