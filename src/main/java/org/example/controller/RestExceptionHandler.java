package org.example.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.example.exception.DuplicateProductException;
import org.example.exception.NotEditableProductException;
import org.example.exception.ProductNotFoundException;
import org.example.exception.ProductValidationException;
import org.example.serialization.SerializationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

import java.net.URI;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Единый формат ошибок REST API по RFC 9457 (ProblemDetail). */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class RestExceptionHandler {

    private static final Logger LOGGER = Logger.getLogger(RestExceptionHandler.class.getName());

    @ExceptionHandler(ProductNotFoundException.class)
    public ProblemDetail notFound(ProductNotFoundException ex, HttpServletRequest request) {
        return problem(HttpStatus.NOT_FOUND, "Товар не найден", ex.getMessage(), "PRODUCT_NOT_FOUND", request);
    }

    @ExceptionHandler(DuplicateProductException.class)
    public ProblemDetail conflict(DuplicateProductException ex, HttpServletRequest request) {
        return problem(HttpStatus.CONFLICT, "Конфликт данных", ex.getMessage(), "DUPLICATE_ARTICLE", request);
    }

    @ExceptionHandler(NotEditableProductException.class)
    public ProblemDetail notEditable(NotEditableProductException ex, HttpServletRequest request) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, "Запись недоступна для изменения", ex.getMessage(),
                "NOT_EDITABLE", request);
    }

    @ExceptionHandler(ProductValidationException.class)
    public ProblemDetail productValidation(ProductValidationException ex, HttpServletRequest request) {
        ProblemDetail detail = problem(HttpStatus.BAD_REQUEST, "Ошибка валидации", "Проверьте поля товара",
                "VALIDATION_ERROR", request);
        detail.setProperty("errors", ex.getErrors());
        return detail;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail beanValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<String> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .toList();
        ProblemDetail detail = problem(HttpStatus.BAD_REQUEST, "Ошибка валидации", "Поля запроса заполнены неверно",
                "VALIDATION_ERROR", request);
        detail.setProperty("errors", errors);
        return detail;
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail constraintViolation(ConstraintViolationException ex, HttpServletRequest request) {
        List<String> errors = ex.getConstraintViolations().stream()
                .map(v -> v.getPropertyPath() + ": " + v.getMessage()).toList();
        ProblemDetail detail = problem(HttpStatus.BAD_REQUEST, "Ошибка валидации", "Параметры запроса неверны",
                "VALIDATION_ERROR", request);
        detail.setProperty("errors", errors);
        return detail;
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestPartException.class, MissingServletRequestParameterException.class})
    public ProblemDetail malformedRequest(Exception ex, HttpServletRequest request) {
        return problem(HttpStatus.BAD_REQUEST, "Некорректный запрос", safeMessage(ex), "BAD_REQUEST", request);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ProblemDetail uploadTooLarge(MaxUploadSizeExceededException ex, HttpServletRequest request) {
        return problem(HttpStatus.PAYLOAD_TOO_LARGE, "Файл слишком большой",
                "Размер загружаемого файла превышает допустимый предел", "UPLOAD_TOO_LARGE", request);
    }

    @ExceptionHandler(SerializationException.class)
    public ProblemDetail serialization(SerializationException ex, HttpServletRequest request) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case VERSION_TOO_NEW, MIGRATION_FAILED -> HttpStatus.UNPROCESSABLE_ENTITY;
            case IO_ERROR -> HttpStatus.INTERNAL_SERVER_ERROR;
            case EMPTY_FILE, BAD_FORMAT, CORRUPTED_FILE, UNSUPPORTED_VERSION, BAD_FIELD -> HttpStatus.BAD_REQUEST;
        };
        ProblemDetail detail = problem(status, "Ошибка сериализации или миграции", ex.getMessage(),
                ex.getErrorCode().name(), request);
        detail.setProperty("errorCode", ex.getErrorCode().name());
        return detail;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail badArgument(IllegalArgumentException ex, HttpServletRequest request) {
        return problem(HttpStatus.BAD_REQUEST, "Некорректные параметры", ex.getMessage(), "BAD_REQUEST", request);
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail unexpected(Exception ex, HttpServletRequest request) {
        LOGGER.log(Level.SEVERE, "Необработанная ошибка REST API", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Внутренняя ошибка сервера",
                "Не удалось выполнить запрос. Проверьте журнал приложения.", "INTERNAL_ERROR", request);
    }

    private static ProblemDetail problem(HttpStatusCode status, String title, String detail,
                                         String code, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail == null ? title : detail);
        problem.setTitle(title);
        problem.setType(URI.create("about:blank"));
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("code", code);
        return problem;
    }

    private static String safeMessage(Exception ex) {
        return ex.getMessage() == null ? "Проверьте формат запроса" : ex.getMessage();
    }
}
