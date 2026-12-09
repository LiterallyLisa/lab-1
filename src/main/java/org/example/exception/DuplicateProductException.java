package org.example.exception;

public class DuplicateProductException extends RuntimeException {
    public DuplicateProductException(int article) {
        super("Товар с артикулом " + article + " уже существует");
    }

    public DuplicateProductException(String message) {
        super(message);
    }
}
