package org.example.exception;

public class NotEditableProductException extends RuntimeException {
    public NotEditableProductException(int article) {
        super("Товар с артикулом " + article + " доступен только для чтения и не может быть изменён");
    }
}
