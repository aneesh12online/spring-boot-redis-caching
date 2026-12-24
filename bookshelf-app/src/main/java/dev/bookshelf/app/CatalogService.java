package dev.bookshelf.app;

import java.util.List;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import dev.bookshelf.core.Book;
import dev.bookshelf.core.BookNotFoundException;
import dev.bookshelf.core.BookRepository;

@Service
public class CatalogService {

    private final BookRepository books;

    public CatalogService(BookRepository books) {
        this.books = books;
    }

    @Cacheable("books")
    public Book byIsbn(String isbn) {
        return books.findByIsbn(isbn).orElseThrow(() -> new BookNotFoundException(isbn));
    }

    @Cacheable("bookLists")
    public List<Book> cheapest(int limit) {
        return books.findCheapest(limit);
    }

    @CacheEvict(cacheNames = "books", key = "#isbn")
    public Book changePrice(String isbn, long priceCents) {
        return books.updatePrice(isbn, priceCents);
    }
}
