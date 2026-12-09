package org.example.migration;

import org.example.model.Product;
import org.example.serialization.ProductRecord;
import org.example.serialization.SchemaVersions;

/** v1 → v2: добавлено поле «рейтинг». Для старых записей — значение по умолчанию 0.0 (не null). */
public final class UpgradeV1ToV2 extends AbstractMigrationStep {

    public UpgradeV1ToV2() {
        super(1, SchemaVersions.RATING_ADDED, "добавить рейтинг (по умолчанию " + Product.DEFAULT_RATING + ")");
    }

    @Override
    protected ProductRecord transform(ProductRecord r) {
        return new ProductRecord(r.type(), r.article(), r.name(), r.category(), r.price(), r.stock(),
                r.warrantyMonths(), r.discontinuedDate(), Product.DEFAULT_RATING, null);
    }
}
