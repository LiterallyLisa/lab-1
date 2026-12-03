package org.example.controller;

import org.example.ServerApp;
import org.example.model.Product;
import org.example.model.WarrantyProduct;
import org.example.service.ProductService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(classes = ServerApp.class)
@AutoConfigureMockMvc
class ProductApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductService productService;

    @BeforeEach
    void clearCatalog() {
        productService.replaceAll(List.of());
    }

    @Test
    void postCreatesProductAndReturns201WithLocation() throws Exception {
        mockMvc.perform(post("/api/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"BASE","article":101,"name":"Стол","category":"Мебель","price":1200,"stock":4}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/products/101"))
                .andExpect(jsonPath("$.article").value(101))
                .andExpect(jsonPath("$.rating").value(0.0))
                .andExpect(jsonPath("$.note").value(""));
    }

    @Test
    void getAllSupportsFieldFilters() throws Exception {
        productService.add(new Product(1, "Стол", "Мебель", 100, 2));
        productService.add(new WarrantyProduct(2, "Ноутбук", "Электроника", 1000, 3, 24));

        mockMvc.perform(get("/api/products").param("category", "электроника").param("minPrice", "500"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].article").value(2));
    }

    @Test
    void getByArticleReturns404WhenMissing() throws Exception {
        mockMvc.perform(get("/api/products/404"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
    }

    @Test
    void duplicateArticleReturns409ProblemDetail() throws Exception {
        productService.add(new Product(10, "Стол", "Мебель", 100, 2));

        mockMvc.perform(post("/api/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"BASE","article":10,"name":"Другой стол","category":"Мебель","price":200,"stock":1}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.code").value("DUPLICATE_ARTICLE"));
    }

    @Test
    void putRejectsNonEditableProductWith422() throws Exception {
        productService.add(new Product(10, "Стол", "Мебель", 100, 2));

        mockMvc.perform(put("/api/products/10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"WARRANTY","article":10,"name":"Стол","category":"Мебель","price":100,"stock":2,"warrantyMonths":12}
                                """))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("NOT_EDITABLE"));
    }

    @Test
    void putUpdatesEditableProduct() throws Exception {
        productService.add(new WarrantyProduct(10, "Ноутбук", "Техника", 1000, 2, 12));

        mockMvc.perform(put("/api/products/10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"WARRANTY","article":11,"name":"Новый ноутбук","category":"Техника","price":1200,"stock":4,"warrantyMonths":24}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.article").value(11))
                .andExpect(jsonPath("$.warrantyMonths").value(24));
    }

    @Test
    void invalidRequestReturns400ProblemDetail() throws Exception {
        mockMvc.perform(post("/api/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"BASE","article":0,"name":"","category":"","price":-1,"stock":-2}
                                """))
                .andDo(org.springframework.test.web.servlet.result.MockMvcResultHandlers.print())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void deleteReturns204() throws Exception {
        productService.add(new Product(10, "Стол", "Мебель", 100, 2));

        mockMvc.perform(delete("/api/products/10"))
                .andExpect(status().isNoContent());
    }

    @Test
    void rangeEndpointReturnsInclusiveRangeAndStats() throws Exception {
        productService.replaceAll(List.of(
                new Product(10, "A", "Тест", 10, 1),
                new Product(20, "B", "Тест", 20, 1),
                new Product(30, "C", "Тест", 30, 1)));

        mockMvc.perform(get("/api/products/range").param("from", "20").param("to", "30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].article").value(20));

        mockMvc.perform(get("/api/products/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalKeys").value(3))
                .andExpect(jsonPath("$.totalNodes").isNumber());
    }

    @Test
    void exportAndImportJsonRoundTrip() throws Exception {
        productService.add(new Product(55, "Кресло", "Мебель", 500, 7));

        byte[] exported = mockMvc.perform(post("/api/export").param("format", "json").param("version", "3"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().string("Content-Disposition", containsString("catalog-v3.json")))
                .andReturn().getResponse().getContentAsByteArray();

        productService.replaceAll(List.of());
        MockMultipartFile file = new MockMultipartFile("file", "catalog.json", "application/json", exported);
        mockMvc.perform(multipart("/api/import").file(file))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imported").value(1))
                .andExpect(jsonPath("$.sourceVersion").value(3));

        mockMvc.perform(get("/api/products/55"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Кресло"));
    }


    @Test
    void binaryExportAndImportRoundTrip() throws Exception {
        productService.add(new WarrantyProduct(88, "Телефон", "Электроника", 25000, 5, 24));

        byte[] exported = mockMvc.perform(post("/api/export").param("format", "bin").param("version", "3"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_OCTET_STREAM))
                .andReturn().getResponse().getContentAsByteArray();

        productService.replaceAll(List.of());
        MockMultipartFile file = new MockMultipartFile("file", "catalog.bin", "application/octet-stream", exported);
        mockMvc.perform(multipart("/api/import").file(file))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imported").value(1));

        mockMvc.perform(get("/api/products/88"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("WARRANTY"))
                .andExpect(jsonPath("$.warrantyMonths").value(24));
    }

    @Test
    void duplicateKeysInImportedFileReturn409WithoutReplacingCurrentCatalog() throws Exception {
        productService.add(new Product(1, "Существующий", "Тест", 10, 1));
        String duplicateCatalog = """
                {"schema_version":3,"products":[
                  {"type":"BASE","article":2,"name":"Первый","category":"Тест","price":10,"stock":1,"rating":0,"note":""},
                  {"type":"BASE","article":2,"name":"Второй","category":"Тест","price":20,"stock":1,"rating":0,"note":""}
                ]}
                """;
        MockMultipartFile file = new MockMultipartFile("file", "duplicates.json", "application/json",
                duplicateCatalog.getBytes(java.nio.charset.StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/import").file(file))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_ARTICLE"));

        mockMvc.perform(get("/api/products/1")).andExpect(status().isOk());
        mockMvc.perform(get("/api/products/2")).andExpect(status().isNotFound());
    }

    @Test
    void importMigratesOldVersionToCurrent() throws Exception {
        String oldCatalog = """
                {"schema_version":1,"products":[{"type":"BASE","article":77,"name":"Старый товар","category":"Тест","price":10,"stock":1}]}
                """;
        MockMultipartFile file = new MockMultipartFile("file", "catalog-v1.json", "application/json",
                oldCatalog.getBytes(java.nio.charset.StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/import").file(file))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sourceVersion").value(1))
                .andExpect(jsonPath("$.currentVersion").value(3))
                .andExpect(jsonPath("$.migration").value("v1 → v2 → v3"));

        mockMvc.perform(get("/api/products/77"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rating").value(0.0))
                .andExpect(jsonPath("$.note").value(""));
    }

    @Test
    void futureSchemaReturns422AndDoesNotChangeCatalog() throws Exception {
        productService.add(new Product(1, "Оставить", "Тест", 10, 1));
        String future = "{\"schema_version\":99,\"products\":[]}";
        MockMultipartFile file = new MockMultipartFile("file", "future.json", "application/json",
                future.getBytes(java.nio.charset.StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/import").file(file))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errorCode").value("VERSION_TOO_NEW"));

        mockMvc.perform(get("/api/products/1")).andExpect(status().isOk());
    }
}
