package dev.bookshelf.ch05;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import dev.bookshelf.core.Book;
import dev.bookshelf.core.BookRepository;

@Service
public class StockService {

    private final BookRepository books;

    public StockService(BookRepository books) {
        this.books = books;
    }

    @Cacheable("availability")
    public Integer stockOf(String isbn) {
        return books.findByIsbn(isbn).map(Book::stock).orElse(0);
    }

    @Cacheable("books")
    public Book byIsbn(String isbn) {
        return books.findByIsbn(isbn).orElseThrow();
    }
}
