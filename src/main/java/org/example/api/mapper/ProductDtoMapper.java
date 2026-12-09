package org.example.api.mapper;

import org.example.api.dto.ProductDto;
import org.example.exception.ProductValidationException;
import org.example.model.DiscontinuedProduct;
import org.example.model.Product;
import org.example.model.WarrantyProduct;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class ProductDtoMapper {

    private ProductDtoMapper() {
    }

    public static ProductDto toDto(Product product) {
        String type;
        Integer warrantyMonths = null;
        LocalDate discontinuedDate = null;
        if (product instanceof WarrantyProduct warranty) {
            type = "WARRANTY";
            warrantyMonths = warranty.getWarrantyMonths();
        } else if (product instanceof DiscontinuedProduct discontinued) {
            type = "DISCONTINUED";
            discontinuedDate = discontinued.getDiscontinuedDate();
        } else {
            type = "BASE";
        }
        return new ProductDto(type, product.getArticle(), product.getName(), product.getCategory(),
                product.getPrice(), product.getStock(), warrantyMonths, discontinuedDate,
                product.getRating(), product.getNote());
    }

    public static List<ProductDto> toDtos(List<Product> products) {
        return products.stream().map(ProductDtoMapper::toDto).toList();
    }

    public static Product toProduct(ProductDto dto) {
        List<String> errors = new ArrayList<>();
        if (dto.type() == null) {
            errors.add("Не указан тип товара");
        }
        if (dto.article() == null || dto.article() <= 0) {
            errors.add("Артикул должен быть положительным числом");
        }
        if (dto.name() == null || dto.name().isBlank()) {
            errors.add("Название не может быть пустым");
        }
        if (dto.category() == null || dto.category().isBlank()) {
            errors.add("Категория не может быть пустой");
        }
        if (dto.price() == null || !Double.isFinite(dto.price()) || dto.price() < 0) {
            errors.add("Цена должна быть неотрицательным конечным числом");
        }
        if (dto.stock() == null || dto.stock() < 0) {
            errors.add("Остаток не может быть отрицательным");
        }
        double rating = dto.rating() == null ? Product.DEFAULT_RATING : dto.rating();
        String note = dto.note() == null ? Product.DEFAULT_NOTE : dto.note();
        if (!Double.isFinite(rating) || rating < Product.MIN_RATING || rating > Product.MAX_RATING) {
            errors.add("Рейтинг должен быть числом от 0 до 5");
        }
        if (note.length() > Product.MAX_NOTE_LENGTH) {
            errors.add("Заметка не может быть длиннее " + Product.MAX_NOTE_LENGTH + " символов");
        }

        if (dto.type() != null) {
            switch (dto.type()) {
                case "BASE" -> {
                    if (dto.warrantyMonths() != null || dto.discontinuedDate() != null) {
                        errors.add("Для BASE нельзя указывать гарантию или дату снятия с продажи");
                    }
                }
                case "WARRANTY" -> {
                    if (dto.warrantyMonths() == null || dto.warrantyMonths() < 0) {
                        errors.add("Для WARRANTY требуется неотрицательный warrantyMonths");
                    }
                    if (dto.discontinuedDate() != null) {
                        errors.add("Для WARRANTY нельзя указывать discontinuedDate");
                    }
                }
                case "DISCONTINUED" -> {
                    if (dto.discontinuedDate() == null) {
                        errors.add("Для DISCONTINUED требуется discontinuedDate");
                    }
                    if (dto.warrantyMonths() != null) {
                        errors.add("Для DISCONTINUED нельзя указывать warrantyMonths");
                    }
                }
                default -> errors.add("Неизвестный тип товара: " + dto.type());
            }
        }

        if (!errors.isEmpty()) {
            throw new ProductValidationException(errors);
        }

        return switch (dto.type()) {
            case "WARRANTY" -> new WarrantyProduct(dto.article(), dto.name().trim(), dto.category().trim(),
                    dto.price(), dto.stock(), dto.warrantyMonths(), rating, note);
            case "DISCONTINUED" -> new DiscontinuedProduct(dto.article(), dto.name().trim(), dto.category().trim(),
                    dto.price(), dto.stock(), dto.discontinuedDate(), rating, note);
            default -> new Product(dto.article(), dto.name().trim(), dto.category().trim(),
                    dto.price(), dto.stock(), rating, note);
        };
    }
}
