package org.example.async;

import javafx.concurrent.Task;
import org.example.migration.Migrations;
import org.example.model.Product;
import org.example.serialization.CatalogData;
import org.example.serialization.ProductMapper;
import org.example.serialization.Serializer;

import java.nio.file.Path;
import java.util.List;

/**
 * Фоновый экспорт каталога в выбранную версию формата. Снимок товаров делает GUI-поток
 * (дерево в фоне не читается), а преобразование, понижение версии и запись на диск идут здесь.
 * Возвращает число сохранённых товаров.
 */
public class ExportTask extends Task<Integer> {

    private final List<Product> snapshot;
    private final Serializer<CatalogData> serializer;
    private final Path file;
    private final int targetVersion;

    public ExportTask(List<Product> snapshot, Serializer<CatalogData> serializer, Path file, int targetVersion) {
        this.snapshot = snapshot;
        this.serializer = serializer;
        this.file = file;
        this.targetVersion = targetVersion;
    }

    @Override
    protected Integer call() throws Exception {
        updateMessage("Сохранение (версия " + targetVersion + "): " + file.getFileName());
        updateProgress(-1, -1);
        CatalogData current = ProductMapper.toCatalog(snapshot);
        CatalogData data = Migrations.migrate(current, targetVersion);   // понижение версии отбрасывает новые поля
        serializer.save(data, file);                                    // бросает SerializationException
        return snapshot.size();
    }
}
