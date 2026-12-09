package org.example.client;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.example.api.dto.*;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class HttpApiClient implements ApiClient {
    private static final String PRODUCTS = "/api/products";
    private final String baseUrl;
    private final HttpClient http;
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    public HttpApiClient(String baseUrl) {
        this(baseUrl, Duration.ofSeconds(60));
    }

    private final Duration timeout;
    public HttpApiClient(String baseUrl, Duration timeout) {
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        URI uri = URI.create(this.baseUrl);
        if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                || uri.getHost() == null || uri.getQuery() != null || uri.getFragment() != null) {
            throw new IllegalArgumentException("Адрес сервера должен иметь вид http://host:port");
        }
        this.timeout = timeout;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(timeout)
                .header("Accept", "application/json, application/problem+json, application/octet-stream");
    }

    private HttpResponse<byte[]> send(HttpRequest request) {
        try {
            var response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() < 200 || response.statusCode() >= 300) throw serverError(response);
            return response;
        } catch (HttpTimeoutException ex) {
            throw new ApiException(0, "TIMEOUT", "Сервер не ответил вовремя. Обновите каталог перед повтором изменения.");
        } catch (ConnectException ex) {
            throw new ApiException(0, "CONNECTION", "Не удалось подключиться к " + baseUrl + ". Проверьте запуск сервера.");
        } catch (IOException ex) {
            throw new ApiException(0, "NETWORK", "Ошибка сетевого обмена: " + ex.getMessage() + ". Проверьте соединение и обновите каталог.");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ApiException(0, "INTERRUPTED", "Запрос прерван. Проверьте состояние каталога перед повтором.");
        }
    }

    private ApiException serverError(HttpResponse<byte[]> response) {
        int status = response.statusCode();
        String code = "HTTP_" + status;
        String message = "Сервер вернул HTTP " + status;
        try {
            JsonNode root = json.readTree(response.body());
            if (root != null) {
                code = root.path("code").asText(code);
                message += ": " + root.path("detail").asText(root.path("title").asText("Ошибка запроса"));
                for (JsonNode error : root.path("errors")) message += "\n" + error.asText();
            }
        } catch (IOException ignored) { /* HTTP-статус остаётся доступен */ }
        return new ApiException(status, code, message);
    }

    private <T> T read(HttpResponse<byte[]> response, Class<T> type) {
        try { return json.readValue(response.body(), type); }
        catch (IOException ex) { throw new ApiException(response.statusCode(), "BAD_RESPONSE", "Некорректный JSON-ответ сервера"); }
    }

    private List<ProductDto> list(String path) {
        var response = send(request(path).GET().build());
        try { return json.readValue(response.body(), new TypeReference<List<ProductDto>>() {}); }
        catch (IOException ex) { throw new ApiException(response.statusCode(), "BAD_RESPONSE", "Некорректный список товаров от сервера"); }
    }

    private HttpRequest.BodyPublisher body(ProductDto product) {
        try { return HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(product)); }
        catch (JsonProcessingException ex) { throw new ApiException(0, "BAD_REQUEST", "Не удалось подготовить JSON товара"); }
    }

    private <T> T post(String path, Class<T> type) {
        return read(send(request(path).POST(HttpRequest.BodyPublishers.noBody()).build()), type);
    }

    private <T> T upload(String path, Path file, Class<T> type) {
        String boundary = "lab6-" + UUID.randomUUID();
        // ASCII-имя с исходным расширением: сервер определяет формат по расширению.
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String extension = dot < 0 ? "" : name.substring(dot).replaceAll("[^A-Za-z0-9.]", "");
        byte[] head = ("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"catalog"
                + extension + "\"\r\nContent-Type: application/octet-stream\r\n\r\n").getBytes(StandardCharsets.UTF_8);
        byte[] tail = ("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8);
        try {
            var publisher = HttpRequest.BodyPublishers.concat(HttpRequest.BodyPublishers.ofByteArray(head),
                    HttpRequest.BodyPublishers.ofFile(file), HttpRequest.BodyPublishers.ofByteArray(tail));
            return read(send(request(path).header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .POST(publisher).build()), type);
        } catch (IOException ex) {
            throw new ApiException(0, "FILE", "Не удалось открыть файл: " + ex.getMessage());
        }
    }

    @Override public List<ProductDto> findAll() { return list(PRODUCTS); }
    @Override public Optional<ProductDto> findByArticle(int article) {
        try { return Optional.of(read(send(request(PRODUCTS + "/" + article).GET().build()), ProductDto.class)); }
        catch (ApiException ex) {
            if (ex.status() == 404 && ex.code().equals("PRODUCT_NOT_FOUND")) return Optional.empty();
            throw ex;
        }
    }
    @Override public List<ProductDto> findInRange(int from, int to) { return list(PRODUCTS + "/range?from=" + from + "&to=" + to); }
    @Override public ProductDto create(ProductDto product) {
        return read(send(request(PRODUCTS).header("Content-Type", "application/json").POST(body(product)).build()), ProductDto.class);
    }
    @Override public ProductDto update(int article, ProductDto product) {
        return read(send(request(PRODUCTS + "/" + article).header("Content-Type", "application/json").PUT(body(product)).build()), ProductDto.class);
    }
    @Override public void delete(int article) { send(request(PRODUCTS + "/" + article).DELETE().build()); }
    @Override public TreeStatsDto stats() { return read(send(request(PRODUCTS + "/stats").GET().build()), TreeStatsDto.class); }
    @Override public TreeSnapshotDto tree(Integer article) {
        return read(send(request(PRODUCTS + "/tree" + (article == null ? "" : "?article=" + article)).GET().build()), TreeSnapshotDto.class);
    }
    @Override public CsvResultDto loadExample() { return post("/api/catalog/example", CsvResultDto.class); }
    @Override public CsvResultDto loadCsv(Path file) { return upload("/api/catalog/csv", file, CsvResultDto.class); }
    @Override public GenerateResultDto generate(int count) { return post("/api/catalog/generate?count=" + count, GenerateResultDto.class); }
    @Override public ImportResultDto importCatalog(Path file) { return upload("/api/import", file, ImportResultDto.class); }
    @Override public ExportResult exportCatalog(String format, int version) {
        if (!List.of("json", "bin").contains(format)) throw new IllegalArgumentException("Формат: json или bin");
        var response = send(request("/api/export?format=" + format + "&version=" + version)
                .POST(HttpRequest.BodyPublishers.noBody()).build());
        int count = response.headers().firstValue("X-Exported-Products").map(Integer::parseInt).orElse(-1);
        return new ExportResult(response.body(), count);
    }
}
