package dev.bookshelf.app;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import dev.bookshelf.core.Book;
import dev.bookshelf.core.BookNotFoundException;

@RestController
@RequestMapping("/books")
public class BookController {

    private final CatalogService catalog;

    public BookController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/{isbn}")
    Book byIsbn(@PathVariable String isbn) {
        return catalog.byIsbn(isbn);
    }

    @GetMapping("/cheapest")
    List<Book> cheapest(@RequestParam(defaultValue = "10") int limit) {
        return catalog.cheapest(limit);
    }

    @PutMapping("/{isbn}/price")
    Book changePrice(@PathVariable String isbn, @RequestBody PriceChange change) {
        return catalog.changePrice(isbn, change.priceCents());
    }

    @ExceptionHandler
    ProblemDetail notFound(BookNotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    record PriceChange(long priceCents) {
    }
}
