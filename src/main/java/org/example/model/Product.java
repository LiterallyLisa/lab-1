package org.example.model;

import java.util.Objects;

public class Product {

    /** Поля, добавленные в версиях формата 2 и 3: границы и значения по умолчанию (используются миграцией). */
    public static final double MIN_RATING = 0.0;
    public static final double MAX_RATING = 5.0;
    public static final double DEFAULT_RATING = 0.0;          // v2: «оценки ещё нет»
    public static final String DEFAULT_NOTE = "";             // v3: «заметки нет»
    public static final int MAX_NOTE_LENGTH = 500;

    private int article;
    private String name;
    private String category;
    private double price;
    private int stock;
    private double rating;      // v2
    private String note;        // v3

    /** Конструктор для товаров без рейтинга и заметки: поля получают значения по умолчанию. */
    public Product(int article, String name, String category, double price, int stock) {
        this(article, name, category, price, stock, DEFAULT_RATING, DEFAULT_NOTE);
    }

    public Product(int article, String name, String category, double price, int stock,
                   double rating, String note) {
        this.article = article;
        this.name = name;
        this.category = category;
        this.price = price;
        this.stock = stock;
        this.rating = rating;
        this.note = note == null ? DEFAULT_NOTE : note;
    }

    public int getArticle() {
        return article;
    }

    public String getName() {
        return name;
    }

    public String getCategory() {
        return category;
    }

    public double getPrice() {
        return price;
    }

    public int getStock() {
        return stock;
    }

    public double getRating() {
        return rating;
    }

    public String getNote() {
        return note;
    }

    public void setArticle(int article) {
        this.article = article;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public void setPrice(double price) {
        this.price = price;
    }

    public void setStock(int stock) {
        this.stock = stock;
    }

    public void setRating(double rating) {
        this.rating = rating;
    }

    public void setNote(String note) {
        this.note = note == null ? DEFAULT_NOTE : note;
    }

    @Override
    public String toString() {
        return "Product{" +
                "article=" + article +
                ", name='" + name + '\'' +
                ", category='" + category + '\'' +
                ", price=" + price +
                ", stock=" + stock +
                ", rating=" + rating +
                ", note='" + note + '\'' +
                '}';
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Product product = (Product) o;
        return article == product.article
                && Double.compare(price, product.price) == 0
                && stock == product.stock
                && Double.compare(rating, product.rating) == 0
                && Objects.equals(note, product.note)
                && Objects.equals(name, product.name)
                && Objects.equals(category, product.category);
    }

    @Override
    public int hashCode() {
        return Objects.hash(article, name, category, price, stock, rating, note);
    }
}