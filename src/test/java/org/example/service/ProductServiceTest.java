package org.example.service;

import org.example.exception.DuplicateProductException;
import org.example.exception.NotEditableProductException;
import org.example.exception.ProductNotFoundException;
import org.example.exception.ProductValidationException;
import org.example.model.DiscontinuedProduct;
import org.example.model.Product;
import org.example.model.WarrantyProduct;
import org.example.structure.SynchronizedBTreeStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ProductServiceTest {

    private ProductService service;

    @BeforeEach
    void setUp() {
        service = new ProductService(new SynchronizedBTreeStore<>(Product::getArticle));
    }

    @Test
    void addAndFindProduct() {
        Product product = new Product(10, "Стол", "Мебель", 1200, 5);

        service.add(product);

        assertEquals(product, service.findByArticle(10));
        assertEquals(1, service.size());
    }

    @Test
    void findAllIsSortedByArticleAndRangeIsInclusive() {
        service.add(new Product(30, "Третий", "Тест", 30, 1));
        service.add(new Product(10, "Первый", "Тест", 10, 1));
        service.add(new Product(20, "Второй", "Тест", 20, 1));

        assertEquals(List.of(10, 20, 30), service.findAll().stream().map(Product::getArticle).toList());
        assertEquals(List.of(20, 30), service.findInRange(20, 30).stream().map(Product::getArticle).toList());
    }

    @Test
    void duplicateArticleProducesConflictException() {
        service.add(new Product(10, "Первый", "Тест", 10, 1));

        assertThrows(DuplicateProductException.class,
                () -> service.add(new Product(10, "Дубликат", "Тест", 20, 1)));
        assertEquals(1, service.size());
    }

    @Test
    void onlyEditableProductCanBeUpdated() {
        service.add(new Product(10, "Обычный", "Тест", 10, 1));

        assertThrows(NotEditableProductException.class,
                () -> service.update(10, new WarrantyProduct(10, "Изменённый", "Тест", 20, 2, 12)));
        assertEquals("Обычный", service.findByArticle(10).getName());
    }

    @Test
    void editableProductCanChangeItsArticleAtomically() {
        service.add(new WarrantyProduct(10, "Ноутбук", "Техника", 1000, 2, 24));
        WarrantyProduct replacement = new WarrantyProduct(11, "Ноутбук новый", "Техника", 1100, 3, 36);

        service.update(10, replacement);

        assertNull(service.findByArticle(10));
        assertEquals(replacement, service.findByArticle(11));
    }

    @Test
    void updateToExistingArticleDoesNotChangeCatalog() {
        service.add(new WarrantyProduct(10, "Ноутбук", "Техника", 1000, 2, 24));
        service.add(new Product(20, "Стол", "Мебель", 300, 1));

        assertThrows(DuplicateProductException.class,
                () -> service.update(10, new WarrantyProduct(20, "Другой", "Техника", 100, 1, 12)));
        assertEquals("Ноутбук", service.findByArticle(10).getName());
        assertEquals("Стол", service.findByArticle(20).getName());
    }

    @Test
    void deleteMissingProductReportsNotFound() {
        assertThrows(ProductNotFoundException.class, () -> service.delete(404));
    }

    @Test
    void replaceAllIsAtomicWhenDuplicateExists() {
        service.add(new Product(1, "Старый", "Тест", 10, 1));

        assertThrows(DuplicateProductException.class, () -> service.replaceAll(List.of(
                new Product(2, "Новый 1", "Тест", 10, 1),
                new Product(2, "Новый 2", "Тест", 10, 1))));

        assertEquals(1, service.size());
        assertNotNull(service.findByArticle(1));
    }

    @Test
    void rejectsInvalidProduct() {
        Product invalid = new Product(-1, "", "", -1, -5, 8, "x".repeat(501));

        assertThrows(ProductValidationException.class, () -> service.add(invalid));
        assertEquals(0, service.size());
    }

    @Test
    void searchFiltersByTypeCategoryAndPrice() {
        service.add(new Product(1, "Стол", "Мебель", 100, 2));
        service.add(new WarrantyProduct(2, "Ноутбук", "Электроника", 1000, 3, 24));
        service.add(new DiscontinuedProduct(3, "Плеер", "Электроника", 50, 0, LocalDate.of(2024, 1, 1)));

        List<Product> result = service.search(null, "", "Электроника", "WARRANTY",
                500.0, null, null, null, null, null, null, null, null, null);

        assertEquals(List.of(2), result.stream().map(Product::getArticle).toList());
    }

    @Test
    void changeListenerReceivesMutationsAndCanUnsubscribe() throws Exception {
        AtomicInteger notifications = new AtomicInteger();
        AutoCloseable subscription = service.addChangeListener(event -> notifications.incrementAndGet());

        service.add(new Product(1, "Один", "Тест", 10, 1));
        service.delete(1);
        subscription.close();
        service.add(new Product(2, "Два", "Тест", 10, 1));

        assertEquals(2, notifications.get());
    }

    @Test
    void treeSnapshotIsIndependentFromLaterChanges() {
        service.add(new Product(1, "Один", "Тест", 10, 1));
        var snapshot = service.snapshotTree();

        service.add(new Product(2, "Два", "Тест", 10, 1));

        assertEquals(1, snapshot.size());
        assertEquals(2, service.size());
    }
}
