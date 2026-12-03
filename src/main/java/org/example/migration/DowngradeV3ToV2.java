package org.example.migration;

import org.example.serialization.ProductRecord;
import org.example.serialization.SchemaVersions;

/** v3 → v2: поле «заметка» отбрасывается (осознанная потеря данных). */
public final class DowngradeV3ToV2 extends AbstractMigrationStep {

    public DowngradeV3ToV2() {
        super(SchemaVersions.NOTE_ADDED, SchemaVersions.RATING_ADDED, "убрать заметку");
    }

    @Override
    protected ProductRecord transform(ProductRecord r) {
        return new ProductRecord(r.type(), r.article(), r.name(), r.category(), r.price(), r.stock(),
                r.warrantyMonths(), r.discontinuedDate(), r.rating(), null);
    }
}
