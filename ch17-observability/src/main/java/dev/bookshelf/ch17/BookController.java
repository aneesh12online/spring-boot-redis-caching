package dev.bookshelf.ch17;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import dev.bookshelf.core.BookRepository;

@RestController
public class BookController {

    private final BookRepository books;

    public BookController(BookRepository books) {
        this.books = books;
    }

    @GetMapping("/titles/{isbn}")
    @Cacheable("titles")
    public String title(@PathVariable String isbn) {
        return books.findByIsbn(isbn).orElseThrow().title();
    }
}
