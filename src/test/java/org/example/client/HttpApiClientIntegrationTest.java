package org.example.client;

import org.example.ServerApp;
import org.example.api.dto.ProductDto;
import org.example.api.dto.TreeSnapshotDto;
import org.example.service.ProductService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Проверка через настоящий HTTP, а не только через MockMvc. */
@SpringBootTest(classes = ServerApp.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class HttpApiClientIntegrationTest {
    @LocalServerPort int port;
    @Autowired ProductService service;
    @TempDir Path temp;
    ApiClient api;

    @BeforeEach void setup() {
        service.replaceAll(List.of());
        api = new HttpApiClient("http://127.0.0.1:" + port);
    }

    private ProductDto warranty(int article, String name) {
        return new ProductDto("WARRANTY", article, name, "Техника", 199.0, 4, 12, null, 4.5, "Заметка");
    }

    @Test void crudAndServerErrors() {
        var original = warranty(101, "Ноутбук");
        assertEquals(original, api.create(original));
        assertEquals(List.of(original), api.findAll());
        assertEquals(original, api.findByArticle(101).orElseThrow());
        var duplicate = assertThrows(ApiException.class, () -> api.create(original));
        assertEquals(409, duplicate.status());
        assertEquals("DUPLICATE_ARTICLE", duplicate.code());
        var updated = warranty(102, "Планшет");
        assertEquals(updated, api.update(101, updated));
        assertTrue(api.findByArticle(101).isEmpty());
        api.delete(102);
        assertTrue(api.findAll().isEmpty());
        assertEquals(404, assertThrows(ApiException.class, () -> api.delete(102)).status());
    }

    @Test void datesRangeStatsAndTree() {
        for (int i = 1; i <= 20; i++) api.create(warranty(i, "Товар " + i));
        var retired = new ProductDto("DISCONTINUED", 50, "Снят", "Техника", 10.0, 0,
                null, LocalDate.of(2025, 1, 2), 0.0, "");
        assertEquals(retired, api.create(retired));
        assertEquals(List.of(5, 6, 7), api.findInRange(5, 7).stream().map(ProductDto::article).toList());
        assertEquals(21, api.stats().totalKeys());
        var snapshot = api.tree(7);
        assertEquals(21, snapshot.size());
        assertEquals(api.stats().height(), snapshot.height());
        List<Integer> keys = new ArrayList<>();
        collect(snapshot.root(), keys);
        assertEquals(api.findAll().stream().map(ProductDto::article).toList(), keys);
        assertTrue(snapshot.root().highlighted());
        assertFalse(api.tree(null).root().highlighted());
    }

    private void collect(TreeSnapshotDto.Node node, List<Integer> keys) {
        for (int i = 0; i < node.keyCount(); i++) {
            if (!node.leaf()) collect(node.child(i), keys);
            keys.add(node.key(i));
        }
        if (!node.leaf()) collect(node.child(node.keyCount()), keys);
    }

    @Test void importExportOverHttp() throws Exception {
        var original = warranty(11, "Ноутбук");
        api.create(original);
        for (String format : List.of("json", "bin")) {
            var exported = api.exportCatalog(format, 3);
            assertEquals(1, exported.productCount());
            Path file = temp.resolve("каталог." + format);
            Files.write(file, exported.content());
            api.delete(11);
            assertEquals(1, api.importCatalog(file).imported());
            assertEquals(List.of(original), api.findAll());
        }
        Path invalid = temp.resolve("invalid.json");
        Files.writeString(invalid, "not-json");
        assertThrows(ApiException.class, () -> api.importCatalog(invalid));
        assertEquals(List.of(original), api.findAll());
    }

    @Test void uploadCsv() throws Exception {
        Path csv = temp.resolve("товары.csv");
        Files.copy(java.util.Objects.requireNonNull(getClass().getResourceAsStream("/products.csv")), csv);
        var result = api.loadCsv(csv);
        assertTrue(result.imported() > 0);
        assertEquals(result.imported(), api.stats().totalKeys());
    }

    @Test void exampleAndGeneration() {
        assertTrue(api.loadExample().imported() > 0);
        int before = api.stats().totalKeys();
        assertEquals(before + 10, api.generate(10).total());
        assertEquals(before + 10, api.stats().totalKeys());
        assertEquals(400, assertThrows(ApiException.class, () -> api.generate(0)).status());
    }
}
