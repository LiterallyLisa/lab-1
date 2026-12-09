package org.example.exception;

public class ProductNotFoundException extends RuntimeException {
    public ProductNotFoundException(int article) {
        super("Товар с артикулом " + article + " не найден");
    }
}
