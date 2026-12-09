package org.example.serialization;

import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * Общие данные для тестов: эталонные каталоги трёх версий формата и доступ к файлам-фикстурам.
 * Те же три товара лежат в fixtures/catalog-v1.*, catalog-v2.* и catalog-v3.* (json и bin).
 */
public final class TestData {

    private TestData() {
    }

    /** Версия 1: базовые поля, rating и note отсутствуют (null). */
    public static CatalogData sampleV1() {
        return new CatalogData(1, List.of(
                new ProductRecord("BASE", 1001, "Стол письменный", "Мебель", 8999.0, 12, null, null, null, null),
                new ProductRecord("WARRANTY", 1002, "Ноутбук", "Электроника", 79999.99, 15, 24, null, null, null),
                new ProductRecord("DISCONTINUED", 1003, "Плеер", "Электроника", 2999.0, 0, null, "2024-06-01",
                        null, null)));
    }

    /** Версия 2: + рейтинг. */
    public static CatalogData sampleV2() {
        return new CatalogData(2, List.of(
                new ProductRecord("BASE", 1001, "Стол письменный", "Мебель", 8999.0, 12, null, null, 4.5, null),
                new ProductRecord("WARRANTY", 1002, "Ноутбук", "Электроника", 79999.99, 15, 24, null, 4.8, null),
                new ProductRecord("DISCONTINUED", 1003, "Плеер", "Электроника", 2999.0, 0, null, "2024-06-01",
                        3.0, null)));
    }

    /** Версия 3 (текущая): + заметка. Заметка у второго товара намеренно пустая. */
    public static CatalogData sample() {
        return CatalogData.current(List.of(
                new ProductRecord("BASE", 1001, "Стол письменный", "Мебель", 8999.0, 12, null, null,
                        4.5, "Хит продаж"),
                new ProductRecord("WARRANTY", 1002, "Ноутбук", "Электроника", 79999.99, 15, 24, null,
                        4.8, ""),
                new ProductRecord("DISCONTINUED", 1003, "Плеер", "Электроника", 2999.0, 0, null, "2024-06-01",
                        3.0, "Заменён новой моделью")));
    }

    /** Корректная запись текущей версии: тесты портят в ней одно поле и проверяют, что ошибка именно из-за него. */
    public static ProductRecord v3Record(String type, Integer article, String name, String category, Double price,
                                         Integer stock, Integer warrantyMonths, String discontinuedDate) {
        return new ProductRecord(type, article, name, category, price, stock,
                warrantyMonths, discontinuedDate, 4.0, "заметка");
    }

    public static Path fixture(String name) {
        try {
            return Path.of(TestData.class.getResource("/fixtures/" + name).toURI());
        } catch (URISyntaxException | NullPointerException e) {
            throw new IllegalStateException("Нет фикстуры " + name, e);
        }
    }

    /** Оба формата — для параметризованных тестов. */
    public static Stream<Serializer<CatalogData>> serializers() {
        return Serializers.all().stream();
    }
}
