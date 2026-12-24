package dev.bookshelf.patterns.invalidation;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import dev.bookshelf.core.Book;
import dev.bookshelf.core.BookRepository;
import dev.bookshelf.patterns.invalidation.PriceService.BookChanged;
import tools.jackson.databind.json.JsonMapper;

/** Refuses to replace a newer version with an older one, whatever order the writes arrive in. */
@Component
public class VersionedBookCache {

    private static final Duration TTL = Duration.ofMinutes(10);

    private static final RedisScript<Boolean> PUT_IF_NEWER = RedisScript.of("""
            local current = redis.call('HGET', KEYS[1], 'version')
            if current and tonumber(current) >= tonumber(ARGV[1]) then
              return false
            end
            redis.call('HSET', KEYS[1], 'version', ARGV[1], 'json', ARGV[2])
            redis.call('PEXPIRE', KEYS[1], ARGV[3])
            return true
            """, Boolean.class);

    private final StringRedisTemplate redis;
    private final BookRepository books;
    private final JsonMapper mapper;

    public VersionedBookCache(StringRedisTemplate redis, BookRepository books, JsonMapper mapper) {
        this.redis = redis;
        this.books = books;
        this.mapper = mapper;
    }

    public Optional<Book> find(String isbn) {
        Object json = redis.opsForHash().get(key(isbn), "json");
        if (json != null) {
            return Optional.of(mapper.readValue((String) json, Book.class));
        }
        Optional<Book> loaded = books.findByIsbn(isbn);
        loaded.ifPresent(this::putIfNewer);
        return loaded;
    }

    public boolean putIfNewer(Book book) {
        return Boolean.TRUE.equals(redis.execute(PUT_IF_NEWER, List.of(key(book.isbn())), "" + book.version(),
                mapper.writeValueAsString(book), "" + TTL.toMillis()));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void on(BookChanged event) {
        putIfNewer(event.book());
    }

    private static String key(String isbn) {
        return "versioned:book:" + isbn;
    }
}
