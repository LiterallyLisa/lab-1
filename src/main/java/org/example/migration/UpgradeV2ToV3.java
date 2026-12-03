package org.example.migration;

import org.example.serialization.ProductRecord;
import org.example.serialization.SchemaVersions;
import org.example.model.Product;

/** v2 → v3: добавлено поле «заметка». Для старых записей — пустая строка (не null); рейтинг сохраняется. */
public final class UpgradeV2ToV3 extends AbstractMigrationStep {

    public UpgradeV2ToV3() {
        super(SchemaVersions.RATING_ADDED, SchemaVersions.NOTE_ADDED, "добавить заметку (по умолчанию пустая)");
    }

    @Override
    protected ProductRecord transform(ProductRecord r) {
        return new ProductRecord(r.type(), r.article(), r.name(), r.category(), r.price(), r.stock(),
                r.warrantyMonths(), r.discontinuedDate(), r.rating(), Product.DEFAULT_NOTE);
    }
}
