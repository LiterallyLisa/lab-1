package org.example.client;

import org.example.api.dto.*;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/** Контракт клиента: GUI не знает о HTTP, Jackson, контроллерах и хранилище. */
public interface ApiClient {
    List<ProductDto> findAll();
    Optional<ProductDto> findByArticle(int article);
    List<ProductDto> findInRange(int from, int to);
    ProductDto create(ProductDto product);
    ProductDto update(int article, ProductDto product);
    void delete(int article);
    TreeStatsDto stats();
    TreeSnapshotDto tree(Integer article);
    CsvResultDto loadExample();
    CsvResultDto loadCsv(Path file);
    GenerateResultDto generate(int count);
    ImportResultDto importCatalog(Path file);
    ExportResult exportCatalog(String format, int version);

    record ExportResult(byte[] content, int productCount) { }
}
