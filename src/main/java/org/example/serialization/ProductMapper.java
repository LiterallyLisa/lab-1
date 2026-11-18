package org.example.serialization;

import org.example.model.DiscontinuedProduct;
import org.example.model.Product;
import org.example.model.WarrantyProduct;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Преобразование между моделью (Product и наследники) и плоскими записями файла. */
public final class ProductMapper {

    private ProductMapper() {
    }

    public static ProductRecord toRecord(Product p) {
        if (p instanceof DiscontinuedProduct dp) {
            LocalDate date = dp.getDiscontinuedDate();
            return new ProductRecord(ProductRecord.TYPE_DISCONTINUED, dp.getArticle(), dp.getName(),
                    dp.getCategory(), dp.getPrice(), dp.getStock(), null,
                    date == null ? null : date.toString(), dp.getRating(), dp.getNote());
        }
        if (p instanceof WarrantyProduct wp) {
            return new ProductRecord(ProductRecord.TYPE_WARRANTY, wp.getArticle(), wp.getName(),
                    wp.getCategory(), wp.getPrice(), wp.getStock(), wp.getWarrantyMonths(), null,
                    wp.getRating(), wp.getNote());
        }
        return new ProductRecord(ProductRecord.TYPE_BASE, p.getArticle(), p.getName(),
                p.getCategory(), p.getPrice(), p.getStock(), null, null, p.getRating(), p.getNote());
    }

    /**
     * Запись должна быть уже проверена CatalogValidator. Если запись старой версии ещё не мигрировали
     * (rating/note == null), недостающие поля получают те же значения по умолчанию, что и при миграции.
     */
    public static Product toProduct(ProductRecord r) {
        double rating = r.rating() == null ? Product.DEFAULT_RATING : r.rating();
        String note = r.note() == null ? Product.DEFAULT_NOTE : r.note();
        return switch (r.type()) {
            case ProductRecord.TYPE_WARRANTY -> new WarrantyProduct(r.article(), r.name(), r.category(),
                    r.price(), r.stock(), r.warrantyMonths(), rating, note);
            case ProductRecord.TYPE_DISCONTINUED -> new DiscontinuedProduct(r.article(), r.name(), r.category(),
                    r.price(), r.stock(), LocalDate.parse(r.discontinuedDate()), rating, note);
            case ProductRecord.TYPE_BASE -> new Product(r.article(), r.name(), r.category(),
                    r.price(), r.stock(), rating, note);
            default -> throw new IllegalArgumentException("Неизвестный тип: " + r.type());
        };
    }

    public static CatalogData toCatalog(List<Product> products) {
        List<ProductRecord> records = new ArrayList<>(products.size());
        for (Product p : products) {
            records.add(toRecord(p));
        }
        return CatalogData.current(records);
    }

    /** Данные должны быть уже проверены CatalogValidator. */
    public static List<Product> toProducts(CatalogData data) {
        List<Product> result = new ArrayList<>(data.products().size());
        for (ProductRecord r : data.products()) {
            result.add(toProduct(r));
        }
        return result;
    }
}
