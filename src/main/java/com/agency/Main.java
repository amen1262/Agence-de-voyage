package com.agency;

import com.agency.util.NavigationUtil;
import javafx.application.Application;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;

public class Main extends Application {

    @Override
    public void start(Stage stage) throws IOException {
        Parent login = NavigationUtil.load("/com/agency/view/auth/login.fxml");
        Scene scene = new Scene(login, 900, 600);
        stage.setTitle("Agence de Voyage");
        stage.setScene(scene);
        stage.setMinWidth(600);
        stage.setMinHeight(450);
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}