package org.example;

import javafx.application.Application;
import javafx.stage.Stage;
import org.example.gui.MainView;
import org.example.service.ProductService;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/** JavaFX-клиент и Spring Boot REST-сервер работают в одном процессе. */
public class Main extends Application {

    private ConfigurableApplicationContext spring;

    @Override
    public void init() {
        spring = new SpringApplicationBuilder(ServerApp.class)
                .run(getParameters().getRaw().toArray(String[]::new));
    }

    @Override
    public void start(Stage stage) {
        ProductService productService = spring.getBean(ProductService.class);
        MainView view = new MainView(stage, productService);
        view.show();
    }

    @Override
    public void stop() {
        if (spring != null) {
            spring.close();
        }
    }

    public static void main(String[] args) {
        Launcher.main(args);
    }
}
