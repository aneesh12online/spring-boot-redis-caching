package dev.bookshelf.ch16;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import dev.bookshelf.core.Book;
import dev.bookshelf.core.BookRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@Service
public class AsyncCatalog {

    private final BookRepository books;

    public AsyncCatalog(BookRepository books) {
        this.books = books;
    }

    /** The cache stores the Book, not the future. */
    @Cacheable("books")
    public CompletableFuture<Book> byIsbn(String isbn) {
        return CompletableFuture.supplyAsync(() -> books.findByIsbn(isbn).orElseThrow());
    }

    @Cacheable("books")
    public Mono<Book> byIsbnReactive(String isbn) {
        return Mono.fromCallable(() -> books.findByIsbn(isbn).orElseThrow()).subscribeOn(Schedulers.boundedElastic());
    }

    /** A Flux is collected and stored as one list. */
    @Cacheable("bookLists")
    public Flux<Book> byAuthor(String author) {
        return Mono.fromCallable(() -> books.findByAuthor(author)).subscribeOn(Schedulers.boundedElastic())
                .flatMapIterable(List::copyOf);
    }
}
