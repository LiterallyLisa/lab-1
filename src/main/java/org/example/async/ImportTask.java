package org.example.async;

import javafx.concurrent.Task;
import org.example.migration.Migrations;
import org.example.serialization.CatalogData;
import org.example.serialization.CatalogImporter;

import java.util.concurrent.CancellationException;


public class ImportTask extends Task<BuildResult> {

    private static final double MIGRATE_SHARE = 0.1;

    private final CatalogData data;

    public ImportTask(CatalogData data) {
        this.data = data;
    }

    @Override
    protected BuildResult call() throws Exception {
        long start = System.nanoTime();

        CatalogData current = data;
        if (data.needsMigration()) {
            updateMessage("Миграция " + Migrations.describePath(data.schemaVersion(), CatalogData.CURRENT_VERSION));
            updateProgress(-1, -1);
            current = Migrations.migrateToCurrent(data);   // бросает SerializationException
        }
        if (isCancelled()) {
            return null;
        }

        updateMessage("Построение B-дерева...");
        updateProgress(MIGRATE_SHARE, 1);
        CatalogData toBuild = current;
        CatalogImporter.Result built;
        try {
            built = CatalogImporter.buildTree(toBuild, (done, total) -> {
                updateProgress(MIGRATE_SHARE + (1 - MIGRATE_SHARE) * done / Math.max(total, 1), 1);
                return !isCancelled();
            });
        } catch (CancellationException e) {
            updateMessage("Отменено");
            return null;
        }

        updateProgress(1, 1);
        long elapsedMillis = (System.nanoTime() - start) / 1_000_000;
        return new BuildResult(built.tree(), built.errors(), elapsedMillis);
    }
}
