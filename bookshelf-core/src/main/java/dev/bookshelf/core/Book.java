package dev.bookshelf.core;

public record Book(String isbn, String title, String author, long priceCents, int stock, long version) {

    public Book withPrice(long newPriceCents) {
        return new Book(isbn, title, author, newPriceCents, stock, version + 1);
    }
}
