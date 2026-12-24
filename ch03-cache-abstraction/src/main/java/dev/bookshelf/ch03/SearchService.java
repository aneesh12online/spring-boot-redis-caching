package dev.bookshelf.ch03;

import java.util.List;
import java.util.Locale;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import dev.bookshelf.core.Book;
import dev.bookshelf.core.BookRepository;

@Service
public class SearchService {

    private final BookRepository books;

    public SearchService(BookRepository books) {
        this.books = books;
    }

    public record Query(String author, Integer limit) {
    }

    /** Two parameters: the default key is a SimpleKey holding both. */
    @Cacheable("search")
    public List<Book> search(String author, int limit) {
        return books.findByAuthor(author).stream().limit(limit).toList();
    }

    /** A record is a good key: value-based equals and hashCode. */
    @Cacheable("searchByQuery")
    public List<Book> search(Query query) {
        return books.findByAuthor(query.author()).stream().limit(query.limit()).toList();
    }

    @Cacheable(cacheNames = "normalised", key = "T(dev.bookshelf.ch03.SearchService).normalise(#author)")
    public List<Book> searchNormalised(String author) {
        return books.findByAuthor(author.strip());
    }

    /** condition is checked before the call, unless after it. */
    @Cacheable(cacheNames = "conditional", condition = "#limit <= 10", unless = "#result.isEmpty()")
    public List<Book> cheapest(int limit) {
        return books.findCheapest(limit);
    }

    @Cacheable(cacheNames = "shared", keyGenerator = "methodAwareKeys")
    public String describe(String author) {
        return author + " wrote " + books.findByAuthor(author).size() + " books";
    }

    @Cacheable(cacheNames = "shared", keyGenerator = "methodAwareKeys")
    public String firstTitle(String author) {
        return books.findByAuthor(author).getFirst().title();
    }

    public static String normalise(String text) {
        return text.strip().toLowerCase(Locale.ROOT);
    }
}
