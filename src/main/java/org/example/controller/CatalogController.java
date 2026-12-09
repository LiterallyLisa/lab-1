package org.example.controller;

import org.example.api.dto.ImportResultDto;
import org.example.serialization.CatalogData;
import org.example.serialization.SerializationException;
import org.example.service.CatalogTransferService;
import org.example.service.CatalogTransferService.ExportedCatalog;
import org.example.service.CatalogTransferService.ImportSummary;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@RestController
public class CatalogController {

    private final CatalogTransferService transferService;

    public CatalogController(CatalogTransferService transferService) {
        this.transferService = transferService;
    }

    /** POST /api/export?format=json|bin&version=1|2|3 — выгрузка файла в ответе HTTP. */
    @PostMapping("/api/export")
    public ResponseEntity<byte[]> export(
            @RequestParam(value = "format", defaultValue = "json") String format,
            @RequestParam(value = "version", defaultValue = "" + CatalogData.CURRENT_VERSION) int version) throws SerializationException {
        ExportedCatalog exported = transferService.exportCatalog(format, version);
        MediaType mediaType = exported.format().equals("json")
                ? MediaType.APPLICATION_JSON
                : MediaType.APPLICATION_OCTET_STREAM;
        HttpHeaders headers = new HttpHeaders();
        byte[] content = exported.content();
        headers.setContentType(mediaType);
        headers.setContentLength(content.length);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(exported.fileName(), StandardCharsets.UTF_8).build());
        headers.add("X-Exported-Products", String.valueOf(exported.productCount()));
        headers.add("X-Schema-Version", String.valueOf(exported.version()));
        return ResponseEntity.ok().headers(headers).body(content);
    }

    /** POST /api/import — multipart/form-data с обязательным полем file. */
    @PostMapping(value = "/api/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportResultDto importCatalog(@RequestParam("file") MultipartFile file,
                                         @RequestParam(value = "format", required = false) String format) throws SerializationException {
        if (file.isEmpty()) {
            throw new IllegalArgumentException("Необходимо выбрать непустой файл");
        }
        String effectiveFormat = format;
        if (effectiveFormat == null || effectiveFormat.isBlank()) {
            effectiveFormat = extensionOf(file.getOriginalFilename());
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw new SerializationException(SerializationException.ErrorCode.IO_ERROR,
                    "Не удалось прочитать загруженный файл: " + e.getMessage(), e);
        }
        ImportSummary result = transferService.importCatalog(content, effectiveFormat);
        return new ImportResultDto(result.imported(), result.sourceVersion(), result.currentVersion(),
                result.migration(), "Каталог успешно импортирован");
    }

    private static String extensionOf(String fileName) {
        if (fileName == null) return null;
        int dot = fileName.lastIndexOf('.');
        return dot < 0 ? null : fileName.substring(dot + 1);
    }
}
