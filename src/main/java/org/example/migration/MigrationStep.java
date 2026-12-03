package org.example.migration;

import org.example.serialization.CatalogData;
import org.example.serialization.SerializationException;

public interface MigrationStep {

    int from();
    int to();
    String description();
    CatalogData apply(CatalogData data) throws SerializationException;

    default boolean isUpgrade() {
        return to() > from();
    }
}
