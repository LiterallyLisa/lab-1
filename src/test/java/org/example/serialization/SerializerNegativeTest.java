package org.example.serialization;

import org.example.model.Product;
import org.example.serialization.SerializationException.ErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Негативные сценарии: плохие файлы и плохие данные дают понятную ошибку с нужным кодом. */
class SerializerNegativeTest {

    @TempDir
    Path dir;

    private static ErrorCode loadError(Serializer<CatalogData> serializer, Path file) {
        SerializationException e = assertThrows(SerializationException.class, () -> serializer.load(file));
        return e.getErrorCode();
    }

    private static final Serializer<CatalogData> JSON = new JsonCatalogSerializer();
    private static final Serializer<CatalogData> BIN = new BinaryCatalogSerializer();

    // ------------------------------------------------------------ общие для обоих форматов

    @ParameterizedTest
    @MethodSource("org.example.serialization.TestData#serializers")
    void emptyFileIsRejected(Serializer<CatalogData> serializer) throws IOException {
        Path file = Files.createFile(dir.resolve("empty." + serializer.extension()));

        assertEquals(ErrorCode.EMPTY_FILE, loadError(serializer, file));
    }

    @ParameterizedTest
    @MethodSource("org.example.serialization.TestData#serializers")
    void missingFileGivesIoError(Serializer<CatalogData> serializer) {
        Path file = dir.resolve("nope." + serializer.extension());

        assertEquals(ErrorCode.IO_ERROR, loadError(serializer, file));
    }

    @ParameterizedTest
    @MethodSource("org.example.serialization.TestData#serializers")
    void saveToMissingDirectoryGivesIoError(Serializer<CatalogData> serializer) {
        Path file = dir.resolve("no-such-dir").resolve("x." + serializer.extension());

        SerializationException e = assertThrows(SerializationException.class,
                () -> serializer.save(TestData.sample(), file));

        assertEquals(ErrorCode.IO_ERROR, e.getErrorCode());
    }

    @ParameterizedTest
    @MethodSource("org.example.serialization.TestData#serializers")
    void savingInvalidDataIsRefusedAndWritesNothing(Serializer<CatalogData> serializer) {
        CatalogData bad = CatalogData.current(List.of(
                TestData.v3Record("BASE", 1, "Стол", "Мебель", -10.0, 1, null, null)));
        Path file = dir.resolve("bad." + serializer.extension());

        SerializationException e = assertThrows(SerializationException.class, () -> serializer.save(bad, file));

        assertEquals(ErrorCode.BAD_FIELD, e.getErrorCode());
        assertFalse(Files.exists(file));
    }

    @ParameterizedTest
    @MethodSource("org.example.serialization.TestData#serializers")
    void invalidFieldsAreRefusedOnSave(Serializer<CatalogData> serializer) {
        List<CatalogData> invalid = List.of(
                one(TestData.v3Record("BASE", 0, "Стол", "Мебель", 1.0, 1, null, null)),          // артикул
                one(TestData.v3Record("BASE", 1, " ", "Мебель", 1.0, 1, null, null)),             // название
                one(TestData.v3Record("BASE", 1, "Стол", "", 1.0, 1, null, null)),                // категория
                one(TestData.v3Record("BASE", 1, "Стол", "Мебель", Double.NaN, 1, null, null)),   // цена NaN
                one(TestData.v3Record("BASE", 1, "Стол", "Мебель", 1.0, -1, null, null)),         // остаток
                one(TestData.v3Record("WARRANTY", 1, "Стол", "Мебель", 1.0, 1, -3, null)),        // гарантия
                one(TestData.v3Record("WARRANTY", 1, "Стол", "Мебель", 1.0, 1, null, null)),      // нет гарантии
                one(TestData.v3Record("DISCONTINUED", 1, "Стол", "Мебель", 1.0, 1, null, "вчера")),
                one(TestData.v3Record("GADGET", 1, "Стол", "Мебель", 1.0, 1, null, null)),
                one(withRating(5.5)),                                                              // рейтинг выше 5
                one(withRating(-0.1)),                                                             // рейтинг ниже 0
                one(withRating(Double.NaN)),                                                       // рейтинг NaN
                one(withRating(null)),                                                             // в v3 рейтинг обязателен
                one(withNote(null)),                                                               // в v3 заметка обязательна
                one(withNote("я".repeat(Product.MAX_NOTE_LENGTH + 1))));                           // слишком длинная заметка
        for (CatalogData data : invalid) {
            Path file = dir.resolve("v" + invalid.indexOf(data) + "." + serializer.extension());
            SerializationException e = assertThrows(SerializationException.class,
                    () -> serializer.save(data, file), data.products().get(0).toString());
            assertEquals(ErrorCode.BAD_FIELD, e.getErrorCode());
        }
    }

    private static CatalogData one(ProductRecord r) {
        return CatalogData.current(List.of(r));
    }

    private static ProductRecord withRating(Double rating) {
        ProductRecord ok = TestData.v3Record("BASE", 1, "Стол", "Мебель", 1.0, 1, null, null);
        return new ProductRecord(ok.type(), ok.article(), ok.name(), ok.category(), ok.price(), ok.stock(),
                null, null, rating, ok.note());
    }

    private static ProductRecord withNote(String note) {
        ProductRecord ok = TestData.v3Record("BASE", 1, "Стол", "Мебель", 1.0, 1, null, null);
        return new ProductRecord(ok.type(), ok.article(), ok.name(), ok.category(), ok.price(), ok.stock(),
                null, null, ok.rating(), note);
    }

    @ParameterizedTest
    @MethodSource("org.example.serialization.TestData#serializers")
    void controlRecordUsedByInvalidCasesIsValid(Serializer<CatalogData> serializer) throws Exception {
        // без этой проверки тесты выше могли бы падать по посторонней причине
        Path file = dir.resolve("control." + serializer.extension());

        serializer.save(one(TestData.v3Record("BASE", 1, "Стол", "Мебель", 1.0, 1, null, null)), file);

        assertEquals(1, serializer.load(file).products().size());
    }

    // ------------------------------------------------------------ JSON

    @ParameterizedTest
    @CsvSource({
            "broken.json,BAD_FORMAT",            // обрезанный JSON
            "not-an-object.json,BAD_FORMAT",     // массив вместо объекта
            "missing-version.json,BAD_FORMAT",   // нет schema_version
            "catalog-v99.json,VERSION_TOO_NEW",   // файл из будущего
            "negative-price.json,BAD_FIELD",
            "wrong-type.json,BAD_FIELD",         // "stock": "много"
            "unknown-type.json,BAD_FIELD",
            "blank-name.json,BAD_FIELD",
            "v1-with-rating.json,BAD_FIELD",         // поле из версии 2 в файле версии 1
            "v2-rating-out-of-range.json,BAD_FIELD", // рейтинг 7.5 при допустимых 0–5
            "v2-missing-rating.json,BAD_FIELD",      // в версии 2 рейтинг обязателен
            "v3-missing-note.json,BAD_FIELD"         // в версии 3 заметка обязательна
    })
    void brokenJsonFixturesGiveExpectedCode(String fixture, ErrorCode expected) {
        assertEquals(expected, loadError(JSON, TestData.fixture(fixture)));
    }

    @Test
    void jsonWithoutProductsArrayIsRejected() throws IOException {
        Path file = dir.resolve("noproducts.json");
        Files.writeString(file, "{\"schema_version\": 1}", StandardCharsets.UTF_8);

        assertEquals(ErrorCode.BAD_FIELD, loadError(JSON, file));
    }

    @Test
    void jsonWithUnknownFieldIsRejected() throws IOException {
        Path file = dir.resolve("extra.json");
        Files.writeString(file,
                "{\"schema_version\":1,\"products\":[{\"type\":\"BASE\",\"article\":1,\"name\":\"a\","
                        + "\"category\":\"b\",\"price\":1.0,\"stock\":1,\"color\":\"red\"}]}",
                StandardCharsets.UTF_8);

        assertEquals(ErrorCode.BAD_FIELD, loadError(JSON, file));
    }

    @ParameterizedTest
    @CsvSource({
            "99999999999,VERSION_TOO_NEW",   // огромная версия
            "4294967297,VERSION_TOO_NEW",    // 2^32 + 1: при обрезании до int превратилась бы в допустимую «1»
            "-99999999999,UNSUPPORTED_VERSION",
            "0,UNSUPPORTED_VERSION",
            "-1,UNSUPPORTED_VERSION"
    })
    void jsonWithOutOfRangeVersionIsRejected(String version, ErrorCode expected) throws IOException {
        Path file = dir.resolve("ver.json");
        Files.writeString(file, "{\"schema_version\": " + version + ", \"products\": []}", StandardCharsets.UTF_8);

        assertEquals(expected, loadError(JSON, file));
    }

    @Test
    void jsonWithOnlyWhitespaceIsTreatedAsEmpty() throws IOException {
        Path file = dir.resolve("blank.json");
        Files.writeString(file, "   \n  ", StandardCharsets.UTF_8);

        assertEquals(ErrorCode.EMPTY_FILE, loadError(JSON, file));
    }

    @Test
    void errorMessageNamesRecordAndReason() {
        SerializationException e = assertThrows(SerializationException.class,
                () -> JSON.load(TestData.fixture("negative-price.json")));

        assertTrue(e.getMessage().contains("1001"), e.getMessage());
        assertTrue(e.getMessage().contains("цена"), e.getMessage());
    }

    // ------------------------------------------------------------ бинарный формат

    private Path savedBinary() throws Exception {
        Path file = dir.resolve("ok.bin");
        BIN.save(TestData.sample(), file);
        return file;
    }

    @Test
    void textFileIsNotABinaryCatalog() throws IOException {
        Path file = dir.resolve("text.bin");
        Files.writeString(file, "это просто текст, а не каталог", StandardCharsets.UTF_8);

        assertEquals(ErrorCode.BAD_FORMAT, loadError(BIN, file));
    }

    @Test
    void jsonFileOpenedAsBinaryIsBadFormat() {
        assertEquals(ErrorCode.BAD_FORMAT, loadError(BIN, TestData.fixture("catalog-v1.json")));
    }

    @Test
    void truncatedBinaryFileIsCorrupted() throws Exception {
        byte[] bytes = Files.readAllBytes(savedBinary());
        Path file = dir.resolve("cut.bin");
        Files.write(file, Arrays.copyOf(bytes, bytes.length / 2));

        assertEquals(ErrorCode.CORRUPTED_FILE, loadError(BIN, file));
    }

    @Test
    void binaryWithOnlyMagicIsCorrupted() throws Exception {
        Path file = dir.resolve("magic.bin");
        Files.write(file, "SHOP".getBytes(StandardCharsets.US_ASCII));

        assertEquals(ErrorCode.CORRUPTED_FILE, loadError(BIN, file));
    }

    @Test
    void flippedByteBreaksChecksum() throws Exception {
        byte[] bytes = Files.readAllBytes(savedBinary());
        bytes[bytes.length / 2] ^= 0x55;
        Path file = dir.resolve("flip.bin");
        Files.write(file, bytes);

        assertEquals(ErrorCode.CORRUPTED_FILE, loadError(BIN, file));
    }

    @Test
    void trailingGarbageIsCorrupted() throws Exception {
        byte[] bytes = Files.readAllBytes(savedBinary());
        byte[] longer = Arrays.copyOf(bytes, bytes.length + 5);
        Path file = dir.resolve("tail.bin");
        Files.write(file, longer);

        assertEquals(ErrorCode.CORRUPTED_FILE, loadError(BIN, file));
    }

    @Test
    void futureBinaryVersionIsRejectedEvenWithBadChecksum() throws Exception {
        byte[] bytes = Files.readAllBytes(savedBinary());
        bytes[7] = 99;                       // версия 99; CRC намеренно не пересчитан
        Path file = dir.resolve("future.bin");
        Files.write(file, bytes);

        assertEquals(ErrorCode.VERSION_TOO_NEW, loadError(BIN, file));
    }

    @Test
    void nextVersionAfterCurrentIsTooNew() throws Exception {
        byte[] bytes = Files.readAllBytes(savedBinary());
        bytes[7] = (byte) (CatalogData.CURRENT_VERSION + 1);
        Path file = dir.resolve("next.bin");
        Files.write(file, bytes);

        assertEquals(ErrorCode.VERSION_TOO_NEW, loadError(BIN, file));
    }

    @Test
    void zeroBinaryVersionIsUnsupported() throws Exception {
        byte[] bytes = Files.readAllBytes(savedBinary());
        bytes[7] = 0;
        Path file = dir.resolve("zero.bin");
        Files.write(file, bytes);

        assertEquals(ErrorCode.UNSUPPORTED_VERSION, loadError(BIN, file));
    }
}
