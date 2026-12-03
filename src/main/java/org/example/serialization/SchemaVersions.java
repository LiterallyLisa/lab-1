package org.example.serialization;

import org.example.serialization.SerializationException.ErrorCode;

public final class SchemaVersions {

    /** Версия, в которой появилось поле «рейтинг». */
    public static final int RATING_ADDED = 2;
    /** Версия, в которой появилось поле «заметка». */
    public static final int NOTE_ADDED = 3;

    private SchemaVersions() {
    }

    public static void requireSupported(int version) throws SerializationException {
        if (version > CatalogData.CURRENT_VERSION) {
            throw new SerializationException(ErrorCode.VERSION_TOO_NEW,
                    "Файл создан более новой версией приложения (версия формата " + version
                            + "), а эта программа понимает версии " + range() + ". Обновите приложение.");
        }
        if (version < CatalogData.MIN_SUPPORTED_VERSION) {
            throw new SerializationException(ErrorCode.UNSUPPORTED_VERSION,
                    "Версия формата " + version + " некорректна (поддерживаются версии " + range() + ")");
        }
    }

    /** Что нового появилось в версии — для диалогов GUI и отчёта. */
    public static String describe(int version) {
        return switch (version) {
            case 1 -> "v1: базовые поля товара";
            case RATING_ADDED -> "v2: + рейтинг (0–5), по умолчанию 0.0";
            case NOTE_ADDED -> "v3: + заметка (текст), по умолчанию пустая";
            default -> "v" + version + ": неизвестная версия";
        };
    }

    private static String range() {
        return CatalogData.MIN_SUPPORTED_VERSION + "–" + CatalogData.CURRENT_VERSION;
    }
}
