package org.example.serialization;

import org.example.serialization.SerializationException.ErrorCode;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;

/**
 * Собственный бинарный формат (big-endian):
 * <pre>
 *   [4]  магическое число "SHOP"
 *   [4]  версия формата (int)
 *   [4]  число записей (int)
 *   записи:
 *     [1] тип (0 BASE, 1 WARRANTY, 2 DISCONTINUED)
 *     [4] артикул, [4+n] название, [4+n] категория (строки: длина + UTF-8), [8] цена, [4] остаток
 *     WARRANTY: [4] гарантия, мес.      DISCONTINUED: [8] дата как epoch-day
 *     с версии 2: [8] рейтинг (double)
 *     с версии 3: [4+n] заметка (строка: длина + UTF-8)
 *   [4]  CRC32 всех предыдущих байтов
 * </pre>
 * Версия стоит в заголовке, поэтому будущую версию можно распознать до разбора тела.
 * Новые поля версий дописываются в конец записи, поэтому файл версии 1 остался байт-в-байт прежним.
 * Контрольная сумма ловит обрезанные и испорченные файлы.
 */
public final class BinaryCatalogSerializer implements Serializer<CatalogData> {

    static final byte[] MAGIC = {'S', 'H', 'O', 'P'};

    private static final int HEADER_SIZE = MAGIC.length + 4 + 4;
    private static final int CRC_SIZE = 4;

    /** Минимальный размер записи версии 1: тип + артикул + две длины строк + цена + остаток. */
    private static final int MIN_RECORD_SIZE_V1 = 1 + 4 + 4 + 4 + 8 + 4;

    private static final int MAX_STRING_BYTES = 65_535;

    private static final byte CODE_BASE = 0;
    private static final byte CODE_WARRANTY = 1;
    private static final byte CODE_DISCONTINUED = 2;

    @Override
    public String format() {
        return "bin";
    }

    @Override
    public String extension() {
        return "bin";
    }

    @Override
    public String description() {
        return "Бинарный формат (*.bin)";
    }

    // ---------------------------------------------------------------- запись

    @Override
    public void save(CatalogData data, Path file) throws SerializationException {
        CatalogValidator.validate(data);

        ByteArrayOutputStream bytes = new ByteArrayOutputStream(HEADER_SIZE + data.products().size() * 64);
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.write(MAGIC);
            out.writeInt(data.schemaVersion());
            out.writeInt(data.products().size());
            for (ProductRecord r : data.products()) {
                writeRecord(out, r, data.schemaVersion());
            }
        } catch (IOException e) {
            throw new SerializationException(ErrorCode.IO_ERROR, "Ошибка формирования данных: " + e.getMessage(), e);
        }

        byte[] body = bytes.toByteArray();
        CRC32 crc = new CRC32();
        crc.update(body, 0, body.length);

        byte[] full = ByteBuffer.allocate(body.length + CRC_SIZE)
                .put(body)
                .putInt((int) crc.getValue())
                .array();
        AtomicFiles.write(file, full);
    }

    private static void writeRecord(DataOutputStream out, ProductRecord r, int version)
            throws IOException, SerializationException {
        switch (r.type()) {
            case ProductRecord.TYPE_WARRANTY -> out.writeByte(CODE_WARRANTY);
            case ProductRecord.TYPE_DISCONTINUED -> out.writeByte(CODE_DISCONTINUED);
            default -> out.writeByte(CODE_BASE);
        }
        out.writeInt(r.article());
        writeString(out, r.name(), r.article());
        writeString(out, r.category(), r.article());
        out.writeDouble(r.price());
        out.writeInt(r.stock());
        if (ProductRecord.TYPE_WARRANTY.equals(r.type())) {
            out.writeInt(r.warrantyMonths());
        } else if (ProductRecord.TYPE_DISCONTINUED.equals(r.type())) {
            out.writeLong(LocalDate.parse(r.discontinuedDate()).toEpochDay());
        }
        if (version >= SchemaVersions.RATING_ADDED) {
            out.writeDouble(r.rating());
        }
        if (version >= SchemaVersions.NOTE_ADDED) {
            writeString(out, r.note(), r.article());
        }
    }

    private static void writeString(DataOutputStream out, String s, int article)
            throws IOException, SerializationException {
        byte[] utf8 = s.getBytes(StandardCharsets.UTF_8);
        if (utf8.length > MAX_STRING_BYTES) {
            throw new SerializationException(ErrorCode.BAD_FIELD,
                    "Артикул " + article + ": слишком длинная строка (" + utf8.length + " байт)");
        }
        out.writeInt(utf8.length);
        out.write(utf8);
    }

    // ---------------------------------------------------------------- чтение

    @Override
    public CatalogData load(Path file) throws SerializationException {
        byte[] bytes = AtomicFiles.read(file);

        if (bytes.length == 0) {
            throw new SerializationException(ErrorCode.EMPTY_FILE, "Файл пустой");
        }
        if (!hasMagic(bytes)) {
            throw new SerializationException(ErrorCode.BAD_FORMAT,
                    "Это не бинарный файл каталога (неверная сигнатура)");
        }
        if (bytes.length < HEADER_SIZE + CRC_SIZE) {
            throw new SerializationException(ErrorCode.CORRUPTED_FILE, "Файл обрезан: нет заголовка");
        }

        ByteBuffer buf = ByteBuffer.wrap(bytes);
        int version = buf.getInt(MAGIC.length);
        SchemaVersions.requireSupported(version);      // файл из будущего отвергается до проверки CRC и разбора тела

        int crcPos = bytes.length - CRC_SIZE;
        CRC32 crc = new CRC32();
        crc.update(bytes, 0, crcPos);
        if ((crc.getValue() & 0xFFFFFFFFL) != (buf.getInt(crcPos) & 0xFFFFFFFFL)) {
            throw new SerializationException(ErrorCode.CORRUPTED_FILE,
                    "Контрольная сумма не совпадает: файл повреждён или обрезан");
        }

        int count = buf.getInt(MAGIC.length + 4);
        long bodySize = (long) crcPos - HEADER_SIZE;
        if (count < 0 || (long) count * minRecordSize(version) > bodySize) {
            throw new SerializationException(ErrorCode.CORRUPTED_FILE,
                    "Некорректное число записей: " + count);
        }

        List<ProductRecord> records = new ArrayList<>(count);
        try (DataInputStream in = new DataInputStream(
                new ByteArrayInputStream(bytes, HEADER_SIZE, (int) bodySize))) {
            for (int i = 0; i < count; i++) {
                records.add(readRecord(in, i + 1, version));
            }
            if (in.available() != 0) {
                throw new SerializationException(ErrorCode.CORRUPTED_FILE, "После записей остались лишние данные");
            }
        } catch (EOFException e) {
            throw new SerializationException(ErrorCode.CORRUPTED_FILE, "Файл обрезан: неожиданный конец данных", e);
        } catch (IOException e) {
            throw new SerializationException(ErrorCode.CORRUPTED_FILE, "Ошибка чтения данных: " + e.getMessage(), e);
        }

        CatalogData data = new CatalogData(version, records);
        CatalogValidator.validate(data);
        return data;
    }

    private static boolean hasMagic(byte[] bytes) {
        if (bytes.length < MAGIC.length) {
            return false;
        }
        for (int i = 0; i < MAGIC.length; i++) {
            if (bytes[i] != MAGIC[i]) {
                return false;
            }
        }
        return true;
    }

    /** Минимальный размер записи в данной версии: с версии 2 + рейтинг, с версии 3 + длина заметки. */
    private static int minRecordSize(int version) {
        int size = MIN_RECORD_SIZE_V1;
        if (version >= SchemaVersions.RATING_ADDED) {
            size += 8;
        }
        if (version >= SchemaVersions.NOTE_ADDED) {
            size += 4;
        }
        return size;
    }

    /** Читает запись в раскладке данной версии; поля более новых версий остаются null (до миграции). */
    private static ProductRecord readRecord(DataInputStream in, int index, int version)
            throws IOException, SerializationException {
        byte code = in.readByte();
        int article = in.readInt();
        String name = readString(in, index);
        String category = readString(in, index);
        double price = in.readDouble();
        int stock = in.readInt();

        String type;
        Integer warrantyMonths = null;
        String discontinuedDate = null;
        switch (code) {
            case CODE_BASE -> type = ProductRecord.TYPE_BASE;
            case CODE_WARRANTY -> {
                type = ProductRecord.TYPE_WARRANTY;
                warrantyMonths = in.readInt();
            }
            case CODE_DISCONTINUED -> {
                type = ProductRecord.TYPE_DISCONTINUED;
                discontinuedDate = epochDayToIso(in.readLong(), index);
            }
            default -> throw new SerializationException(ErrorCode.BAD_FIELD,
                    "Запись №" + index + ": неизвестный код типа " + code);
        }

        Double rating = version >= SchemaVersions.RATING_ADDED ? in.readDouble() : null;
        String note = version >= SchemaVersions.NOTE_ADDED ? readString(in, index) : null;
        return new ProductRecord(type, article, name, category, price, stock,
                warrantyMonths, discontinuedDate, rating, note);
    }

    private static String readString(DataInputStream in, int index) throws IOException, SerializationException {
        int length = in.readInt();
        if (length < 0 || length > MAX_STRING_BYTES || length > in.available()) {
            throw new SerializationException(ErrorCode.CORRUPTED_FILE,
                    "Запись №" + index + ": некорректная длина строки " + length);
        }
        byte[] utf8 = new byte[length];
        in.readFully(utf8);
        return new String(utf8, StandardCharsets.UTF_8);
    }

    private static String epochDayToIso(long epochDay, int index) throws SerializationException {
        try {
            return LocalDate.ofEpochDay(epochDay).toString();
        } catch (DateTimeException e) {
            throw new SerializationException(ErrorCode.BAD_FIELD,
                    "Запись №" + index + ": некорректная дата", e);
        }
    }
}
