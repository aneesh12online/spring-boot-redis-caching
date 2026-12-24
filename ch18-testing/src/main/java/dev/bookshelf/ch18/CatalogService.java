package dev.bookshelf.ch18;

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

    @Cacheable("books")
    public Book byIsbn(String isbn) {
        return books.findByIsbn(isbn).orElseThrow();
    }

    @CacheEvict(cacheNames = "books", key = "#isbn")
    public void changePrice(String isbn, long priceCents) {
        books.updatePrice(isbn, priceCents);
    }
}
