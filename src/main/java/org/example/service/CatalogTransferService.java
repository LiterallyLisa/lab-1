package org.example.service;

import org.example.migration.Migrations;
import org.example.model.Product;
import org.example.serialization.CatalogData;
import org.example.serialization.ProductMapper;
import org.example.serialization.SerializationException;
import org.example.serialization.Serializer;
import org.example.serialization.Serializers;
import org.example.serialization.SchemaVersions;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Импорт и экспорт через уже реализованные сериализаторы JSON и BIN и миграции v1–v3. */
@Service
public class CatalogTransferService {

    private static final Logger LOGGER = Logger.getLogger(CatalogTransferService.class.getName());
    private final ProductService productService;

    public CatalogTransferService(ProductService productService) {
        this.productService = productService;
    }

    public ExportedCatalog exportCatalog(String requestedFormat, int targetVersion) throws SerializationException {
        String format = normalizeFormat(requestedFormat);
        Serializer<CatalogData> serializer = requireSerializer(format);
        SchemaVersions.requireSupported(targetVersion);

        List<Product> snapshot = productService.findAll();
        CatalogData current = ProductMapper.toCatalog(snapshot);
        CatalogData target = Migrations.migrate(current, targetVersion);
        Path temporaryFile = null;
        try {
            temporaryFile = Files.createTempFile("shop-catalog-export-", "." + format);
            serializer.save(target, temporaryFile);
            byte[] content = Files.readAllBytes(temporaryFile);
            return new ExportedCatalog(content, "catalog-v" + targetVersion + "." + format,
                    format, targetVersion, snapshot.size());
        } catch (IOException e) {
            throw new SerializationException(SerializationException.ErrorCode.IO_ERROR,
                    "Не удалось подготовить файл экспорта: " + e.getMessage(), e);
        } finally {
            deleteTemporaryFile(temporaryFile);
        }
    }

    public ImportSummary importCatalog(byte[] content, String requestedFormat) throws SerializationException {
        String format = normalizeFormat(requestedFormat);
        Serializer<CatalogData> serializer = requireSerializer(format);
        if (content == null || content.length == 0) {
            throw new SerializationException(SerializationException.ErrorCode.EMPTY_FILE, "Загруженный файл пустой");
        }

        Path temporaryFile = null;
        try {
            temporaryFile = Files.createTempFile("shop-catalog-import-", "." + format);
            Files.write(temporaryFile, content);
            CatalogData source = serializer.load(temporaryFile);
            CatalogData current = Migrations.migrateToCurrent(source);
            List<Product> products = ProductMapper.toProducts(current);
            productService.replaceAll(products); // атомарно: при ошибке прежний каталог не меняется
            return new ImportSummary(products.size(), source.schemaVersion(), current.schemaVersion(),
                    Migrations.describePath(source.schemaVersion(), current.schemaVersion()));
        } catch (IOException e) {
            throw new SerializationException(SerializationException.ErrorCode.IO_ERROR,
                    "Не удалось прочитать загруженный файл: " + e.getMessage(), e);
        } finally {
            deleteTemporaryFile(temporaryFile);
        }
    }

    private static Serializer<CatalogData> requireSerializer(String format) throws SerializationException {
        Serializer<CatalogData> serializer = Serializers.byExtension(format);
        if (serializer == null) {
            throw new SerializationException(SerializationException.ErrorCode.BAD_FORMAT,
                    "Неподдерживаемый формат «" + format + "». Используйте json или bin");
        }
        return serializer;
    }

    private static String normalizeFormat(String format) {
        return format == null ? "" : format.trim().toLowerCase(Locale.ROOT).replaceFirst("^\\.", "");
    }

    private static void deleteTemporaryFile(Path file) {
        if (file == null) return;
        try {
            Files.deleteIfExists(file);
        } catch (IOException cleanupError) {
            LOGGER.log(Level.WARNING, "Не удалось удалить временный файл " + file, cleanupError);
        }
    }

    public record ExportedCatalog(byte[] content, String fileName, String format, int version, int productCount) {
        public ExportedCatalog {
            content = content.clone();
        }
        @Override public byte[] content() { return content.clone(); }
    }

    public record ImportSummary(int imported, int sourceVersion, int currentVersion, String migration) { }
}
