package dev.bookshelf.ch09;

import java.util.List;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import dev.bookshelf.core.Book;
import dev.bookshelf.core.BookRepository;

@Service
public class CatalogService {

    private final BookRepository books;

    public CatalogService(BookRepository books) {
        this.books = books;
    }

    @Cacheable(cacheNames = "books", unless = "#result == null")
    public Book byIsbn(String isbn) {
        return books.findByIsbn(isbn).orElse(null);
    }

    @Cacheable("booksByAuthor")
    public List<Book> byAuthor(String author) {
        return books.findByAuthor(author);
    }

    @CacheEvict(cacheNames = "books", key = "#isbn")
    public void changePrice(String isbn, long priceCents) {
        books.updatePrice(isbn, priceCents);
    }

    @Cacheable("boks")
    public Book withTypo(String isbn) {
        return books.findByIsbn(isbn).orElseThrow();
    }
}
