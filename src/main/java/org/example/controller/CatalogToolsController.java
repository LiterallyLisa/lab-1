package org.example.controller;

import org.example.api.dto.CsvResultDto;
import org.example.api.dto.GenerateResultDto;
import org.example.api.mapper.ProductDtoMapper;
import org.example.exception.ProductValidationException;
import org.example.io.CsvLoader;
import org.example.io.CsvLoadResult;
import org.example.model.Product;
import org.example.service.ProductService;
import org.example.structure.BTreeStore;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;

/** Дополнительные операции из предыдущих лабораторных теперь выполняются на сервере. */
@RestController
@RequestMapping("/api/catalog")
public class CatalogToolsController {
    private final ProductService service;
    private final CsvLoader csv = new CsvLoader();

    public CatalogToolsController(ProductService service) { this.service = service; }

    @PostMapping("/example")
    public CsvResultDto example() throws IOException {
        return replaceFromCsv(csv.loadFromResource("/products.csv"));
    }

    @PostMapping(value = "/csv", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CsvResultDto uploadCsv(@RequestParam("file") MultipartFile file) throws IOException {
        if (file.isEmpty()) throw new IllegalArgumentException("Выберите непустой CSV-файл");
        Path temp = Files.createTempFile("lab6-upload-", ".csv");
        try {
            file.transferTo(temp);
            return replaceFromCsv(csv.load(temp));
        } finally { Files.deleteIfExists(temp); }
    }

    private CsvResultDto replaceFromCsv(CsvLoadResult result) {
        var tree = new BTreeStore<Integer, Product>(Product::getArticle);
        var errors = new ArrayList<>(result.getErrors());
        for (Product p : result.getProducts()) {
            try { tree.add(ProductDtoMapper.toProduct(ProductDtoMapper.toDto(p))); }
            catch (ProductValidationException ex) { errors.add("Артикул " + p.getArticle() + ": " + String.join("; ", ex.getErrors())); }
            catch (IllegalArgumentException ex) { errors.add("Повтор артикула " + p.getArticle()); }
        }
        if (tree.size() == 0 && !errors.isEmpty()) throw new ProductValidationException(errors);
        service.replaceTree(tree);
        return new CsvResultDto(tree.size(), errors);
    }

    @PostMapping("/generate")
    public GenerateResultDto generate(@RequestParam("count") int count) {
        return new GenerateResultDto(count, service.generate(count));
    }
}
