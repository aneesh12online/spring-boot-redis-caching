package dev.bookshelf.core;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.jdbc.core.simple.JdbcClient;

public class BookRepository {

    private final JdbcClient jdbc;
    private final Duration latency;
    private final AtomicInteger queries = new AtomicInteger();

    public BookRepository(JdbcClient jdbc, Duration latency) {
        this.jdbc = jdbc;
        this.latency = latency;
    }

    public Optional<Book> findByIsbn(String isbn) {
        simulateSlowQuery();
        return jdbc.sql("select * from book where isbn = ?").param(isbn).query(Book.class).optional();
    }

    public List<Book> findByAuthor(String author) {
        simulateSlowQuery();
        return jdbc.sql("select * from book where author = ? order by title").param(author).query(Book.class).list();
    }

    public List<Book> findCheapest(int limit) {
        simulateSlowQuery();
        return jdbc.sql("select * from book order by price_cents, isbn limit ?").param(limit).query(Book.class).list();
    }

    public Book updatePrice(String isbn, long priceCents) {
        int rows = jdbc.sql("update book set price_cents = ?, version = version + 1 where isbn = ?")
                .params(priceCents, isbn).update();
        if (rows == 0) {
            throw new BookNotFoundException(isbn);
        }
        return jdbc.sql("select * from book where isbn = ?").param(isbn).query(Book.class).single();
    }

    /** Number of slow read queries since the last reset. Tests use it to prove a cache hit. */
    public int queryCount() {
        return queries.get();
    }

    public void resetQueryCount() {
        queries.set(0);
    }

    private void simulateSlowQuery() {
        queries.incrementAndGet();
        if (latency.isPositive()) {
            try {
                Thread.sleep(latency);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
