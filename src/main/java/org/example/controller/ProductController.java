package org.example.controller;

import jakarta.validation.Valid;
import org.example.api.dto.ProductDto;
import org.example.api.dto.TreeStatsDto;
import org.example.api.mapper.ProductDtoMapper;
import org.example.model.Product;
import org.example.service.ProductService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    /** GET /api/products — список с необязательными фильтрами. */
    @GetMapping
    public List<ProductDto> findAll(
            @RequestParam(value = "article", required = false) Integer article,
            @RequestParam(value = "name", required = false) String name,
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "type", required = false) String type,
            @RequestParam(value = "minPrice", required = false) Double minPrice,
            @RequestParam(value = "maxPrice", required = false) Double maxPrice,
            @RequestParam(value = "minStock", required = false) Integer minStock,
            @RequestParam(value = "maxStock", required = false) Integer maxStock,
            @RequestParam(value = "minRating", required = false) Double minRating,
            @RequestParam(value = "maxRating", required = false) Double maxRating,
            @RequestParam(value = "minWarrantyMonths", required = false) Integer minWarrantyMonths,
            @RequestParam(value = "maxWarrantyMonths", required = false) Integer maxWarrantyMonths,
            @RequestParam(value = "discontinuedAfter", required = false) LocalDate discontinuedAfter,
            @RequestParam(value = "discontinuedBefore", required = false) LocalDate discontinuedBefore) {
        validateBounds(minPrice, maxPrice, "minPrice", "maxPrice");
        validateBounds(minStock, maxStock, "minStock", "maxStock");
        validateBounds(minRating, maxRating, "minRating", "maxRating");
        validateNonNegative(minPrice, "minPrice");
        validateNonNegative(maxPrice, "maxPrice");
        validateNonNegative(minStock, "minStock");
        validateNonNegative(maxStock, "maxStock");
        validateRating(minRating, "minRating");
        validateRating(maxRating, "maxRating");
        validateBounds(minWarrantyMonths, maxWarrantyMonths, "minWarrantyMonths", "maxWarrantyMonths");
        validateNonNegative(minWarrantyMonths, "minWarrantyMonths");
        validateNonNegative(maxWarrantyMonths, "maxWarrantyMonths");
        validateBounds(discontinuedAfter, discontinuedBefore, "discontinuedAfter", "discontinuedBefore");
        if (article != null && article <= 0) throw new IllegalArgumentException("article должен быть положительным");
        if (type != null && !type.isBlank()
                && !List.of("BASE", "WARRANTY", "DISCONTINUED").contains(type.trim().toUpperCase(java.util.Locale.ROOT))) {
            throw new IllegalArgumentException("type должен быть BASE, WARRANTY или DISCONTINUED");
        }
        return ProductDtoMapper.toDtos(productService.search(article, name, category, type,
                minPrice, maxPrice, minStock, maxStock, minRating, maxRating,
                minWarrantyMonths, maxWarrantyMonths, discontinuedAfter, discontinuedBefore));
    }

    /** GET /api/products/{article} — один товар по артикулу. */
    @GetMapping("/{article}")
    public ProductDto findByArticle(@PathVariable("article") int article) {
        validateArticle(article);
        return ProductDtoMapper.toDto(productService.requireByArticle(article));
    }

    /** POST /api/products — создание товара, 201 Created и Location. */
    @PostMapping
    public ResponseEntity<ProductDto> create(@Valid @RequestBody ProductDto request) {
        Product product = ProductDtoMapper.toProduct(request);
        productService.add(product);
        URI location = URI.create("/api/products/" + product.getArticle());
        return ResponseEntity.created(location).body(ProductDtoMapper.toDto(product));
    }

    /** PUT /api/products/{article} — изменение только существующих Editable-товаров. */
    @PutMapping("/{article}")
    public ProductDto update(@PathVariable("article") int article, @Valid @RequestBody ProductDto request) {
        validateArticle(article);
        Product replacement = ProductDtoMapper.toProduct(request);
        Product updated = productService.update(article, replacement);
        return ProductDtoMapper.toDto(updated);
    }

    /** DELETE /api/products/{article} — удаление. */
    @DeleteMapping("/{article}")
    public ResponseEntity<Void> delete(@PathVariable("article") int article) {
        validateArticle(article);
        productService.delete(article);
        return ResponseEntity.noContent().build();
    }

    /** GET /api/products/range?from=...&to=... — диапазонный скан B-дерева. */
    @GetMapping("/range")
    public List<ProductDto> findRange(@RequestParam("from") int from, @RequestParam("to") int to) {
        validateArticle(from);
        validateArticle(to);
        if (from > to) {
            throw new IllegalArgumentException("Параметр from не может быть больше to");
        }
        return ProductDtoMapper.toDtos(productService.findInRange(from, to));
    }

    /** GET /api/products/stats — статистика заполненности B-дерева. */
    @GetMapping("/stats")
    public TreeStatsDto stats() {
        return TreeStatsDto.from(productService.getStats());
    }

    private static <T extends Comparable<T>> void validateBounds(T min, T max, String minName, String maxName) {
        if (min != null && max != null && min.compareTo(max) > 0) {
            throw new IllegalArgumentException(minName + " не может быть больше " + maxName);
        }
    }

    private static void validateNonNegative(Number value, String name) {
        if (value != null && (!Double.isFinite(value.doubleValue()) || value.doubleValue() < 0)) {
            throw new IllegalArgumentException(name + " должен быть конечным неотрицательным числом");
        }
    }

    private static void validateArticle(int article) {
        if (article <= 0) throw new IllegalArgumentException("Артикул должен быть положительным числом");
    }

    private static void validateRating(Double value, String name) {
        if (value != null && (!Double.isFinite(value) || value < 0 || value > 5)) {
            throw new IllegalArgumentException(name + " должен находиться в диапазоне от 0 до 5");
        }
    }
}
