package dev.bookshelf.patterns.invalidation;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.bookshelf.core.Book;
import dev.bookshelf.core.BookRepository;

@Service
public class PriceService {

    public record BookChanged(Book book) {
    }

    private final BookRepository books;
    private final ApplicationEventPublisher events;

    public PriceService(BookRepository books, ApplicationEventPublisher events) {
        this.books = books;
        this.events = events;
    }

    @Transactional
    public Book changePrice(String isbn, long priceCents) {
        Book saved = books.updatePrice(isbn, priceCents);
        events.publishEvent(new BookChanged(saved));
        if (priceCents <= 0) {
            throw new IllegalArgumentException("price must be positive"); // rolls back, so nothing is invalidated
        }
        return saved;
    }
}
