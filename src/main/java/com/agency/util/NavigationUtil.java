package com.agency.util;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.layout.StackPane;

import java.io.IOException;
import java.net.URL;
import java.util.Objects;
import java.util.function.Consumer;

public final class NavigationUtil {

    private NavigationUtil() {
    }

    public static Parent load(String resourcePath) throws IOException {
        URL resource = NavigationUtil.class.getResource(resourcePath);
        if (resource == null) {
            throw new IOException("Vue FXML introuvable : " + resourcePath);
        }
        return new FXMLLoader(resource).load();
    }

    public static <T> Parent load(
            String resourcePath,
            Class<T> controllerType,
            Consumer<T> configureController) throws IOException {
        Objects.requireNonNull(controllerType, "controllerType");
        Objects.requireNonNull(configureController, "configureController");

        URL resource = NavigationUtil.class.getResource(resourcePath);
        if (resource == null) {
            throw new IOException("Vue FXML introuvable : " + resourcePath);
        }

        FXMLLoader loader = new FXMLLoader(resource);
        Parent view = loader.load();
        configureController.accept(controllerType.cast(loader.getController()));
        return view;
    }

    public static void navigate(StackPane contentArea, String resourcePath) throws IOException {
        navigate(contentArea, resourcePath, Object.class, ignored -> { });
    }

    public static <T> void navigate(
            StackPane contentArea,
            String resourcePath,
            Class<T> controllerType,
            Consumer<T> configureController) throws IOException {
        Objects.requireNonNull(contentArea, "contentArea");
        Objects.requireNonNull(controllerType, "controllerType");
        Objects.requireNonNull(configureController, "configureController");

        Parent view = load(resourcePath, controllerType, configureController);
        contentArea.getChildren().setAll(view);
    }
}
