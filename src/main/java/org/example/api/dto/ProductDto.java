package org.example.api.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDate;

/** DTO публичного REST API. Внутренние классы модели не сериализуются напрямую. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProductDto(
        @NotBlank
        @Pattern(regexp = "BASE|WARRANTY|DISCONTINUED", message = "type должен быть BASE, WARRANTY или DISCONTINUED")
        String type,

        @NotNull @Positive
        Integer article,

        @NotBlank @Size(max = 200)
        String name,

        @NotBlank @Size(max = 120)
        String category,

        @NotNull @DecimalMin("0.0")
        Double price,

        @NotNull @PositiveOrZero
        Integer stock,

        @PositiveOrZero
        Integer warrantyMonths,

        LocalDate discontinuedDate,

        @DecimalMin("0.0") @DecimalMax("5.0")
        Double rating,

        @Size(max = 500)
        String note
) {
}
