package org.example.service;

import org.example.exception.DuplicateProductException;
import org.example.exception.NotEditableProductException;
import org.example.exception.ProductNotFoundException;
import org.example.exception.ProductValidationException;
import org.example.model.DiscontinuedProduct;
import org.example.model.Editable;
import org.example.model.Product;
import org.example.model.WarrantyProduct;
import org.example.structure.BTreeNode;
import org.example.structure.BTreeStore;
import org.example.structure.SynchronizedBTreeStore;
import org.example.structure.TreeStats;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Бизнес-операции каталога. Контроллеры обращаются к данным только через этот сервис. */
@Service
public class ProductService {

    private static final Logger LOGGER = Logger.getLogger(ProductService.class.getName());

    private final SynchronizedBTreeStore<Integer, Product> store;
    private final CopyOnWriteArrayList<Consumer<ProductsChangedEvent>> listeners = new CopyOnWriteArrayList<>();
    private long revision;

    public ProductService(SynchronizedBTreeStore<Integer, Product> store) {
        this.store = store;
    }

    public List<Product> findAll() {
        List<Product> result = new ArrayList<>(store.size());
        store.forEach(result::add);
        return List.copyOf(result);
    }

    /** Возвращает null, если товар не найден. */
    public Product findByArticle(int article) {
        return store.findByKey(article);
    }

    public Product requireByArticle(int article) {
        Product product = findByArticle(article);
        if (product == null) {
            throw new ProductNotFoundException(article);
        }
        return product;
    }

    public List<Product> findInRange(int from, int to) {
        if (from > to) {
            throw new IllegalArgumentException("Параметр from не может быть больше to");
        }
        List<Product> result = new ArrayList<>();
        store.forEachInRange(from, to, result::add);
        return List.copyOf(result);
    }

    /** Фильтрация списка по необязательным параметрам REST API. */
    public List<Product> search(Integer article, String name, String category, String type,
                                Double minPrice, Double maxPrice,
                                Integer minStock, Integer maxStock,
                                Double minRating, Double maxRating,
                                Integer minWarrantyMonths, Integer maxWarrantyMonths,
                                LocalDate discontinuedAfter, LocalDate discontinuedBefore) {
        String nameFilter = normalize(name);
        String categoryFilter = normalize(category);
        String typeFilter = normalize(type);
        return findAll().stream()
                .filter(p -> article == null || p.getArticle() == article)
                .filter(p -> nameFilter == null || p.getName().toLowerCase(Locale.ROOT).contains(nameFilter))
                .filter(p -> categoryFilter == null || p.getCategory().toLowerCase(Locale.ROOT).contains(categoryFilter))
                .filter(p -> typeFilter == null || typeOf(p).equalsIgnoreCase(typeFilter))
                .filter(p -> minPrice == null || p.getPrice() >= minPrice)
                .filter(p -> maxPrice == null || p.getPrice() <= maxPrice)
                .filter(p -> minStock == null || p.getStock() >= minStock)
                .filter(p -> maxStock == null || p.getStock() <= maxStock)
                .filter(p -> minRating == null || p.getRating() >= minRating)
                .filter(p -> maxRating == null || p.getRating() <= maxRating)
                .filter(p -> minWarrantyMonths == null || (p instanceof WarrantyProduct wp
                        && wp.getWarrantyMonths() >= minWarrantyMonths))
                .filter(p -> maxWarrantyMonths == null || (p instanceof WarrantyProduct wp
                        && wp.getWarrantyMonths() <= maxWarrantyMonths))
                .filter(p -> discontinuedAfter == null || (p instanceof DiscontinuedProduct dp
                        && !dp.getDiscontinuedDate().isBefore(discontinuedAfter)))
                .filter(p -> discontinuedBefore == null || (p instanceof DiscontinuedProduct dp
                        && !dp.getDiscontinuedDate().isAfter(discontinuedBefore)))
                .toList();
    }

    public void add(Product product) {
        validate(product);
        try {
            store.add(product);
        } catch (IllegalArgumentException duplicate) {
            throw new DuplicateProductException(product.getArticle());
        }
        publish("created", 1);
    }

    /** Обновление разрешено только тогда, когда исходная и новая модели реализуют Editable. */
    public Product update(int currentArticle, Product replacement) {
        validate(replacement);
        try {
            Product previous = store.replaceByKey(currentArticle, replacement,
                    p -> p instanceof Editable && replacement instanceof Editable);
            if (previous == null) {
                throw new ProductNotFoundException(currentArticle);
            }
            publish("updated", 1);
            return replacement;
        } catch (UnsupportedOperationException notEditable) {
            throw new NotEditableProductException(currentArticle);
        } catch (IllegalArgumentException duplicate) {
            throw new DuplicateProductException(replacement.getArticle());
        }
    }

    public void delete(int article) {
        if (!store.removeByKey(article)) {
            throw new ProductNotFoundException(article);
        }
        publish("deleted", 1);
    }

    /** Заменяет весь каталог подготовленным деревом (CSV/JSON/BIN import, генерация). */
    public void replaceTree(BTreeStore<Integer, Product> replacement) {
        store.replaceWith(replacement);
        publish("replaced", replacement.size());
    }

    /** Атомарно заменяет каталог коллекцией. При ошибке исходное дерево остаётся без изменений. */
    public void replaceAll(List<Product> products) {
        for (Product product : products) {
            validate(product);
        }
        try {
            store.replaceAll(products);
        } catch (IllegalArgumentException duplicate) {
            throw new DuplicateProductException(duplicate.getMessage());
        }
        publish("replaced", products.size());
    }

    /** Генерация на сервере без потери параллельных изменений каталога. */
    public int generate(int count) {
        if (count < 1 || count > 500_000) throw new IllegalArgumentException("Количество: от 1 до 500000");
        int total = store.transformAtomically(tree -> {
            var generator = new org.example.structure.DataGenerator(System.nanoTime());
            int[] max = {org.example.structure.DataGenerator.DEFAULT_FIRST_ARTICLE - 1};
            tree.forEach(p -> max[0] = Math.max(max[0], p.getArticle()));
            if ((long) max[0] + count > Integer.MAX_VALUE) throw new IllegalArgumentException("Недостаточно свободных артикулов");
            for (int article : generator.shuffledArticles(count, max[0] + 1)) {
                tree.add(generator.createProduct(article));
            }
        });
        publish("generated", count);
        return total;
    }

    public int size() {
        return store.size();
    }

    public TreeStats getStats() {
        return store.getStats();
    }

    public String validateStructure() {
        return store.validateStructure();
    }

    /** Отдельный снимок узлов дерева для окна визуализации; изменения снимка не влияют на каталог. */
    public BTreeStore<Integer, Product> snapshotTree() {
        return store.snapshotTree();
    }

    /** Поиск и подсветка пути на одном и том же снимке дерева. */
    public TreeSearchResult findWithPath(int article) {
        BTreeStore<Integer, Product> snapshot = snapshotTree();
        Set<BTreeNode<Integer, Product>> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        Product found = snapshot.findByKey(article, visited::add);
        return new TreeSearchResult(found, snapshot, Collections.unmodifiableSet(visited));
    }

    /** Подписка на изменения. Возвращённый объект позволяет снять подписку при закрытии GUI. */
    public AutoCloseable addChangeListener(Consumer<ProductsChangedEvent> listener) {
        listeners.add(listener);
        return () -> listeners.remove(listener);
    }

    private void publish(String operation, int affected) {
        ProductsChangedEvent event;
        synchronized (this) {
            event = new ProductsChangedEvent(++revision, operation, affected, store.size());
        }
        for (Consumer<ProductsChangedEvent> listener : listeners) {
            try {
                listener.accept(event);
            } catch (RuntimeException error) {
                LOGGER.log(Level.WARNING, "Не удалось уведомить слушателя об изменении каталога", error);
            }
        }
    }

    private static void validate(Product product) {
        if (product == null) {
            throw new ProductValidationException(List.of("Товар не может быть null"));
        }
        List<String> errors = new ArrayList<>();
        if (product.getArticle() <= 0) errors.add("Артикул должен быть положительным числом");
        if (product.getName() == null || product.getName().isBlank()) errors.add("Название не может быть пустым");
        if (product.getCategory() == null || product.getCategory().isBlank()) errors.add("Категория не может быть пустой");
        if (!Double.isFinite(product.getPrice()) || product.getPrice() < 0) errors.add("Цена должна быть неотрицательной");
        if (product.getStock() < 0) errors.add("Остаток не может быть отрицательным");
        if (!Double.isFinite(product.getRating()) || product.getRating() < Product.MIN_RATING
                || product.getRating() > Product.MAX_RATING) errors.add("Рейтинг должен быть числом от 0 до 5");
        if (product.getNote() == null || product.getNote().length() > Product.MAX_NOTE_LENGTH) {
            errors.add("Заметка не может быть длиннее " + Product.MAX_NOTE_LENGTH + " символов");
        }
        if (product instanceof WarrantyProduct warranty && warranty.getWarrantyMonths() < 0) {
            errors.add("Срок гарантии не может быть отрицательным");
        }
        if (product instanceof DiscontinuedProduct discontinued && discontinued.getDiscontinuedDate() == null) {
            errors.add("Не указана дата снятия с продажи");
        }
        if (!errors.isEmpty()) throw new ProductValidationException(errors);
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim().toLowerCase(Locale.ROOT);
    }

    private static String typeOf(Product product) {
        if (product instanceof WarrantyProduct) return "WARRANTY";
        if (product instanceof DiscontinuedProduct) return "DISCONTINUED";
        return "BASE";
    }

    public record ProductsChangedEvent(long revision, String operation, int affected, int total) { }

    public record TreeSearchResult(Product product,
                                   BTreeStore<Integer, Product> tree,
                                   Set<BTreeNode<Integer, Product>> visited) { }
}
