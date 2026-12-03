package org.example.migration;

import org.example.serialization.BinaryCatalogSerializer;
import org.example.serialization.CatalogData;
import org.example.serialization.JsonCatalogSerializer;
import org.example.serialization.ProductRecord;
import org.example.serialization.SerializationException;
import org.example.serialization.SerializationException.ErrorCode;
import org.example.serialization.Serializer;
import org.example.serialization.TestData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MigrationTest {

    @TempDir
    Path dir;

    private static final Serializer<CatalogData> JSON = new JsonCatalogSerializer();
    private static final Serializer<CatalogData> BIN = new BinaryCatalogSerializer();

    // ------------------------------------------------------------ отдельные шаги

    @Test
    void upgradeV1ToV2_fillsDefaultRatingAndKeepsOtherFields() throws Exception {
        CatalogData v1 = TestData.sampleV1();

        CatalogData v2 = new UpgradeV1ToV2().apply(v1);

        List<ProductRecord> expected = new ArrayList<>();
        for (ProductRecord r : v1.products()) {
            expected.add(new ProductRecord(r.type(), r.article(), r.name(), r.category(), r.price(), r.stock(),
                    r.warrantyMonths(), r.discontinuedDate(), 0.0, null));
        }
        assertEquals(new CatalogData(2, expected), v2);
    }

    @Test
    void upgradeV2ToV3_fillsEmptyNoteAndKeepsRating() throws Exception {
        CatalogData v2 = TestData.sampleV2();

        CatalogData v3 = new UpgradeV2ToV3().apply(v2);

        assertEquals(3, v3.schemaVersion());
        for (int i = 0; i < v2.products().size(); i++) {
            assertEquals(v2.products().get(i).rating(), v3.products().get(i).rating(), "рейтинг не меняется");
            assertEquals("", v3.products().get(i).note(), "заметка — пустая строка, а не null");
        }
    }

    @Test
    void stepDoesNotModifyItsInput() throws Exception {
        CatalogData v1 = TestData.sampleV1();

        new UpgradeV1ToV2().apply(v1);

        assertEquals(TestData.sampleV1(), v1);
    }

    // ------------------------------------------------------------ цепочки

    @Test
    void chainV1ToV3_equalsTwoStepsOneByOne() throws Exception {
        CatalogData byChain = Migrations.migrate(TestData.sampleV1(), 3);

        CatalogData byHand = new UpgradeV2ToV3().apply(new UpgradeV1ToV2().apply(TestData.sampleV1()));

        assertEquals(byHand, byChain);
    }

    @Test
    void afterMigrationNoNewFieldIsNull() throws Exception {
        CatalogData v3 = Migrations.migrateToCurrent(TestData.sampleV1());

        for (ProductRecord r : v3.products()) {
            assertEquals(0.0, r.rating());
            assertEquals("", r.note());
        }
    }

    @Test
    void migratingToTheSameVersionReturnsSameData() throws Exception {
        CatalogData current = TestData.sample();

        assertSame(current, Migrations.migrate(current, CatalogData.CURRENT_VERSION));
    }

    @Test
    void registryHasStepsForEveryNeighbourPairInBothDirections() throws Exception {
        for (int v = CatalogData.MIN_SUPPORTED_VERSION; v < CatalogData.CURRENT_VERSION; v++) {
            assertEquals(1, Migrations.path(v, v + 1).size(), "вверх из v" + v);
            assertEquals(1, Migrations.path(v + 1, v).size(), "вниз в v" + v);
        }
    }

    @Test
    void pathDescriptionListsEveryVersion() throws Exception {
        assertEquals("v1 → v2 → v3", Migrations.describePath(1, 3));
        assertEquals("v3 → v2 → v1", Migrations.describePath(3, 1));
        assertEquals(2, Migrations.path(1, 3).size());
    }

    // ------------------------------------------------------------ настоящие файлы старых версий

    @ParameterizedTest
    @ValueSource(strings = {"catalog-v1.json", "catalog-v1.bin"})
    void v1FileLoadsAsV1ThenMigratesToCurrentWithDefaults(String fixture) throws Exception {
        Serializer<CatalogData> serializer = fixture.endsWith(".json") ? JSON : BIN;

        CatalogData loaded = serializer.load(TestData.fixture(fixture));
        CatalogData migrated = Migrations.migrateToCurrent(loaded);

        assertTrue(loaded.needsMigration());
        assertEquals(1, loaded.schemaVersion());
        assertEquals(CatalogData.CURRENT_VERSION, migrated.schemaVersion());
        assertEquals(3, migrated.products().size(), "записи не потерялись");
        assertEquals(0.0, migrated.products().get(1).rating());
        assertEquals("", migrated.products().get(1).note());
        assertEquals("Ноутбук", migrated.products().get(1).name());
    }

    @ParameterizedTest
    @ValueSource(strings = {"catalog-v2.json", "catalog-v2.bin"})
    void v2FileKeepsItsRatingsWhenMigrated(String fixture) throws Exception {
        Serializer<CatalogData> serializer = fixture.endsWith(".json") ? JSON : BIN;

        CatalogData migrated = Migrations.migrateToCurrent(serializer.load(TestData.fixture(fixture)));

        assertEquals(4.5, migrated.products().get(0).rating());
        assertEquals(4.8, migrated.products().get(1).rating());
        assertEquals("", migrated.products().get(2).note());
    }

    @ParameterizedTest
    @ValueSource(strings = {"catalog-v3.json", "catalog-v3.bin"})
    void currentVersionFileNeedsNoMigration(String fixture) throws Exception {
        Serializer<CatalogData> serializer = fixture.endsWith(".json") ? JSON : BIN;

        CatalogData loaded = serializer.load(TestData.fixture(fixture));

        assertFalse(loaded.needsMigration());
        assertEquals(TestData.sample(), loaded);
    }

    @ParameterizedTest
    @MethodSource("org.example.serialization.TestData#serializers")
    void migratedDataSurvivesRoundTripInEveryFormat(Serializer<CatalogData> serializer) throws Exception {
        CatalogData migrated = Migrations.migrateToCurrent(TestData.sampleV1());
        Path file = dir.resolve("migrated." + serializer.extension());

        serializer.save(migrated, file);

        assertEquals(migrated, serializer.load(file));
    }

    // ------------------------------------------------------------ понижение версии (обратная совместимость)

    @Test
    void downgradeV3ToV1_dropsNewFieldsAndKeepsTheRest() throws Exception {
        assertEquals(TestData.sampleV1(), Migrations.migrate(TestData.sample(), 1));
    }

    @Test
    void downgradeV3ToV2_dropsOnlyNote() throws Exception {
        assertEquals(TestData.sampleV2(), Migrations.migrate(TestData.sample(), 2));
    }

    @ParameterizedTest
    @MethodSource("org.example.serialization.TestData#serializers")
    void downgradedFileIsReadableAsOldVersion(Serializer<CatalogData> serializer) throws Exception {
        Path file = dir.resolve("old." + serializer.extension());

        serializer.save(Migrations.migrate(TestData.sample(), 1), file);

        CatalogData loaded = serializer.load(file);
        assertEquals(1, loaded.schemaVersion());
        assertEquals(TestData.sampleV1(), loaded);
    }

    @Test
    void downgradedJsonContainsNoNewFieldNames() throws Exception {
        Path file = dir.resolve("old.json");

        JSON.save(Migrations.migrate(TestData.sample(), 1), file);

        String text = Files.readString(file, StandardCharsets.UTF_8);
        assertFalse(text.contains("rating"));
        assertFalse(text.contains("note"));
        assertTrue(text.contains("\"schema_version\" : 1"));
    }

    @Test
    void downgradedBinaryIsByteIdenticalToVersion1FileFromLab3() throws Exception {
        Path file = dir.resolve("old.bin");

        BIN.save(Migrations.migrate(TestData.sample(), 1), file);

        assertArrayEquals(Files.readAllBytes(TestData.fixture("catalog-v1.bin")), Files.readAllBytes(file));
    }

    @Test
    void downgradeThenUpgradeRestoresBaseFieldsWithDefaults() throws Exception {
        CatalogData restored = Migrations.migrateToCurrent(Migrations.migrate(TestData.sample(), 1));

        for (int i = 0; i < restored.products().size(); i++) {
            ProductRecord before = TestData.sample().products().get(i);
            ProductRecord after = restored.products().get(i);
            assertEquals(before.article(), after.article());
            assertEquals(before.name(), after.name());
            assertEquals(0.0, after.rating(), "рейтинг потерян при понижении, дальше — значение по умолчанию");
            assertEquals("", after.note());
        }
    }

    // ------------------------------------------------------------ отчёт о потерях (для предупреждения в GUI)

    @Test
    void lossReportCountsRecordsWhoseValuesAreActuallyLost() {
        LossReport toV1 = Migrations.lossReport(TestData.sample(), 1);

        assertEquals(2, toV1.lostFields().size());
        assertEquals("рейтинг", toV1.lostFields().get(0).fieldTitle());
        assertEquals(3, toV1.lostFields().get(0).recordsWithData());
        assertEquals("заметка", toV1.lostFields().get(1).fieldTitle());
        assertEquals(2, toV1.lostFields().get(1).recordsWithData(), "у одного товара заметка пустая — терять нечего");
    }

    @Test
    void lossReportForOneStepDowngradeMentionsOnlyNote() {
        LossReport toV2 = Migrations.lossReport(TestData.sample(), 2);

        assertEquals(1, toV2.lostFields().size());
        assertEquals(3, toV2.lostFields().get(0).addedInVersion());
    }

    @Test
    void lossReportIsEmptyWithoutDowngrade() {
        assertTrue(Migrations.lossReport(TestData.sample(), 3).isEmpty());
        assertTrue(Migrations.lossReport(TestData.sampleV1(), 3).isEmpty());
    }

    // ------------------------------------------------------------ ошибки миграции

    @Test
    void dataFromTheFutureIsRejected() {
        CatalogData future = new CatalogData(99, List.of());

        SerializationException e = assertThrows(SerializationException.class, () -> Migrations.migrateToCurrent(future));

        assertEquals(ErrorCode.VERSION_TOO_NEW, e.getErrorCode());
    }

    @Test
    void unsupportedTargetVersionIsRejected() {
        assertEquals(ErrorCode.VERSION_TOO_NEW, codeOf(() -> Migrations.migrate(TestData.sample(), 4)));
        assertEquals(ErrorCode.UNSUPPORTED_VERSION, codeOf(() -> Migrations.migrate(TestData.sample(), 0)));
    }

    @Test
    void stepAppliedToWrongVersionFailsWithMigrationFailed() {
        assertEquals(ErrorCode.MIGRATION_FAILED,
                codeOf(() -> new UpgradeV1ToV2().apply(TestData.sample())));
    }

    @Test
    void v1RecordThatAlreadyHasRatingIsRejectedByMigration() {
        ProductRecord odd = new ProductRecord("BASE", 1, "Стол", "Мебель", 10.0, 1, null, null, 3.0, null);
        CatalogData data = new CatalogData(1, List.of(odd));

        SerializationException e = assertThrows(SerializationException.class, () -> new UpgradeV1ToV2().apply(data));

        assertEquals(ErrorCode.MIGRATION_FAILED, e.getErrorCode());
        assertTrue(e.getMessage().contains("рейтинг"), e.getMessage());
    }

    @ParameterizedTest
    @ValueSource(doubles = {9.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY})
    void invalidRatingFoundDuringMigrationNamesTheRecord(double rating) {
        ProductRecord first = new ProductRecord("BASE", 1, "Стол", "Мебель", 10.0, 1, null, null, 4.0, null);
        ProductRecord bad = new ProductRecord("BASE", 77, "Стул", "Мебель", 5.0, 2, null, null, rating, null);
        CatalogData data = new CatalogData(2, List.of(first, bad));

        SerializationException e = assertThrows(SerializationException.class, () -> new UpgradeV2ToV3().apply(data));

        assertEquals(ErrorCode.MIGRATION_FAILED, e.getErrorCode());
        assertTrue(e.getMessage().contains("77"), "в сообщении должен быть артикул записи: " + e.getMessage());
        assertTrue(e.getMessage().contains("v2 → v3"), "в сообщении должен быть шаг: " + e.getMessage());
    }

    // ------------------------------------------------------------ вспомогательное

    @FunctionalInterface
    private interface Action {
        void run() throws Exception;
    }

    private static ErrorCode codeOf(Action action) {
        return assertThrows(SerializationException.class, action::run).getErrorCode();
    }
}
