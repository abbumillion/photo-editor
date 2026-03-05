package com.photoeditor;

// App launches FXML-based UI

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.layout.Pane;
import javafx.stage.Stage;

public class App extends Application {
@Override
public void start(Stage stage) throws Exception {

    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/photoeditor/main_layout.fxml"));
    Pane root = loader.load();

    Scene scene = new Scene(root, 1200, 800);

    stage.setTitle("Raw Photo Editor");
    stage.setScene(scene);
    stage.show();
}

    public static void main(String[] args) {
        launch();
    }
}