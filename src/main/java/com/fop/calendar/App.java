package com.fop.calendar;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;

public class App extends Application {
    private static Scene scene;
//setting up the first frontend screen and
//  preparing backend integration.
    @Override
    public void start(Stage stage) throws IOException {
        scene = new Scene(loadFXML("login"), 400, 350);
        stage.setTitle("Calendar and Scheduler App - Login");
        stage.setScene(scene);
        stage.show();
    }

    static void setRoot(String fxml) throws IOException {
        scene.setRoot(loadFXML(fxml));
    }

    private static Parent loadFXML(String fxml) throws IOException {
        return new FXMLLoader(App.class.getResource("/com/fop/calendar/" + fxml + ".fxml")).load();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
