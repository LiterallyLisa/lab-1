package org.example.exception;

import java.util.List;

public class ProductValidationException extends RuntimeException {
    private final List<String> errors;

    public ProductValidationException(List<String> errors) {
        super(String.join("; ", errors));
        this.errors = List.copyOf(errors);
    }

    public List<String> getErrors() {
        return errors;
    }
}
