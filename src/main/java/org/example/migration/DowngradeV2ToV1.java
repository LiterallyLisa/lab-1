package org.example.migration;

import org.example.serialization.ProductRecord;
import org.example.serialization.SchemaVersions;

/** v2 → v1: поле «рейтинг» отбрасывается (осознанная потеря данных). */
public final class DowngradeV2ToV1 extends AbstractMigrationStep {

    public DowngradeV2ToV1() {
        super(SchemaVersions.RATING_ADDED, 1, "убрать рейтинг");
    }

    @Override
    protected ProductRecord transform(ProductRecord r) {
        return new ProductRecord(r.type(), r.article(), r.name(), r.category(), r.price(), r.stock(),
                r.warrantyMonths(), r.discontinuedDate(), null, null);
    }
}
