package dev.bookshelf.patterns.strategy;

import java.util.Map;

import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Counts page views in Redis and writes totals to the database in batches. */
@Component
public class WriteBehindViews {

    private static final String PENDING = "views:pending";
    private static final String FLUSHING = "views:flushing";

    private final StringRedisTemplate redis;
    private final HashOperations<String, String, String> hashes;
    private final JdbcClient jdbc;

    public WriteBehindViews(StringRedisTemplate redis, JdbcClient jdbc) {
        this.redis = redis;
        this.hashes = redis.opsForHash();
        this.jdbc = jdbc;
        jdbc.sql("create table if not exists book_views (isbn varchar(20) primary key, views bigint not null)").update();
    }

    public void viewed(String isbn) {
        hashes.increment(PENDING, isbn, 1);
    }

    @Scheduled(fixedDelayString = "${bookshelf.views.flush-interval}", initialDelayString = "${bookshelf.views.flush-interval}")
    @Transactional
    public void flush() {
        // A leftover batch from a crashed run is written first. RENAME is atomic: no view is lost or counted twice here.
        if (!redis.hasKey(FLUSHING)) {
            if (!redis.hasKey(PENDING)) {
                return;
            }
            redis.rename(PENDING, FLUSHING);
        }
        Map<String, String> batch = hashes.entries(FLUSHING);
        batch.forEach((isbn, count) -> jdbc.sql("""
                merge into book_views v using (values (?, cast(? as bigint))) s(isbn, n) on v.isbn = s.isbn
                when matched then update set v.views = v.views + s.n
                when not matched then insert (isbn, views) values (s.isbn, s.n)""")
                .params(isbn, count).update());
        redis.delete(FLUSHING);
    }

    public long storedViews(String isbn) {
        return jdbc.sql("select views from book_views where isbn = ?").param(isbn).query(Long.class).optional().orElse(0L);
    }
}
