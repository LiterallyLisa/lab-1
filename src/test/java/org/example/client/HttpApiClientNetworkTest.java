package org.example.client;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.time.Duration;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class HttpApiClientNetworkTest {
    @Test void disconnectedServer() throws IOException {
        int port;
        try (ServerSocket socket = new ServerSocket(0)) { port = socket.getLocalPort(); }
        var api = new HttpApiClient("http://127.0.0.1:" + port, Duration.ofSeconds(2));
        var ex = assertThrows(ApiException.class, api::findAll);
        assertEquals(0, ex.status());
        assertEquals("CONNECTION", ex.code());
    }

    @Test void timeout() throws IOException {
        HttpServer stub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stub.createContext("/api/products", exchange -> {
            try { Thread.sleep(1000); }
            catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
            finally { exchange.close(); }
        });
        stub.start();
        try {
            var api = new HttpApiClient("http://127.0.0.1:" + stub.getAddress().getPort(), Duration.ofMillis(100));
            assertEquals("TIMEOUT", assertThrows(ApiException.class, api::findAll).code());
        } finally { stub.stop(0); }
    }

    @Test void invalidJsonResponse() throws IOException {
        HttpServer stub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stub.createContext("/api/products", exchange -> {
            byte[] body = "not-json".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (var out = exchange.getResponseBody()) { out.write(body); }
        });
        stub.start();
        try {
            var api = new HttpApiClient("http://127.0.0.1:" + stub.getAddress().getPort());
            assertEquals("BAD_RESPONSE", assertThrows(ApiException.class, api::findAll).code());
        } finally { stub.stop(0); }
    }
}
