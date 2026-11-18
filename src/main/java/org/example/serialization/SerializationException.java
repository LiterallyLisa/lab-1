package org.example.serialization;

public class SerializationException extends Exception {

    public enum ErrorCode {
        IO_ERROR,             // файл не найден, нет прав, диск недоступен
        EMPTY_FILE,           // файл пустой
        BAD_FORMAT,           // это не файл нужного формата (чужое содержимое, сломанный JSON, нет версии)
        CORRUPTED_FILE,       // файл нужного формата, но повреждён (обрезан, не сошлась контрольная сумма)
        UNSUPPORTED_VERSION,  // версия формата некорректна или слишком старая (меньше минимальной поддерживаемой)
        VERSION_TOO_NEW,      // файл создан более новой версией приложения («файл из будущего»)
        BAD_FIELD,            // поле записи отсутствует или содержит недопустимое значение
        MIGRATION_FAILED      // ошибка при преобразовании между версиями (данные не подходят шагу миграции)
    }

    private final ErrorCode errorCode;

    public SerializationException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public SerializationException(ErrorCode errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    @Override
    public String toString() {
        return "[" + errorCode + "] " + getMessage();
    }
}
