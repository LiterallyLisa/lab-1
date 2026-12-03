package org.example.migration;

import org.example.model.Product;
import org.example.serialization.CatalogData;
import org.example.serialization.ProductRecord;
import org.example.serialization.SchemaVersions;
import org.example.serialization.SerializationException;

import java.util.ArrayList;
import java.util.List;

public final class Migrations {

    private static final List<MigrationStep> STEPS = List.of(
            new UpgradeV1ToV2(),
            new UpgradeV2ToV3(),
            new DowngradeV3ToV2(),
            new DowngradeV2ToV1());

    private Migrations() {
    }

    /** Все зарегистрированные шаги (для тестов и отчёта). */
    public static List<MigrationStep> steps() {
        return STEPS;
    }


    public static CatalogData migrate(CatalogData data, int targetVersion) throws SerializationException {
        CatalogData current = data;
        for (MigrationStep step : path(data.schemaVersion(), targetVersion)) {
            current = step.apply(current);
        }
        return current;
    }

    public static CatalogData migrateToCurrent(CatalogData data) throws SerializationException {
        return migrate(data, CatalogData.CURRENT_VERSION);
    }

    /** Цепочка шагов от одной версии к другой (пустая, если версии совпадают). */
    public static List<MigrationStep> path(int from, int to) throws SerializationException {
        SchemaVersions.requireSupported(from);
        SchemaVersions.requireSupported(to);
        List<MigrationStep> result = new ArrayList<>();
        int version = from;
        while (version != to) {
            MigrationStep step = find(version, to > version);
            result.add(step);
            version = step.to();
        }
        return result;
    }

    /** Текст вида «v1 → v2 → v3» для диалогов. */
    public static String describePath(int from, int to) {
        StringBuilder text = new StringBuilder("v").append(from);
        int version = from;
        while (version != to) {
            version += Integer.compare(to, version);
            text.append(" → v").append(version);
        }
        return text.toString();
    }

    /**
     * Что потеряется, если сохранить data в версии targetVersion. Для повышения версии или той же версии
     * отчёт пустой. Данные не изменяются.
     */
    public static LossReport lossReport(CatalogData data, int targetVersion) {
        List<LossReport.FieldLoss> lost = new ArrayList<>();
        int total = data.products().size();
        for (int version = targetVersion + 1; version <= data.schemaVersion(); version++) {
            if (version == SchemaVersions.RATING_ADDED) {
                lost.add(new LossReport.FieldLoss("рейтинг", version, count(data, true), total));
            } else if (version == SchemaVersions.NOTE_ADDED) {
                lost.add(new LossReport.FieldLoss("заметка", version, count(data, false), total));
            }
        }
        return new LossReport(lost);
    }

    /** Сколько записей имеют поле со значением, отличным от значения по умолчанию. */
    private static int count(CatalogData data, boolean rating) {
        int count = 0;
        for (ProductRecord r : data.products()) {
            if (rating) {
                if (r.rating() != null && r.rating() != Product.DEFAULT_RATING) {
                    count++;
                }
            } else if (r.note() != null && !r.note().equals(Product.DEFAULT_NOTE)) {
                count++;
            }
        }
        return count;
    }

    private static MigrationStep find(int from, boolean upgrade) {
        for (MigrationStep step : STEPS) {
            if (step.from() == from && step.isUpgrade() == upgrade) {
                return step;
            }
        }
        throw new IllegalStateException("В реестре нет шага миграции "
                + (upgrade ? "вверх" : "вниз") + " из версии " + from);
    }
}
