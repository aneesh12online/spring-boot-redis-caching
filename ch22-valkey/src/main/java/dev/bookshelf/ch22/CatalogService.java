package dev.bookshelf.ch22;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import dev.bookshelf.core.Book;
import dev.bookshelf.core.BookRepository;

/** Nothing Valkey-specific here: the cache abstraction hides the move. */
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
}
