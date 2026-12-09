package org.example.migration;

import org.example.serialization.CatalogData;
import org.example.serialization.CatalogValidator;
import org.example.serialization.ProductRecord;
import org.example.serialization.SerializationException;
import org.example.serialization.SerializationException.ErrorCode;

import java.util.ArrayList;
import java.util.List;

abstract class AbstractMigrationStep implements MigrationStep {

    private final int from;
    private final int to;
    private final String description;

    AbstractMigrationStep(int from, int to, String description) {
        this.from = from;
        this.to = to;
        this.description = description;
    }

    @Override
    public final int from() {
        return from;
    }

    @Override
    public final int to() {
        return to;
    }

    @Override
    public final String description() {
        return description;
    }

    @Override
    public final CatalogData apply(CatalogData data) throws SerializationException {
        if (data.schemaVersion() != from) {
            throw failed("шаг применён к данным версии " + data.schemaVersion()
                    + ", а ожидается версия " + from, null);
        }
        check(data, "входные данные не прошли проверку");

        List<ProductRecord> migrated = new ArrayList<>(data.products().size());
        for (ProductRecord record : data.products()) {
            migrated.add(transform(record));
        }

        CatalogData result = new CatalogData(to, migrated);
        check(result, "результат не прошёл проверку");
        return result;
    }

    /** Преобразование одной записи. Исходная запись уже проверена, возвращать нужно новый объект. */
    protected abstract ProductRecord transform(ProductRecord record);

    private void check(CatalogData data, String what) throws SerializationException {
        try {
            CatalogValidator.validate(data);
        } catch (SerializationException e) {
            throw failed(what + ": " + e.getMessage(), e);
        }
    }

    private SerializationException failed(String reason, Throwable cause) {
        return new SerializationException(ErrorCode.MIGRATION_FAILED,
                "Миграция v" + from + " → v" + to + ": " + reason, cause);
    }
}
