package org.example.async;

import javafx.concurrent.Task;
import org.example.serialization.CatalogData;
import org.example.serialization.Serializer;

import java.nio.file.Path;

public class ReadCatalogTask extends Task<CatalogData> {

    private final Path file;
    private final Serializer<CatalogData> serializer;

    public ReadCatalogTask(Path file, Serializer<CatalogData> serializer) {
        this.file = file;
        this.serializer = serializer;
    }

    @Override
    protected CatalogData call() throws Exception {
        updateMessage("Чтение файла: " + file.getFileName());
        updateProgress(-1, -1);
        return serializer.load(file);                       // бросает SerializationException
    }
}
