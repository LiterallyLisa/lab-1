package org.example.serialization;

import org.example.model.Product;
import org.example.serialization.SerializationException.ErrorCode;

import java.time.DateTimeException;
import java.time.LocalDate;

/**
 * Проверка данных каталога. Проверка зависит от версии: поля, которых в версии ещё нет,
 * обязаны быть пустыми (иначе файл противоречит собственной версии), а поля, которые уже есть, — заполнены.
 */
public final class CatalogValidator {

    private CatalogValidator() {
    }

    public static void validate(CatalogData data) throws SerializationException {
        SchemaVersions.requireSupported(data.schemaVersion());
        int index = 0;
        for (ProductRecord r : data.products()) {
            index++;
            if (r == null) {
                throw bad(index, null, "пустая запись");
            }
            validateRecord(r, index, data.schemaVersion());
        }
    }

    private static void validateRecord(ProductRecord r, int index, int version) throws SerializationException {
        Integer article = r.article();
        if (article == null || article <= 0) {
            throw bad(index, article, "артикул должен быть положительным числом");
        }
        if (r.type() == null) {
            throw bad(index, article, "не указан тип товара");
        }
        if (isBlank(r.name())) {
            throw bad(index, article, "название не может быть пустым");
        }
        if (isBlank(r.category())) {
            throw bad(index, article, "категория не может быть пустой");
        }
        if (r.price() == null || r.price().isNaN() || r.price().isInfinite() || r.price() < 0) {
            throw bad(index, article, "цена должна быть неотрицательным числом");
        }
        if (r.stock() == null || r.stock() < 0) {
            throw bad(index, article, "остаток не может быть отрицательным");
        }
        switch (r.type()) {
            case ProductRecord.TYPE_BASE -> { }
            case ProductRecord.TYPE_WARRANTY -> {
                if (r.warrantyMonths() == null || r.warrantyMonths() < 0) {
                    throw bad(index, article, "срок гарантии должен быть неотрицательным числом");
                }
            }
            case ProductRecord.TYPE_DISCONTINUED -> {
                if (isBlank(r.discontinuedDate())) {
                    throw bad(index, article, "не указана дата снятия с продажи");
                }
                try {
                    LocalDate.parse(r.discontinuedDate());
                } catch (DateTimeException e) {
                    throw bad(index, article, "дата снятия с продажи должна быть в формате ГГГГ-ММ-ДД");
                }
            }
            default -> throw bad(index, article, "неизвестный тип товара «" + r.type() + "»");
        }
        validateRating(r, index, article, version);
        validateNote(r, index, article, version);
    }

    /** Рейтинг: с версии 2 обязателен и лежит в [0; 5]; в версии 1 поля быть не должно. */
    private static void validateRating(ProductRecord r, int index, int article, int version)
            throws SerializationException {
        Double rating = r.rating();
        if (version < SchemaVersions.RATING_ADDED) {
            if (rating != null) {
                throw bad(index, article, "поле «рейтинг» появилось в версии " + SchemaVersions.RATING_ADDED
                        + ", в данных версии " + version + " его быть не должно");
            }
            return;
        }
        if (rating == null) {
            throw bad(index, article, "не указан рейтинг");
        }
        if (rating.isNaN() || rating.isInfinite() || rating < Product.MIN_RATING || rating > Product.MAX_RATING) {
            throw bad(index, article, "рейтинг должен быть числом от " + Product.MIN_RATING
                    + " до " + Product.MAX_RATING + " (в данных: " + rating + ")");
        }
    }

    /** Заметка: с версии 3 обязательна (может быть пустой) и не длиннее лимита; раньше поля быть не должно. */
    private static void validateNote(ProductRecord r, int index, int article, int version)
            throws SerializationException {
        String note = r.note();
        if (version < SchemaVersions.NOTE_ADDED) {
            if (note != null) {
                throw bad(index, article, "поле «заметка» появилось в версии " + SchemaVersions.NOTE_ADDED
                        + ", в данных версии " + version + " его быть не должно");
            }
            return;
        }
        if (note == null) {
            throw bad(index, article, "не указана заметка (допускается пустая строка)");
        }
        if (note.length() > Product.MAX_NOTE_LENGTH) {
            throw bad(index, article, "заметка длиннее " + Product.MAX_NOTE_LENGTH + " символов");
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static SerializationException bad(int index, Integer article, String reason) {
        String who = article == null ? "" : " (артикул " + article + ")";
        return new SerializationException(ErrorCode.BAD_FIELD, "Запись №" + index + who + ": " + reason);
    }
}
