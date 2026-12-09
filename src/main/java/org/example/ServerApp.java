package org.example;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Самостоятельный HTTP-сервер: запускается без графического интерфейса. */
@SpringBootApplication
public class ServerApp {
    public static void main(String[] args) { SpringApplication.run(ServerApp.class, args); }
}
