package org.example.serialization;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Плоская запись товара. Поля rating (с версии 2) и note (с версии 3) в файлах более старых версий
 * отсутствуют, поэтому до миграции они равны null; после миграции — всегда заполнены.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProductRecord(
        String type,             // "BASE", "WARRANTY" или "DISCONTINUED"
        Integer article,         // артикул
        String name,             // название
        String category,         // категория
        Double price,            // цена
        Integer stock,           // остаток
        Integer warrantyMonths,  // гарантия (только для WARRANTY, иначе null)
        String discontinuedDate, // дата снятия (только для DISCONTINUED, иначе null)
        Double rating,           // рейтинг 0..5 (версия 2+; в версии 1 всегда null)
        String note              // заметка (версия 3+; в версиях 1–2 всегда null)
) {
    public static final String TYPE_BASE = "BASE";
    public static final String TYPE_WARRANTY = "WARRANTY";
    public static final String TYPE_DISCONTINUED = "DISCONTINUED";
}
