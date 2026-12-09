package org.example;

import javafx.application.Application;
import javafx.stage.Stage;
import org.example.client.HttpApiClient;
import org.example.gui.MainView;

/** Отдельное JavaFX-приложение. Не запускает Spring и не обращается к хранилищу. */
public class Main extends Application {
    @Override
    public void start(Stage stage) {
        String url = getParameters().getNamed().getOrDefault("url", "http://127.0.0.1:8080");
        new MainView(stage, new HttpApiClient(url)).show();
    }

    public static void main(String[] args) { Launcher.main(args); }
}
