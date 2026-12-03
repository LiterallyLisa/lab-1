package org.example.migration;

import java.util.List;

/**
 * Что будет потеряно при сохранении в более старую версию формата.
 * Пустой отчёт означает, что понижения версии нет.
 */
public record LossReport(List<FieldLoss> lostFields) {

    /**
     * @param fieldTitle      название поля, которое пропадёт
     * @param addedInVersion  версия, в которой поле появилось
     * @param recordsWithData у скольких записей значение отличается от значения по умолчанию (то есть реально теряется)
     * @param totalRecords    всего записей
     */
    public record FieldLoss(String fieldTitle, int addedInVersion, int recordsWithData, int totalRecords) {
    }

    public LossReport {
        lostFields = List.copyOf(lostFields);
    }

    public boolean isEmpty() {
        return lostFields.isEmpty();
    }
}
